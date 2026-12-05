package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.debugtools.OcrBoxDump
import com.example.data.AppDatabase
import com.example.data.Book
import com.example.data.Bookcase
import com.example.data.Diary
import com.example.data.PhotoEdit
import com.example.data.PhotoSlot
import com.example.data.ReadingRepository
import com.example.data.SampleBooks
import com.example.data.SecureKeyManager
import com.example.data.backup.BackupArchive
import com.example.data.backup.BackupRestore
import com.example.data.backup.RestoreOutcome
import com.example.data.export.DocumentTree
import com.example.data.export.MarkdownExport
import com.example.data.knowledge.KeywordLinks
import com.example.data.knowledge.SharedWord
import com.example.data.ocr.BitmapDecoding
import com.example.data.ocr.GeminiTextExtractor
import com.example.data.ocr.MlKitTextExtractor
import com.example.data.ocr.OcrLine
import com.example.data.ocr.OcrOutcome
import com.example.data.ocr.PrecisePendingStore
import com.example.data.ocr.TextExtractor
import com.example.data.ocr.UnderlinePreselect
import com.example.data.photo.CameraTempFiles
import com.example.data.photo.DiaryPhotoStore
import com.example.data.photo.InternalDiaryPhotoStore
import com.example.data.photo.RecallPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction

sealed class Screen {
    object Dashboard : Screen()
    data class BookDetail(val bookId: Int) : Screen()
    data class AddEditBook(val bookId: Int? = null, val startWithSearch: Boolean = false) : Screen()
    data class AddDiary(val bookId: Int, val diaryId: Int? = null) : Screen()
    object Settings : Screen()
    object Statistics : Screen()
    object KnowledgeDrawer : Screen()
    /** 문구 회상(PHRASE-RECALL-SPEC P1). [initialQuery]는 기억 서랍 검색에서 넘어올 때의 검색어. */
    data class PhraseRecall(
        val initialQuery: String = "",
        val initialFilter: com.example.data.knowledge.RecallFilter = com.example.data.knowledge.RecallFilter()
    ) : Screen()
}

/**
 * 화면 위치를 Activity 저장 상태에 넣을 문자열로 바꾼다. 카메라 앱이 떠 있는 동안 앱이 내려가도 같은 화면으로 돌아오게 한다.
 * 문구 회상의 필터는 보존하지 않고 검색어만 남긴다.
 */
internal object ScreenCodec {
    fun encode(screen: Screen): String = when (screen) {
        Screen.Dashboard -> "dashboard"
        is Screen.BookDetail -> "book|${screen.bookId}"
        is Screen.AddEditBook -> "addEdit|${screen.bookId ?: ""}|${screen.startWithSearch}"
        is Screen.AddDiary -> "diary|${screen.bookId}|${screen.diaryId ?: ""}"
        Screen.Settings -> "settings"
        Screen.Statistics -> "statistics"
        Screen.KnowledgeDrawer -> "knowledge"
        is Screen.PhraseRecall -> "recall|${screen.initialQuery}"
    }

    /** 알 수 없는 값이면 null. */
    fun decode(value: String): Screen? {
        val parts = value.split("|", limit = 3)
        return when (parts[0]) {
            "dashboard" -> Screen.Dashboard
            "book" -> parts.getOrNull(1)?.toIntOrNull()?.let { Screen.BookDetail(it) }
            "addEdit" -> Screen.AddEditBook(parts.getOrNull(1)?.toIntOrNull(), parts.getOrNull(2) == "true")
            "diary" -> parts.getOrNull(1)?.toIntOrNull()?.let { Screen.AddDiary(it, parts.getOrNull(2)?.toIntOrNull()) }
            "settings" -> Screen.Settings
            "statistics" -> Screen.Statistics
            "knowledge" -> Screen.KnowledgeDrawer
            "recall" -> Screen.PhraseRecall(value.removePrefix("recall|"))
            else -> null
        }
    }
}

/** 백업 파일 만들기·복원 상태(명세 §3.6). */
sealed class BackupState {
    object Idle : BackupState()
    /** [done]/[total]: 담은 사진 수(만들기). 복원·사진 전 단계는 0/0. */
    data class Running(val restoring: Boolean, val done: Int, val total: Int) : BackupState()
    data class Created(val books: Int, val diaries: Int, val photos: Int) : BackupState()
    /** [missingPhotos]: 행은 있는데 zip에 파일이 없던 사진(«사진 없음»으로 보인다). */
    data class Restored(val books: Int, val diaries: Int, val photos: Int, val missingPhotos: Int) : BackupState()
    data class Error(val restoring: Boolean, val message: String) : BackupState()
}

/** 마크다운 내보내기 상태(STAGE2-PLAN ②). 파일 이름은 확장자 포함. */
sealed class ExportState {
    object Idle : ExportState()
    object Running : ExportState()
    /** [renamed]: (요청한 이름, 프로바이더가 실제로 붙인 이름) — 그 사이에 같은 이름이 생긴 경우. */
    data class Done(val created: List<String>, val skipped: List<String>, val renamed: List<Pair<String, String>>) : ExportState()
    /** [failedFile]: 쓰지 못한 파일(폴더 접근 자체가 실패하면 null). [created]: 실패 전에 이미 만든 파일. */
    data class Error(val failedFile: String?, val created: List<String>) : ExportState()
}

sealed class OcrState {
    object Idle : OcrState()
    object Processing : OcrState()
    data class Success(val text: String) : OcrState()
    data class Error(val message: String) : OcrState()
}

/**
 * @param textExtractor 밑줄 구절 추출 엔진. 기본은 온디바이스 ML Kit(ADR-002). 테스트는 Fake를 주입한다.
 *   Compose의 `viewModel()`은 (Application) 생성자를 리플렉션으로 찾으므로 @JvmOverloads가 필요하다.
 */
class ReadingViewModel @JvmOverloads constructor(
    application: Application,
    private val textExtractor: TextExtractor = MlKitTextExtractor(),
    /** "정밀 분석" 전용. 키 등록 + 사진 전송 동의가 있을 때만 [processPreciseAnalysis]가 호출한다. */
    private val preciseExtractor: TextExtractor = GeminiTextExtractor(application),
    /** 일기 사진 파일 저장소(P2). 사진 행은 Room, 파일은 여기. */
    private val photoStore: DiaryPhotoStore = InternalDiaryPhotoStore(application),
    /** 저장 전 정밀 분석 결과 파일(설계 PRECISE-RESULT-KEEP-2026-11 §3). 시험에서 임시 폴더를 주입한다. */
    private val precisePendingStore: PrecisePendingStore =
        PrecisePendingStore(java.io.File(application.noBackupFilesDir, PrecisePendingStore.DIR_NAME)),
    /** 기기 암호화 저장소에 Gemini 키가 있는지. 테스트에서 주입한다. IO 스레드에서 호출된다. */
    private val geminiKeyPresence: () -> Boolean = { SecureKeyManager.getGeminiApiKey(application).isNotEmpty() }
) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val repository = ReadingRepository(database, photoStore)

    init {
        // 프로세스당 1회(명세 §2.4). 사용자의 첫 저장이 먼저 시작돼도 photoIoMutex가 순서를 지킨다.
        if (photoSweepStarted.compareAndSet(false, true)) {
            viewModelScope.launch {
                try {
                    // 잠금을 IO 스레드에서 잡고 푼다. Main에서 잡으면 풀기가 Main 재개에 달려, Main이 멈춘 동안(테스트의 루퍼 교체 등)
                    // 프로세스 단위 잠금이 영영 풀리지 않아 백업·사진 저장이 그 뒤로 전부 막힌다.
                    withContext(Dispatchers.IO) {
                        sweepOrphanPhotos()
                        sweepOrphanPrecisePending()
                        // 백업·복원 도중 죽은 프로세스가 남긴 스냅숏 DB·임시 해제 폴더(P5).
                        photoIoMutex.withLock { BackupRestore.cleanupLeftovers(application) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 정리 실패는 다음 앱 시작으로 미룬다. 기록에는 영향이 없다.
                }
            }
        }
        viewModelScope.launch {
            val bookcaseDao = database.bookcaseDao()
            // 새 DB의 기본 책장은 AppDatabase.onCreate가 넣는다. 여기서는 예전 설치·복원본에 빠진 것만 채운다.
            val existingNames = bookcaseDao.getAllBookcasesOneShot().map { it.name }
            AppDatabase.DEFAULT_BOOKCASES.filterNot { it in existingNames }.forEach { name ->
                bookcaseDao.insert(Bookcase(name = name, isSystem = true))
            }
        }
    }

    // Flow listings from Database
    val bookcases: StateFlow<List<Bookcase>> = repository.allBookcases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 책 목록 — 상태는 [com.example.data.ReadingStart.shelfStatus](상세의 «시작했나» 판정)를 따른다. */
    private val shelfBooks = combine(repository.allBooks, repository.allDiaries) { allBooks, allDiaries ->
        val counts = allDiaries.groupingBy { it.bookId }.eachCount()
        allBooks.map { book ->
            val shown = com.example.data.ReadingStart.shelfStatus(book, counts[book.id] ?: 0)
            if (shown == book.status) book else book.copy(status = shown)
        }
    }

    val books: StateFlow<List<Book>> = shelfBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 아직 DB에서 받기 전이면 null. 복원 직후의 빈 목록과 «그 책이 정말 없음»을 가른다. */
    val loadedBooks: StateFlow<List<Book>?> = repository.allBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val diaries: StateFlow<List<Diary>> = repository.allDiaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 일기별 보관 사진(표시 순서). 파일 확인이 디스크를 읽으므로 IO에서 계산한다. */
    val recallPhotos: StateFlow<Map<Int, List<RecallPhoto>>> = repository.allPhotos
        .map { rows -> rows.groupBy({ it.diaryId }, { RecallPhoto(it.id, photoStore.fileFor(it.path)) }) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _diarySaving = MutableStateFlow(false)
    /** 사진 저장에 시간이 걸리므로 저장 중에는 버튼을 막는다(연타로 기록이 두 건 생기지 않게). */
    val diarySaving: StateFlow<Boolean> = _diarySaving

    // 아래 두 값은 메인 스레드에서만 읽고 쓴다(viewModelScope·화면 onDispose).
    private var photoSavesInFlight = 0
    private val deferredCameraTempFiles = mutableListOf<java.io.File>()

    // Active Navigation / State Controllers
    val currentScreenState = MutableStateFlow<Screen>(Screen.Dashboard)
    private val backStack = mutableListOf<Screen>()
    val selectedFilter = MutableStateFlow("ALL") // "ALL", "READING", "TO_READ", "COMPLETED"
    val selectedBookcaseId = MutableStateFlow<Int?>(null) // null = all bookcases

    // On-device persistent general settings (SharedPreferences backed)
    private val prefs = application.getSharedPreferences("diary_general_settings", android.content.Context.MODE_PRIVATE)
    
    val diarySortNewestFirst = MutableStateFlow(prefs.getBoolean("diary_sort_newest_first", true))
    val diaryFontSize = MutableStateFlow(prefs.getFloat("diary_font_size", 14f))
    val readingGoalYearly = MutableStateFlow(prefs.getInt("reading_goal_yearly", 30))
    /** 고른 테마(1..9). 앱을 완전히 껐다 켜도 남는다. 저장값이 없거나 범위 밖이면 1(설정의 «올리브그린»). */
    val currentThemeId = MutableStateFlow(themeIdOrDefault(prefs.getInt(KEY_THEME_ID, DEFAULT_THEME_ID)))

    // 예시 2권(ADR-003-1). 표식은 "id|title" 집합, 판정은 SampleBooks.isSample(id·제목 둘 다 일치).
    private val sampleMarks = MutableStateFlow(readSampleMarks())
    /** 넣기·지우기 연타로 표식 없는 예시가 생기지 않게 한 번에 하나만 돈다. */
    private val sampleMutex = Mutex()

    /** 지금 서재에 있는 예시 책 id. 배지·통계 제외에 쓴다. */
    val sampleBookIds: StateFlow<Set<Int>> = combine(books, sampleMarks) { allBooks, marks ->
        SampleBooks.sampleIds(allBooks, marks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private fun readSampleMarks(): Set<String> =
        prefs.getStringSet(SampleBooks.KEY, emptySet()).orEmpty().toSet()

    private suspend fun writeSampleMarks(marks: Set<String>) {
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(SampleBooks.KEY, marks).commit() }
        sampleMarks.value = marks
    }

    /** 예시 2권과 일기를 한 트랜잭션으로 넣는다. 이미 예시가 하나라도 있으면 아무것도 넣지 않는다(중복 0). 넣은 책 수를 돌려준다. */
    fun insertSampleBooks(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val added = sampleMutex.withLock {
                val marks = withContext(Dispatchers.IO) { readSampleMarks() }
                if (repository.allBooks.first().any { SampleBooks.isSample(it, marks) }) return@withLock 0
                // Flow 조회는 트랜잭션 밖에서(트랜잭션 안의 Flow 수집은 연결을 기다리며 멈출 수 있다)
                val bookcases = repository.allBookcases.first()
                val existingBookcaseId = (bookcases.firstOrNull { it.name == "기본 책장" } ?: bookcases.firstOrNull())?.id
                val newMarks = database.withTransaction {
                    val bookcaseId = existingBookcaseId
                        ?: repository.insertBookcase(Bookcase(name = "기본 책장", isSystem = true)).toInt()
                    SampleBooks.BOOKS.map { sample ->
                        val book = Book(
                            title = sample.title,
                            author = sample.author,
                            totalPages = sample.totalPages,
                            currentPage = sample.currentPage,
                            bookcaseId = bookcaseId,
                            status = "READING"
                        )
                        val id = repository.insertBook(book).toInt()
                        sample.diaries.forEach { d ->
                            repository.insertDiary(Diary(bookId = id, page = d.page, selectedText = d.selectedText, notes = d.notes))
                        }
                        SampleBooks.markOf(book.copy(id = id))
                    }.toSet()
                }
                // 표식은 커밋된 뒤에만 쓴다. 이전 표식 중 서재에 없는 것은 버린다.
                writeSampleMarks(newMarks)
                newMarks.size
            }
            onComplete(added)
        }
    }

    /**
     * 예시 책을 지운다(일기는 CASCADE). 사용자가 예시 책에 직접 쓴 기록이 있으면 그 책은 지우지 않고 표식만 떼어
     * 사용자 책으로 남긴다. 결과: (지운 책 수, 남긴 책 수).
     */
    fun deleteSampleBooks(onComplete: (removed: Int, kept: Int) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val (removed, kept) = sampleMutex.withLock {
                val marks = withContext(Dispatchers.IO) { readSampleMarks() }
                val targets = repository.allBooks.first().filter { SampleBooks.isSample(it, marks) }
                val allDiaries = repository.allDiaries.first()
                val diariesWithPhotos = repository.allPhotos.first().map { it.diaryId }.toSet()
                // 예시 기록에 붙인 사진도 사용자가 남긴 것이다. 글이 그대로여도 그 책은 지우지 않는다(지우면 복구할 수 없다).
                val (untouched, touched) = targets.partition { book ->
                    val bookDiaries = allDiaries.filter { it.bookId == book.id }
                    SampleBooks.isUntouched(book, bookDiaries) && bookDiaries.none { it.id in diariesWithPhotos }
                }
                untouched.forEach { repository.deleteBook(it.id) }
                // 보류 결과만 있는 예시 책도 «손대지 않음» — 그 결과 파일을 함께 지운다(설계 §3, 의도)
                untouched.forEach { forgetPreciseBook(it.id) }
                writeSampleMarks(emptySet())
                untouched.size to touched.size
            }
            onComplete(removed, kept)
        }
    }

    fun selectTheme(id: Int) {
        currentThemeId.value = id
        prefs.edit().putInt(KEY_THEME_ID, id).apply()
    }

    fun setDiarySortNewestFirst(newestFirst: Boolean) {
        diarySortNewestFirst.value = newestFirst
        prefs.edit().putBoolean("diary_sort_newest_first", newestFirst).apply()
    }

    fun setDiaryFontSize(size: Float) {
        diaryFontSize.value = size
        prefs.edit().putFloat("diary_font_size", size).apply()
    }

    fun setReadingGoalYearly(goal: Int) {
        readingGoalYearly.value = goal.coerceIn(1, 999)
        prefs.edit().putInt("reading_goal_yearly", goal).apply()
    }

    // ---- AI 정밀 분석(선택): 사용자 본인 Gemini 키 (ADR-001 D, ADR-002 Q3) ----
    /**
     * 기기 암호화 저장소에 키가 있는가. 키 값 자체는 ViewModel에 올리지 않는다.
     * EncryptedSharedPreferences/KeyStore 접근은 느릴 수 있어 메인 스레드에서 열지 않는다 — 초기값 false(fail-closed)로 두고 IO에서 갱신.
     */
    val geminiKeyRegistered = MutableStateFlow(false)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val present = geminiKeyPresence()
            withContext(Dispatchers.Main) {
                geminiKeyRegistered.value = present
                // 동의는 일반 설정(백업됨)에, 키는 백업 제외 저장소에 있다. 키 없이 동의만 복원되면 동의를 내린다:
                // 새 기기/새 키에는 새 동의가 필요하다.
                if (!present && geminiPhotoConsent.value) setGeminiPhotoConsent(false)
            }
        }
    }
    /** "정밀 분석 시 사진이 Google Gemini로 전송된다"에 대한 사용자 동의. 키와 별개로 명시적으로 받는다. */
    val geminiPhotoConsent = MutableStateFlow(prefs.getBoolean("gemini_photo_consent", false))
    /** 정밀 분석 버튼 노출 조건. 둘 다 있어야 한다. */
    val preciseAnalysisAvailable: StateFlow<Boolean> = combine(geminiKeyRegistered, geminiPhotoConsent) { key, consent -> key && consent }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 저장은 IO에서. onResult(false) = 저장 거부(암호화 저장소를 열 수 없거나 헤더에 실을 수 없는 문자). 평문으로 저장하지 않는다. */
    fun saveGeminiApiKey(apiKey: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { SecureKeyManager.saveGeminiApiKey(getApplication(), apiKey) }
            if (saved) geminiKeyRegistered.value = true
            onResult(saved)
        }
    }

    /** 삭제 실패(암호화 저장소를 열 수 없음)면 등록 상태를 유지하고 onResult(false). 성공 시 동의도 함께 내린다. */
    fun clearGeminiApiKey(onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { SecureKeyManager.clearGeminiApiKey(getApplication()) }
            if (cleared) {
                geminiKeyRegistered.value = false
                setGeminiPhotoConsent(false)
            }
            onResult(cleared)
        }
    }

    fun setGeminiPhotoConsent(granted: Boolean) {
        geminiPhotoConsent.value = granted
        prefs.edit().putBoolean("gemini_photo_consent", granted).apply()
    }

    // Dynamic filtering combined state of books
    val filteredBooks: StateFlow<List<Book>> = combine(
        books,
        selectedFilter,
        selectedBookcaseId
    ) { allBooks, filter, bookcaseId ->
        var list = allBooks
        if (bookcaseId != null) {
            list = list.filter { it.bookcaseId == bookcaseId }
        }
        when (filter) {
            "READING" -> list.filter { it.status == "READING" }
            "TO_READ" -> list.filter { it.status == "TO_READ" }
            "COMPLETED" -> list.filter { it.status == "COMPLETED" }
            else -> list
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * 책 사이의 연결(ADR-003 Q1·Q4): 서로 다른 책 2권 이상의 기록에 함께 나온 단어.
     * DB가 바뀔 때만 Default 디스패처에서 재계산한다. 화면은 이 값을 읽기만 한다. 이미 구독 중인 [books]/[diaries]를 재사용해 쿼리를 중복하지 않는다.
     */
    val sharedWords: StateFlow<List<SharedWord>> = combine(books, diaries) { allBooks, allDiaries ->
        KeywordLinks.build(allBooks, allDiaries)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    /** 마크다운 내보내기 진행·결과(STAGE2-PLAN ②). 화면은 Done/Error면 결과 다이얼로그를 띄우고 닫을 때 [dismissExportResult]. */
    val exportState: StateFlow<ExportState> = _exportState

    /**
     * 책당 1파일 + 인덱스 노트를 [tree]에 **새 파일로만** 쓴다(ADR-004 Q7). 이미 있는 이름은 쓰지 않고 건너뛴다 —
     * [DocumentTree]에는 기존 문서를 여는 API가 없다. 쓰기 실패가 나면 거기서 멈추고 Error(그때까지 만든 파일 포함).
     */
    fun exportMarkdown(tree: DocumentTree, exportedDate: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())) {
        if (_exportState.value == ExportState.Running) return
        _exportState.value = ExportState.Running
        viewModelScope.launch {
            _exportState.value = try {
                withContext(Dispatchers.IO) {
                    val allBooks = repository.allBooks.first()
                    val allDiaries = repository.allDiaries.first()
                    val plan = MarkdownExport.plan(
                        allBooks, allDiaries, KeywordLinks.build(allBooks, allDiaries), tree.existingNames(), exportedDate
                    )
                    val created = mutableListOf<String>()
                    val renamed = mutableListOf<Pair<String, String>>()
                    for (file in plan.toCreate) {
                        val actual = tree.createAndWrite(file.fileName, MarkdownExport.MIME_TYPE, file.content)
                            ?: return@withContext ExportState.Error(file.fileName, created.toList())
                        created += actual
                        if (actual != file.fileName) renamed += file.fileName to actual
                    }
                    ExportState.Done(created, plan.skipped, renamed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportState.Error(null, emptyList())
            }
        }
    }

    fun dismissExportResult() {
        if (_exportState.value != ExportState.Running) _exportState.value = ExportState.Idle
    }

    // Active Details states
    val activeBook = MutableStateFlow<Book?>(null)
    val activeBookDiaries = MutableStateFlow<List<Diary>>(emptyList())

    /** [activeBookDiaries]가 어느 책의 기록을 한 번이라도 받았는가(책 id). 받기 전에는 «기록 0개»와 «아직 모름»을 가른다 — 상세의 «읽기 시작» 카드가 깜빡이지 않게. */
    val activeBookDiariesLoadedFor = MutableStateFlow<Int?>(null)

    // OCR visual flow state
    val ocrState = MutableStateFlow<OcrState>(OcrState.Idle)

    private var navigationRestored = false

    /**
     * 기록 화면 입력의 저장 키에 넣는다. 진입할 때마다 새로 만들고 Activity 저장 상태로 복원될 때만 이어진다.
     * 번들에 남은 옛 입력이 나중에 연 새 폼에 되살아나지 않게 한다.
     */
    private val _diaryFormToken = MutableStateFlow("")
    val diaryFormToken: StateFlow<String> = _diaryFormToken

    /** 저장할 화면 위치. 뒤로 가기 순서대로, 마지막이 현재 화면이다. */
    fun navigationSnapshot(): List<String> = (backStack + currentScreenState.value).map(ScreenCodec::encode)

    /**
     * 새 ViewModel에서 한 번만 적용한다. 회전처럼 ViewModel이 살아남은 재생성에서는 지금 위치가 더 최신이므로 무시한다.
     * 해석할 수 없는 값이 하나라도 있으면 처음 화면으로 둔다.
     */
    fun restoreNavigation(saved: List<String>?, formToken: String? = null) {
        if (navigationRestored) return
        navigationRestored = true
        if (formToken != null) _diaryFormToken.value = formToken
        val screens = saved.orEmpty().map { ScreenCodec.decode(it) ?: return }
        val current = screens.lastOrNull() ?: return
        backStack.clear()
        backStack.addAll(screens.dropLast(1))
        navigateTo(current, addToBackStack = false)
    }

    // Navigation triggers
    fun navigateTo(screen: Screen, addToBackStack: Boolean = true) {
        if (addToBackStack && screen is Screen.AddDiary && currentScreenState.value != screen) {
            _diaryFormToken.value = java.util.UUID.randomUUID().toString()
        }
        if (addToBackStack) {
            val current = currentScreenState.value
            if (current != screen) {
                if (backStack.isEmpty() || backStack.last() != current) {
                    backStack.add(current)
                }
            }
        }
        currentScreenState.value = screen
        // If navigating to BookDetail, fetch content
        if (screen is Screen.BookDetail) {
            loadBookDetail(screen.bookId)
        }
    }

    /** 문구 회상으로 간다. 기억 서랍 검색어를 이어받을 수 있다. */
    fun openPhraseRecall(query: String = "") {
        navigateTo(Screen.PhraseRecall(query.trim()))
    }

    /**
     * 문구 회상 → 책 상세. 떠나기 전에 현재 화면을 지금 검색어·필터로 바꿔 두어, 뒤로 오면 같은 결과가 보이게 한다
     * (화면 상태는 AnimatedContent를 떠나면 사라진다). 미리 정한 기간은 그 시점의 날짜 범위로 고정돼 돌아온다.
     */
    fun openBookFromPhraseRecall(bookId: Int, query: String, filter: com.example.data.knowledge.RecallFilter) {
        if (currentScreenState.value is Screen.PhraseRecall) {
            currentScreenState.value = Screen.PhraseRecall(query, filter)
        }
        navigateTo(Screen.BookDetail(bookId))
    }

    /**
     * [screen]이 아직 현재 화면일 때만 닫고 true를 돌려준다. 저장 완료처럼 늦게 오는 콜백용으로, 사용자가 이미 떠났으면 아무것도 하지 않는다.
     * 같은 내용의 화면을 다시 열었을 수 있어 동등성이 아니라 인스턴스로 비교한다.
     */
    fun navigateBackIfCurrent(screen: Screen): Boolean {
        if (currentScreenState.value !== screen) return false
        navigateBack()
        return true
    }

    fun navigateBack() {
        if (backStack.isNotEmpty()) {
            val previousScreen = backStack.removeAt(backStack.lastIndex)
            navigateTo(previousScreen, addToBackStack = false)
        } else {
            navigateTo(Screen.Dashboard, addToBackStack = false)
        }
    }

    /** 지금 연 책의 구독. 다른 책을 열면 앞 책의 구독을 끊는다 — 남아 있으면 뒤늦은 방출이 새 책 화면을 앞 책으로 바꾼다. */
    private var bookDetailJob: Job? = null

    private fun loadBookDetail(bookId: Int) {
        bookDetailJob?.cancel()
        if (activeBook.value?.id != bookId) {
            activeBook.value = null
            activeBookDiaries.value = emptyList()
            activeBookDiariesLoadedFor.value = null
        }
        bookDetailJob = viewModelScope.launch {
            launch { repository.getBookById(bookId).collect { activeBook.value = it } }
            launch { repository.getDiariesForBook(bookId).collect { activeBookDiaries.value = it; activeBookDiariesLoadedFor.value = bookId } }
        }
    }

    /** DB에 쓴 책을 화면에 바로 비춘다. 그 사이 다른 책을 열었으면 건드리지 않는다. */
    private fun showIfActive(updated: Book) {
        if (activeBook.value?.id == updated.id) activeBook.value = updated
    }

    // Slider Progress modification
    fun updateBookProgress(bookId: Int, newPage: Int, nowMillis: Long = System.currentTimeMillis(), onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val book = repository.getBookByIdOneShot(bookId)
            if (book != null) {
                val newStatus = when {
                    newPage >= book.totalPages -> "COMPLETED"
                    newPage > 0 -> "READING"
                    else -> book.status // keep same status if To Read
                }
                
                // 이미 완독한 책을 끝 쪽에 다시 놓아도 완독일은 그대로다.
                val endDate = if (newPage >= book.totalPages && book.status != "COMPLETED") java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(nowMillis)) else book.endDate
                val updated = book.copy(
                    currentPage = newPage.coerceIn(0, book.totalPages),
                    status = newStatus,
                    endDate = endDate,
                    // 시작이 빈 책을 «지금»으로 채울 때도 완독일(그날 끝)보다 늦지 않게(startReading · updateReadingStart와 같은 불변식).
                    startDate = if (book.startDate.isEmpty() && newPage > 0) com.example.data.ReadingStart.format(com.example.data.ReadingStart.latestAllowed(nowMillis, endDate)) else book.startDate
                )
                repository.updateBook(updated)
                showIfActive(updated)
                onComplete()
            }
        }
    }

    /**
     * «읽기 시작»: 누른 시각을 시작 값으로 적고 «읽는 중»으로 둔다(완독한 책의 상태는 건드리지 않는다).
     * 이미 시작 값이 있으면 덮지 않는다 — 고치는 것은 [updateReadingStart].
     */
    fun startReading(bookId: Int, atMillis: Long = System.currentTimeMillis(), onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val book = repository.getBookByIdOneShot(bookId) ?: return@launch
            if (book.startDate.isNotBlank()) { onComplete(); return@launch }
            val updated = book.copy(
                status = if (book.status == "COMPLETED") book.status else "READING",
                // 완독한 책이면 시작이 완독일보다 늦지 않게(updateReadingStart와 같은 불변식).
                startDate = com.example.data.ReadingStart.format(minOf(atMillis, com.example.data.ReadingStart.latestAllowed(atMillis, book.endDate)))
            )
            repository.updateBook(updated)
            showIfActive(updated)
            onComplete()
        }
    }

    /**
     * 시작 날짜 · 시각 고치기(분 단위). 상태 · 쪽은 그대로.
     * 지금보다 늦거나 완독일(그날 끝)보다 늦은 값은 쓰지 않고 [onResult]에 false.
     */
    fun updateReadingStart(bookId: Int, atMillis: Long, nowMillis: Long = System.currentTimeMillis(), onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val book = repository.getBookByIdOneShot(bookId) ?: return@launch
            if (atMillis > com.example.data.ReadingStart.latestAllowed(nowMillis, book.endDate)) { onResult(false); return@launch }
            val updated = book.copy(startDate = com.example.data.ReadingStart.format(atMillis))
            repository.updateBook(updated)
            showIfActive(updated)
            onResult(true)
        }
    }

    // Dynamic Category / Bookcase Management
    fun createBookcase(name: String) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                repository.insertBookcase(Bookcase(name = name, isSystem = false))
            }
        }
    }

    fun renameBookcase(bookcase: Bookcase, newName: String) {
        viewModelScope.launch {
            if (newName.isNotBlank() && !bookcase.isSystem) {
                repository.updateBookcase(bookcase.copy(name = newName))
            }
        }
    }

    fun deleteBookcase(bookcaseId: Int) {
        viewModelScope.launch {
            // Filter out default case deletion on UI, but safe-check here
            val bookIds = repository.allBooks.first().filter { it.bookcaseId == bookcaseId }.map { it.id }
            repository.deleteBookcase(bookcaseId) // 책 · 기록은 CASCADE
            bookIds.forEach { forgetPreciseBook(it) }
            if (selectedBookcaseId.value == bookcaseId) {
                selectedBookcaseId.value = null
            }
        }
    }

    // Book ADD / EDIT / DELETE Operations
    fun saveBook(
        id: Int? = null,
        title: String,
        author: String,
        totalPages: Int,
        currentPage: Int,
        coverUrl: String,
        bookcaseId: Int,
        status: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            // Safely resolve bookcaseId before saving to prevent SQLiteConstraintException (ForeignKey failed)
            var resolvedBookcaseId = bookcaseId
            val existingBookcases = database.bookcaseDao().getAllBookcasesOneShot()
            if (existingBookcases.isEmpty()) {
                val defaultId = database.bookcaseDao().insert(Bookcase(name = "기본 책장", isSystem = true)).toInt()
                resolvedBookcaseId = defaultId
            } else if (resolvedBookcaseId <= 0 || !existingBookcases.any { it.id == resolvedBookcaseId }) {
                resolvedBookcaseId = existingBookcases.first().id
            }

            if (id == null) {
                repository.insertBook(
                    Book(
                        title = title,
                        author = author,
                        totalPages = totalPages,
                        currentPage = currentPage,
                        coverUrl = coverUrl,
                        bookcaseId = resolvedBookcaseId,
                        status = status,
                        // «읽고 있는 책»으로 등록 = 지금 읽기 시작(시작 시각이 빈 채로 진척도 · 기록이 열리는 책을 만들지 않는다).
                        startDate = if (currentPage > 0 || status == "READING") com.example.data.ReadingStart.format(System.currentTimeMillis()) else ""
                    )
                )
            } else {
                val currentBook = repository.getBookByIdOneShot(id)
                val existingStartDate = currentBook?.startDate ?: ""
                val existingRating = currentBook?.rating ?: 0
                repository.updateBook(
                    Book(
                        id = id,
                        title = title,
                        author = author,
                        totalPages = totalPages,
                        currentPage = currentPage,
                        coverUrl = coverUrl,
                        bookcaseId = resolvedBookcaseId,
                        status = status,
                        startDate = editedStartDate(currentBook, id, status, currentPage, existingStartDate),
                        // 이미 완독한 책은 제목 수정·책장 이동만으로 완독일이 오늘로 바뀌지 않게 원래 날짜를 지킨다.
                        endDate = if (status == "COMPLETED") {
                            if (currentBook?.status == "COMPLETED") currentBook.endDate else java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
                        } else null,
                        rating = existingRating
                    )
                )
            }
            onComplete()
        }
    }

    /**
     * 고쳐 저장할 때의 시작 값(상세의 [com.example.data.ReadingStart.isStarted]가 기준).
     * - 시작 전 책을 «읽고 있는 책»으로 고쳐 저장 = 그때가 시작(등록과 같은 규칙).
     *   이미 시작한 책(시작 값만 빈 책 포함)은 제목 · 책장만 고쳐도 시작 값을 지어내지 않는다 — 상세의 ✎로 적는다.
     * - «다음에 읽을 책»으로 되돌리고 쪽 0 · 기록 0이면 시작 값을 지운다(그래야 상세도 «시작 전»이다).
     * - 완독 책은 건드리지 않는다(시작이 완독일보다 늦어지지 않게).
     */
    private suspend fun editedStartDate(currentBook: Book?, id: Int, status: String, currentPage: Int, existing: String): String {
        val records = repository.allDiaries.first().count { it.bookId == id }
        val wasStarted = currentBook != null && com.example.data.ReadingStart.isStarted(currentBook, records)
        return when {
            status == "TO_READ" && currentPage == 0 && records == 0 -> ""
            existing.isNotBlank() -> existing
            status == "READING" && !wasStarted -> com.example.data.ReadingStart.format(System.currentTimeMillis())
            else -> existing
        }
    }

    /** 책장만 옮긴다 — 상태 · 시작 값 · 쪽은 그대로(책장을 옮기는 것만으로 «읽기 시작»이 생기거나 상태가 바뀌지 않게). */
    fun moveBookToBookcase(bookId: Int, bookcaseId: Int, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val book = repository.getBookByIdOneShot(bookId) ?: return@launch
            if (database.bookcaseDao().getAllBookcasesOneShot().none { it.id == bookcaseId }) return@launch
            val updated = book.copy(bookcaseId = bookcaseId)
            repository.updateBook(updated)
            showIfActive(updated)
            onComplete()
        }
    }

    fun updateBookRating(bookId: Int, rating: Int, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val book = repository.getBookByIdOneShot(bookId)
            if (book != null) {
                val updated = book.copy(rating = rating.coerceIn(0, 5))
                repository.updateBook(updated)
                showIfActive(updated)
                onComplete()
            }
        }
    }

    fun deleteBook(bookId: Int, onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.deleteBook(bookId)
            forgetPreciseBook(bookId)
            onComplete()
        }
    }

    // Diary CRUD Operations
    /** [photos]: 사진 처리. 기본 [PhotoEdit.Unchanged]는 사진 행을 건드리지 않는다(화면 연결은 P4). */
    fun saveDiary(bookId: Int, page: Int, selectedText: String, notes: String, id: Int? = null, createdAt: Long? = null, photos: PhotoEdit = PhotoEdit.Unchanged, onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.saveDiary(
                Diary(
                    id = id ?: 0,
                    bookId = bookId,
                    page = page,
                    selectedText = selectedText,
                    notes = notes,
                    createdAt = createdAt ?: System.currentTimeMillis()
                ),
                photos
            )
            onComplete()
        }
    }

    /**
     * 사진과 함께 저장한다(명세 §3.5). 사진 쓰기를 ViewModel 스코프에서 하므로 회전·뒤로가기에도 끊기지 않는다.
     * 사진 파일 저장과 행 커밋을 [photoIoMutex]로 묶어, sweep이 아직 행이 없는 새 파일을 지우지 못하게 한다.
     * 파일을 쓴 뒤 저장이 실패해 남은 파일은 다음 앱 시작의 sweep이 걷는다.
     * @param onComplete 저장하지 못한 사진 수를 받는다(사진이 실패해도 글은 저장된다).
     */
    fun saveDiaryWithPhotos(
        bookId: Int,
        page: Int,
        selectedText: String,
        notes: String,
        id: Int? = null,
        createdAt: Long? = null,
        photos: PhotoInput,
        onFailure: () -> Unit = {},
        onComplete: (failedPhotos: Int) -> Unit
    ) {
        if (_diarySaving.value) return
        _diarySaving.value = true
        photoSavesInFlight++
        viewModelScope.launch {
            try {
                var failed = 0
                suspend fun store(source: Uri, rotation: Float, flipped: Boolean): String? =
                    photoStore.save(source, rotation, flipped).also { if (it == null) failed++ }

                val committed = try {
                    photoIoMutex.withLock {
                        val edit = when (photos) {
                            PhotoInput.Unchanged -> PhotoEdit.Unchanged
                            is PhotoInput.Slots -> PhotoEdit.Set(
                                photos.slots.mapNotNull { slot ->
                                    when (slot) {
                                        is PhotoInputSlot.Existing -> PhotoSlot.Existing(slot.photoId)
                                        is PhotoInputSlot.New -> store(slot.source, slot.rotation, slot.flipped)?.let { PhotoSlot.New(it) }
                                        is PhotoInputSlot.Replace -> store(slot.source, slot.rotation, slot.flipped)?.let { PhotoSlot.New(it) }
                                            ?: PhotoSlot.Existing(slot.photoId)
                                    }
                                }
                            )
                        }
                        repository.saveDiary(
                            Diary(
                                id = id ?: 0,
                                bookId = bookId,
                                page = page,
                                selectedText = selectedText,
                                notes = notes,
                                createdAt = createdAt ?: System.currentTimeMillis()
                            ),
                            edit
                        )
                    }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 디스크 부족·책 동시 삭제 등. 앱을 죽이지 않고 화면의 입력을 남긴다. 행은 트랜잭션이라 남지 않는다.
                    false
                }
                if (committed) onComplete(failed) else onFailure()
            } finally {
                _diarySaving.value = false
                photoSavesInFlight--
                if (photoSavesInFlight == 0) {
                    deferredCameraTempFiles.forEach { it.delete() }
                    deferredCameraTempFiles.clear()
                }
            }
        }
    }

    /**
     * 화면을 떠날 때 촬영 임시 파일을 지운다. 저장이 아직 그 파일을 읽고 있으면 저장이 끝난 뒤로 미룬다(명세 P4 선행).
     */
    fun releaseCameraTempFiles(cacheDir: java.io.File) {
        if (photoSavesInFlight == 0) CameraTempFiles.deleteAll(cacheDir)
        else deferredCameraTempFiles += CameraTempFiles.list(cacheDir)
    }

    /** 편집 화면이 처음 그릴 사진(표시 순서). 진행 중인 저장이 끝난 뒤 읽는다(옛 목록으로 이어서 저장하면 방금 넣은 사진이 지워진다). */
    suspend fun loadPhotos(diaryId: Int): List<RecallPhoto> {
        val rows = photoIoMutex.withLock { repository.photosFor(diaryId) }
        return withContext(Dispatchers.IO) { rows.map { RecallPhoto(it.id, photoStore.fileFor(it.path)) } }
    }

    /**
     * 복원된 새 기록 초안이 이미 저장됐는가. 저장 중 앱이 내려가면 번들에는 저장 전 화면과 초안이 남는다.
     * 작성 시각은 폼을 연 순간에 정해져 저장에 그대로 쓰이므로 책 + 작성 시각으로 정확히 찾는다.
     * 저장이 끝나지 않았으면 행이 없어(트랜잭션) false이고 초안을 잃지 않는다.
     * 편집에는 쓰지 않는다. 다시 저장해도 기록이 중복되지 않고, 사진 변경의 커밋 여부는 화면이 기준 사진 id로 가린다(OcrDiaryScreen.draftBaseIds).
     */
    suspend fun isNewDiaryAlreadySaved(bookId: Int, createdAt: Long): Boolean = photoIoMutex.withLock {
        repository.allDiaries.first().any { it.bookId == bookId && it.createdAt == createdAt }
    }

    private val backupRestore = BackupRestore(application, database, photoStore)
    private val _backupState = MutableStateFlow<BackupState>(BackupState.Idle)
    /** 백업 파일 만들기·복원 진행과 결과(명세 §3.6). 화면은 Running이면 진행 표시, 결과면 다이얼로그. */
    val backupState: StateFlow<BackupState> = _backupState

    /**
     * 사용자가 SAF로 고른 위치([openOutput])에 zip을 쓴다. 사진 저장·sweep과 겹치지 않게 [photoIoMutex] 안에서.
     * 키 저장소·설정은 넣지 않는다(BackupArchive). 자동 실행 0 — 설정 화면의 버튼에서만 불린다.
     * [discard]: 실패하면 부른다 — 화면이 SAF로 이미 만든 빈·반쯤 쓴 zip 문서를 지운다(정상 백업처럼 보이지 않게).
     */
    fun createBackup(openOutput: () -> java.io.OutputStream?, discard: () -> Unit = {}) {
        if (_backupState.value is BackupState.Running) return
        _backupState.value = BackupState.Running(restoring = false, done = 0, total = 0)
        viewModelScope.launch {
            _backupState.value = try {
                withContext(Dispatchers.IO) {
                    photoIoMutex.withLock {
                        val out = openOutput() ?: return@withLock BackupState.Error(restoring = false, message = BACKUP_WRITE_ERROR)
                        val manifest = out.use { stream ->
                            backupRestore.createBackup(stream) { done, total ->
                                _backupState.value = BackupState.Running(restoring = false, done = done, total = total)
                            }
                        }
                        BackupState.Created(manifest.books, manifest.diaries, manifest.photoFiles)
                    }
                }
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { runCatching(discard) }
                throw e
            } catch (e: Exception) {
                BackupState.Error(restoring = false, message = BACKUP_WRITE_ERROR)
            }
            if (_backupState.value is BackupState.Error) withContext(Dispatchers.IO) { runCatching(discard) }
        }
    }

    /** [openInput]의 zip으로 기록을 **교체**한다(병합 0). 화면이 확인 다이얼로그를 거친 뒤에만 부른다. 실패하면 기존 기록 그대로. */
    fun restoreBackup(openInput: () -> java.io.InputStream?) {
        if (_backupState.value is BackupState.Running) return
        _backupState.value = BackupState.Running(restoring = true, done = 0, total = 0)
        viewModelScope.launch {
            _backupState.value = try {
                withContext(Dispatchers.IO) {
                    photoIoMutex.withLock {
                        val input = openInput() ?: return@withLock BackupState.Error(restoring = true, message = RESTORE_READ_ERROR)
                        when (val outcome = input.use { backupRestore.restore(it) }) {
                            is RestoreOutcome.Restored -> BackupState.Restored(outcome.books, outcome.diaries, outcome.photoFiles, outcome.missingPhotos)
                            is RestoreOutcome.Rejected -> BackupState.Error(restoring = true, message = rejectMessage(outcome.reason))
                            RestoreOutcome.Failed -> BackupState.Error(restoring = true, message = RESTORE_FAILED)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackupState.Error(restoring = true, message = RESTORE_READ_ERROR)
            }
            if (_backupState.value is BackupState.Restored) {
                // DB가 통째로 바뀌었으므로 저장 전 정밀 분석 결과도 모두 버린다 — 늦게 온 결과가 옛 id로 쓰지 않게 작업부터 끊는다(설계 §3).
                resetPreciseOcrState()
                pendingEditJob?.cancel()
                precisePending.value = null
                runCatching { pendingIo { precisePendingStore.deleteAll() } }
                // 교체 전 화면 상태(열린 책·예시 표식)를 버린다.
                sampleMarks.value = readSampleMarks()
                bookDetailJob?.cancel()
                activeBook.value = null
                selectedBookcaseId.value = null
                activeBookDiaries.value = emptyList()
                backStack.clear()
                backStack.add(Screen.Dashboard)
                currentScreenState.value = Screen.Settings
            }
        }
    }

    fun dismissBackupResult() {
        if (_backupState.value !is BackupState.Running) _backupState.value = BackupState.Idle
    }

    private fun rejectMessage(reason: BackupArchive.Reason?): String = when (reason) {
        BackupArchive.Reason.NEWER_VERSION -> "이 백업 파일은 더 새 버전의 앱에서 만들어졌어요. 앱을 업데이트한 뒤 다시 시도해 주세요."
        BackupArchive.Reason.NOT_ZIP, BackupArchive.Reason.NO_MANIFEST -> "문장서랍 백업 파일이 아니에요."
        BackupArchive.Reason.IO_ERROR -> "파일을 읽거나 임시로 풀지 못했어요(저장 공간·연결을 확인해 주세요). 백업 파일은 지우지 말고 그대로 두세요."
        BackupArchive.Reason.UNSAFE_PATH, BackupArchive.Reason.UNKNOWN_ENTRY -> "백업 파일에 허용되지 않는 항목이 있어 복원하지 않았어요."
        else -> "백업 파일이 손상되었거나 읽을 수 없어요."
    } + " 지금 기록은 그대로입니다."

    /** 고아 파일 정리. 반환 = 지운 개수. */
    internal suspend fun sweepOrphanPhotos(): Int = photoIoMutex.withLock {
        photoStore.sweep(repository.allPhotoPaths().toSet())
    }

    fun deleteDiary(diaryId: Int) {
        viewModelScope.launch {
            repository.deleteDiary(diaryId) // 열린 책의 목록은 loadBookDetail의 구독이 갱신한다
            if (preciseRequestOwner?.diaryId == diaryId) resetPreciseOcrState() // 소유자가 사라지면 요청을 끊는다
            if (precisePending.value?.owner?.diaryId == diaryId) {
                pendingEditJob?.cancel()
                precisePending.value = null
            }
            runCatching { pendingIo { precisePendingStore.deleteDiary(diaryId) } }
        }
    }

    /**
     * 크롭된 페이지 이미지에서 텍스트를 추출한다. 결과는 있는 그대로 전달하며 가짜 문장으로 채우지 않는다(ADR-002 Q2).
     * Gemini 경로는 여기서 호출하지 않는다 — 키 등록·동의·사진마다 확인을 거치는 [processPreciseAnalysis]만 쓴다(ADR-002 Q3).
     */
    /** 진행 중인 인식 작업의 소유자. 새 요청·리셋 시 취소해 오래된 결과가 다른 화면의 편집창을 덮어쓰지 못하게 한다. */
    private var ocrJob: Job? = null

    fun processUnderlineOcr(bitmap: Bitmap) {
        if (anyOcrRunning()) return // 재진입 방지(공개 상태가 아니라 Job으로 판정)
        cancelPreselect()
        ocrJob = viewModelScope.launch {
            ocrState.value = OcrState.Processing
            val result = extractSafely(bitmap, textExtractor)
            ensureActive()
            ocrState.value = result.state // 결과 글을 먼저 — 미리 선택이 결과 표시를 늦추지 않게
            // 호출자가 준 비트맵은 회수하지 않는다(전과 같음).
            if (hasWords(result.lines)) startPreselect(bitmap, result.lines!!, recycleAfter = false)
        }
    }

    /**
     * 미리 선택은 인식 Job([ocrJob])과 따로 돈다 — 결과 글이 나온 뒤에는 새 인식 · 정밀 분석 요청을 main과 똑같이 받는다
     * ([anyOcrRunning]은 이 Job을 보지 않는다). 새 인식 · 정밀 분석 · 화면 리셋이 오면 취소되고 값은 null.
     */
    private var preselectJob: Job? = null

    /** 미리 선택 계산(테스트가 느린 계산을 흉내 내려고 바꿔 끼운다). */
    @VisibleForTesting
    internal var preselectRunner: suspend (Bitmap, List<OcrLine>) -> List<UnderlinePreselect.Word>? =
        { bitmap, lines -> preselectSafely(bitmap, lines) }

    private fun hasWords(lines: List<OcrLine>?) = lines != null && lines.any { it.words.isNotEmpty() }

    /**
     * 같은 비트맵으로 미리 선택을 돌린다. [recycleAfter]면 이 Job이 끝날 때 비트맵을 회수한다(계산이 끝난 뒤 · 시작 전 취소 포함).
     * 자기 Job이 아직 취소되지 않았을 때만 값을 기록한다.
     */
    private fun startPreselect(bitmap: Bitmap, lines: List<OcrLine>, recycleAfter: Boolean) {
        preselectJob?.cancel()
        val job = viewModelScope.launch {
            val words = preselectRunner(bitmap, lines)
            ensureActive()
            underlinePreselect.value = words
        }
        if (recycleAfter) job.invokeOnCompletion { bitmap.recycle() }
        preselectJob = job
    }

    /** 화면이 보여 주던 사진을 지우거나 바꿀 때 — 앞 사진의 미리 선택이 새 사진 화면에 남지 않게 비운다. */
    fun clearUnderlinePreselect() = cancelPreselect()

    private fun cancelPreselect() {
        preselectJob?.cancel()
        preselectJob = null
        underlinePreselect.value = null
    }

    /**
     * 밑줄 «미리 선택»(SPIKE §4-2): 마지막 기본(온디바이스) 인식의 어절마다 밑줄 여부. 인식 뒤 같은 비트맵으로
     * [UnderlinePreselect]를 불러 얻는다. 결과 화면이 어절 칩으로 보여 주고, 편집창이 인식 결과 그대로면 켜진 어절만으로 바꿔 시작한다(OcrDiaryScreen — 칩을 고친 뒤에는 버튼을 눌렀을 때만 바뀐다).
     * 상자가 없는 결과 · 검출 실패는 null. 정밀 분석을 시작하면 null로 비운다(그 결과로 바꿀 수 있어 옛 값이 남지 않게).
     */
    val underlinePreselect = MutableStateFlow<List<UnderlinePreselect.Word>?>(null)

    /**
     * 사진 URI에서 디코드(다운샘플+EXIF) → 회전/플립 → 크롭 → 추출까지 viewModelScope에서 수행한다.
     * 화면 스코프가 아니라 ViewModel 스코프에서 돌기 때문에 회전·뒤로가기로 화면이 사라져도 Processing에 고착되지 않는다.
     */
    fun processUnderlineOcr(
        imageUri: Uri,
        rotationDegrees: Float,
        flipped: Boolean,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float
    ) {
        if (anyOcrRunning()) return // 같은 사진에 두 경로가 동시에 돌아 결과가 서로 덮어쓰는 것을 막는다
        cancelPreselect()
        ocrJob = runOcrPipeline(ocrState, textExtractor, imageUri, rotationDegrees, flipped, cropLeft, cropTop, cropRight, cropBottom, preselect = true)
    }

    private fun anyOcrRunning() = ocrJob?.isActive == true || preciseJob?.isActive == true

    /**
     * 공용 파이프라인: 디코드 → 추출 → 상태 기록. 두 경로(온디바이스/정밀)가 상태·Job·추출기만 다르게 공유한다.
     * - 크롭 비트맵은 정상으로 끝나면 회수(try/finally) · 취소되면 추출기가 아직 읽을 수 있어 GC에 맡긴다
     * - 결과는 자기 Job이 아직 현재 Job일 때만 기록(취소된 옛 작업이 새 작업의 상태를 덮어쓰지 않게)
     */
    private fun runOcrPipeline(
        state: MutableStateFlow<OcrState>,
        extractor: TextExtractor,
        imageUri: Uri,
        rotationDegrees: Float,
        flipped: Boolean,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float,
        /** true = 기본 경로: 인식 뒤 같은 비트맵으로 밑줄 미리 선택([underlinePreselect])을 채운다. */
        preselect: Boolean = false,
        /** 글을 얻었을 때 상태를 기록하기 **전에** 부른다(정밀 분석 = 파일에 먼저 남긴다). false면 상태는 Success 대신 Idle(다른 화면으로 넘어감). */
        onText: (suspend (String) -> Boolean)? = null
    ): Job = viewModelScope.launch {
        state.value = OcrState.Processing
        val cropped = withContext(Dispatchers.Default) {
            BitmapDecoding.decodeForOcr(getApplication(), imageUri, rotationDegrees, flipped, cropLeft, cropTop, cropRight, cropBottom)
        }
        if (cropped == null) {
            // 디코드 실패는 그 자리에서 오류로 끝낸다. 대체 이미지로 인식을 돌리지 않는다.
            ensureActive()
            state.value = OcrState.Error(DECODE_ERROR_MESSAGE)
            return@launch
        }
        val bitmapWidth = cropped.width
        val bitmapHeight = cropped.height
        OcrBoxDump.reset()
        var handedOff = false
        try {
            val result = extractSafely(cropped, extractor)
            // 디버그 빌드만: 기준 자료 측정용 상자 TSV를 앱 저장소에(릴리스 = 빈 스텁, 네트워크 0)
            OcrBoxDump.finish(getApplication(), imageUri, rotationDegrees, flipped, cropLeft, cropTop, cropRight, cropBottom, bitmapWidth, bitmapHeight)
            ensureActive() // 취소됐으면 여기서 끝. 옛 작업의 결과가 새 상태를 덮어쓰지 않는다
            val publish = (result.state as? OcrState.Success)?.let { onText?.invoke(it.text) } ?: true
            ensureActive()
            state.value = if (publish) result.state else OcrState.Idle // 결과 글을 먼저 — 미리 선택이 결과 표시를 늦추지 않게
            if (preselect && hasWords(result.lines)) {
                // 이 Job은 여기서 끝난다. 비트맵은 미리 선택 Job이 끝날 때 회수한다.
                startPreselect(cropped, result.lines!!, recycleAfter = true)
                handedOff = true
            }
        } finally {
            // 취소됐으면 회수하지 않고 GC에 맡긴다: 추출기(ML Kit)는 취소돼도 자기 작업을 끝까지 돌며 이 비트맵을 계속 읽을 수 있다
            // (MlKitTextExtractor의 대기는 취소되면 바로 풀린다). 정상으로 끝난 경우에만 바로 회수한다.
            if (!handedOff && isActive) cropped.recycle()
        }
    }

    // ---- 정밀 분석 경로: 기본 경로(ocrState)와 상태를 분리해 결과가 편집창을 조용히 덮어쓰지 않게 한다 ----
    val preciseOcrState = MutableStateFlow<OcrState>(OcrState.Idle)
    private var preciseJob: Job? = null
    private var preciseOwner: PrecisePendingStore.Owner? = null
    /** 도는 정밀 분석 요청의 소유자(«전송하고 분석»을 누른 순간 정함). */
    private var preciseRequestOwner: PrecisePendingStore.Owner? = null
    /** 지금 정밀 분석 범위를 가진 폼(diaryFormToken 기반 formKey). [leavePreciseScope]는 이 폼만 비운다. */
    private var preciseScopeToken: String? = null
    /** 도는 요청을 보낸 폼. 결과가 왔을 때 그 폼이 아직 범위를 가질 때만 «이 화면에서 받음»(Success)으로 내보낸다. */
    private var preciseRequestToken: String? = null

    /** 저장 전 정밀 분석 결과(파일과 같은 내용). 화면의 «정밀 분석 결과» 칸이 그린다. null = 칸 없음. */
    data class PrecisePending(val owner: PrecisePendingStore.Owner, val receivedAt: Long, val text: String)
    val precisePending = MutableStateFlow<PrecisePending?>(null)
    /** 마지막 정밀 분석 결과를 기기 파일에 남겼는지. false면 화면이 «기기에 남기지 못했어요 — 저장 전 앱을 닫으면 사라져요»를 알린다. */
    val preciseLastPersisted = MutableStateFlow(true)
    private var pendingEditJob: Job? = null

    /** 보류 파일 IO는 모두 여기로: IO 스레드 + 프로세스 단위 잠금 하나로 줄 세운다(설계 §3 쓰기 순서). */
    private suspend fun <T> pendingIo(block: () -> T): T =
        withContext(Dispatchers.IO) { pendingMutex.withLock { block() } }

    /**
     * 화면 진입 시 호출. 소유자(책/일기)가 바뀐 경우에만 진행 중 작업을 버린다.
     * 회전 등 화면 재생성에서는 소유자가 같으므로 유료 요청과 그 결과가 살아남는다. 보류 결과는 파일에서 다시 읽는다.
     */
    fun enterPreciseScope(bookId: Int, diaryId: Int?, scopeToken: String = "") {
        val owner = PrecisePendingStore.Owner(bookId, diaryId)
        preciseScopeToken = scopeToken // 같은 소유자로 다시 들어와도 지금 폼이 범위를 가진다
        if (preciseOwner != owner) {
            // 도는 요청은 끊지 않는다 — 결과는 요청한 소유자의 파일에 쓴다(LC 게이트 2). 끝난 상태(성공 · 오류)만 비운다.
            if (preciseJob?.isActive != true) preciseOcrState.value = OcrState.Idle
            preciseOwner = owner
            precisePending.value = null
            // 앞 소유자의 대기 편집 저장은 끊지 않는다 — 소유자별 파일이라 섞이지 않고, 끊으면 마지막 편집을 잃는다
            viewModelScope.launch {
                val read = runCatching { pendingIo { precisePendingStore.read(owner) } }.getOrNull()
                if (preciseOwner == owner && precisePending.value == null && read != null) {
                    precisePending.value = PrecisePending(owner, read.receivedAt, read.text)
                }
            }
        }
    }

    /**
     * 기록 화면을 정말로 떠남(재생성 아님). 그 폼에서 받은 «이 화면에서 받음» 표시가 다음 폼으로 넘어가지 않게 소유자를 비운다
     * (같은 책의 다음 새 기록은 결과를 파일에서 다시 읽어 «다른 새 기록에서 받은 결과»로 본다 — LC 게이트 1-가 · 나).
     * 도는 요청은 끊지 않는다 — 결과는 요청 소유자의 파일에 쓰이고 상태는 Idle로 끝난다.
     */
    fun leavePreciseScope(scopeToken: String = "") {
        // 화면 전환 애니메이션 뒤에 도는 옛 폼의 정리가 이미 들어온 새 폼의 범위를 지우지 않게 — 지금 범위의 폼만 비운다
        if (scopeToken != preciseScopeToken) return
        preciseOwner = null
        precisePending.value = null
        if (preciseJob?.isActive != true) preciseOcrState.value = OcrState.Idle
    }

    /** 칸에서 글을 고침. 화면에는 바로, 파일에는 입력이 멈춘 뒤 한 번 쓴다. 이미 지워진 파일은 되살리지 않는다. */
    fun editPrecisePending(text: String) {
        val current = precisePending.value ?: return
        precisePending.value = current.copy(text = text)
        pendingEditJob?.cancel()
        pendingEditJob = viewModelScope.launch {
            delay(PENDING_EDIT_DEBOUNCE_MS)
            runCatching { pendingIo { precisePendingStore.updateText(current.owner, text) } }
        }
    }

    /** 칸 지우기: 파일을 바로 지우고 지운 것을 돌려준다(실행 취소는 [restorePrecisePending]). 화면을 떠나도 지우기는 끝나 있다. */
    fun deletePrecisePending(): PrecisePending? {
        val current = precisePending.value ?: return null
        pendingEditJob?.cancel()
        precisePending.value = null
        viewModelScope.launch { runCatching { pendingIo { precisePendingStore.delete(current.owner) } } }
        return current
    }

    /** 지우기 실행 취소. 그 사이 다른 소유자로 옮겼거나 새 결과가 왔으면 덮지 않는다. */
    fun restorePrecisePending(deleted: PrecisePending) {
        if (preciseOwner != deleted.owner || precisePending.value != null) return
        precisePending.value = deleted
        viewModelScope.launch {
            runCatching { pendingIo { precisePendingStore.write(deleted.owner, PrecisePendingStore.Pending(deleted.receivedAt, deleted.text)) } }
        }
    }

    /**
     * 기록 저장 **성공 뒤**에만 부른다. 지우는 것은 받은 시각이 [handledReceivedAt](이 화면에서 받았거나 바꾸기 · 덧붙이기로 쓴 결과)에
     * 든 결과뿐이다 — 손대지 않은 다른 기록의 결과는 저장으로 지우지 않는다(LC 게이트 1-나). 대기 중인 편집 저장을 먼저 끊는다.
     */
    fun clearPrecisePendingAfterSave(bookId: Int, diaryId: Int?, handledReceivedAt: Set<Long>) {
        val owner = PrecisePendingStore.Owner(bookId, diaryId)
        val shown = precisePending.value
        if (shown?.owner == owner && shown.receivedAt in handledReceivedAt) {
            pendingEditJob?.cancel()
            precisePending.value = null
        }
        viewModelScope.launch {
            runCatching {
                pendingIo {
                    val onDisk = precisePendingStore.read(owner)
                    if (onDisk != null && onDisk.receivedAt in handledReceivedAt) precisePendingStore.delete(owner)
                }
            }
        }
    }

    /** 책이 지워졌다: 그 책의 진행 중 정밀 분석 · 편집 저장을 먼저 끊고 폴더를 지운다. */
    private suspend fun forgetPreciseBook(bookId: Int) {
        if (preciseRequestOwner?.bookId == bookId) resetPreciseOcrState() // 소유자가 사라질 때만 요청을 끊는다
        if (preciseOwner?.bookId == bookId) {
            pendingEditJob?.cancel()
            precisePending.value = null
        }
        runCatching { pendingIo { precisePendingStore.deleteBook(bookId) } }
    }

    /** 앱 시작 1회: DB에 없는 책 · 기록의 보류 파일 정리. DB 조회가 실패하면(예외) 아무것도 지우지 않는다. */
    internal suspend fun sweepOrphanPrecisePending(
        loadIds: suspend () -> Pair<Set<Int>, Map<Int, Set<Int>>> = {
            val books = repository.allBooks.first()
            val diaries = repository.allDiaries.first()
            books.map { it.id }.toSet() to diaries.groupBy { it.bookId }.mapValues { (_, d) -> d.map { it.id }.toSet() }
        }
    ): Int {
        // 조회가 실패하면 빈 목록으로 넘기지 않는다(전부 지워진다) — 다음 시작으로 미룬다
        val (books, byBook) = try { loadIds() } catch (e: CancellationException) { throw e } catch (e: Exception) { return 0 }
        return pendingIo { precisePendingStore.sweep(books, byBook) }
    }

    /**
     * 사진을 사용자 본인 키로 Google Gemini에 보내 분석한다. 키 등록과 사진 전송 동의가 모두 없으면 **호출하지 않고** 오류로 끝난다.
     * 화면은 이 함수를 호출하기 전에 매번 확인 다이얼로그를 띄운다(사진마다 명시적 행위).
     */
    fun processPreciseAnalysis(
        imageUri: Uri,
        rotationDegrees: Float,
        flipped: Boolean,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float,
        /** 화면이 넘기는 소유자(책 · 기록). 넘기면 이것으로 정한다 — 범위 상태에 기대지 않아 파일에 못 남기는 길이 없다. */
        bookId: Int? = null,
        diaryId: Int? = null
    ) {
        // stateIn 파생값이 아니라 원천 상태를 직접 본다(동의 토글 직후의 지연에 영향받지 않게)
        if (!(geminiKeyRegistered.value && geminiPhotoConsent.value)) {
            preciseOcrState.value = OcrState.Error(CONSENT_REQUIRED_MESSAGE)
            return
        }
        if (anyOcrRunning()) return
        val owner = if (bookId != null) PrecisePendingStore.Owner(bookId, diaryId) else preciseOwner // 없으면(시험 등) 파일에 남기지 않는다
        preciseRequestOwner = owner // 소유자 키는 요청한 순간 정한다(LC 게이트 2)
        val requestToken = preciseScopeToken
        preciseRequestToken = requestToken
        cancelPreselect() // 정밀 결과로 바꿀 수 있으므로 앞선 기본 인식의 미리 선택은 비운다
        preciseJob = runOcrPipeline(preciseOcrState, preciseExtractor, imageUri, rotationDegrees, flipped, cropLeft, cropTop, cropRight, cropBottom) { text ->
            // 성공한 결과만 남긴다(오류면 앞 결과 그대로). 화면 상태보다 파일이 먼저 — 그 사이 프로세스가 죽어도 남게.
            val receivedAt = System.currentTimeMillis()
            if (owner == null) return@runOcrPipeline true
            // 같은 소유자가 화면에 떠 있어도 요청한 폼이 아니면(같은 책의 다른 새 기록) «이 화면에서 받음»이 아니다(LC 재게이트 차단 1):
            // 칸에는 보이되(제목 = «다른 새 기록에서 받은 결과») Success를 내보내지 않아 그 폼의 «받음 · 저장 때 지움» 목록에 들지 않는다.
            val shown = preciseOwner == owner
            val here = shown && preciseScopeToken == requestToken
            if (shown) pendingEditJob?.cancel()
            // 파일 쓰기 실패(저장 공간 등)로 앱이 죽거나 결과를 잃지 않는다 — 메모리 칸에는 남기고 화면이 알린다
            val persisted = try {
                pendingIo { precisePendingStore.write(owner, PrecisePendingStore.Pending(receivedAt, text)) }
                true
            } catch (e: CancellationException) {
                throw e // 책 삭제 · 복원으로 끊긴 요청은 메모리에도 되살리지 않는다
            } catch (e: Exception) {
                false
            }
            preciseLastPersisted.value = persisted
            // 떠난 화면의 결과는 파일에만 둔다. 같은 소유자를 연 다른 폼에는 칸으로만 보인다
            if (shown) precisePending.value = PrecisePending(owner, receivedAt, text)
            here // 다른 화면으로 넘어갔으면 그 화면에 «남겼어요»를 띄우지 않는다
        }
    }

    fun resetPreciseOcrState() {
        preciseJob?.cancel()
        preciseJob = null
        preciseOcrState.value = OcrState.Idle
    }

    /** 인식 결과 상태 + 엔진이 준 줄·어절 상자(글을 얻었을 때만, 아니면 null). */
    private class Extraction(val state: OcrState, val lines: List<OcrLine>?)

    /** 어떤 엔진을 쓰는지는 호출부에서 항상 명시한다(기본값 없음 — 온디바이스/외부 전송 선택이 diff에 드러나게). */
    private suspend fun extractSafely(bitmap: Bitmap, extractor: TextExtractor): Extraction = try {
        when (val outcome = extractor.extract(bitmap)) {
            is OcrOutcome.Text -> Extraction(OcrState.Success(outcome.text), outcome.lines)
            OcrOutcome.NoText -> Extraction(OcrState.Error(NO_TEXT_MESSAGE), null)
            is OcrOutcome.Failed -> Extraction(OcrState.Error(outcome.message), null)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // 인터페이스는 "던지지 않는다"를 강제하지 못하므로 마지막 방어선. Processing에 고착되지 않게 한다.
        Extraction(OcrState.Error(ENGINE_ERROR_MESSAGE), null)
    }

    /**
     * 인식에 쓴 그 비트맵(회수 전)으로 밑줄 미리 선택. 실패해도 인식 결과는 그대로 둔다(null) — 동작 변화 0.
     * 회색조 배열(긴 변 2048 기준 약 12MB)이 모자라면 OOM도 여기서 삼킨다.
     */
    private suspend fun preselectSafely(bitmap: Bitmap, lines: List<OcrLine>): List<UnderlinePreselect.Word>? {
        if (lines.none { it.words.isNotEmpty() }) return null
        return withContext(Dispatchers.Default) {
            try {
                UnderlinePreselect.forLines(BitmapDecoding.toGray(bitmap), bitmap.width, bitmap.height, lines)
            } catch (e: Exception) {
                Log.w("ReadingViewModel", "underline preselect failed: ${e.javaClass.simpleName}")
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }

    companion object {
        /**
         * 사진 파일 저장 + 행 커밋 ↔ sweep 직렬화. 참조 목록을 읽은 뒤 저장된 새 파일을 sweep이 지우는 경쟁을 막는다.
         * Activity가 다시 만들어지면 ViewModel이 둘일 수 있어 프로세스 단위로 둔다.
         */
        private val photoIoMutex = Mutex()
        private val photoSweepStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        /** 정밀 분석 보류 파일 쓰기 · 지우기 · 정리 직렬화(프로세스 단위 — ViewModel이 둘일 수 있다). */
        private val pendingMutex = Mutex()
        internal const val PENDING_EDIT_DEBOUNCE_MS = 500L

        const val NO_TEXT_MESSAGE = "글자를 찾지 못했어요. 더 밝게, 더 가까이 찍어 다시 시도하거나 직접 입력해 주세요."
        const val ENGINE_ERROR_MESSAGE = "글자 인식 중 오류가 났어요. 다시 시도하거나 직접 입력해 주세요."
        const val DECODE_ERROR_MESSAGE = "사진을 읽지 못했어요. 다시 촬영하거나 다른 사진을 골라 주세요."
        const val BACKUP_WRITE_ERROR = "백업 파일을 저장하지 못했어요. 다른 위치를 골라 다시 시도해 주세요."
        const val RESTORE_READ_ERROR = "백업 파일을 읽지 못했어요. 지금 기록은 그대로입니다."
        const val RESTORE_FAILED = "복원 중 문제가 생겨 되돌렸어요. 지금 기록은 그대로입니다."
        const val CONSENT_REQUIRED_MESSAGE = "정밀 분석을 쓰려면 설정에서 Gemini API 키를 등록하고 사진 전송에 동의해야 해요."

        internal const val KEY_THEME_ID = "theme_id"
        internal const val DEFAULT_THEME_ID = 1
        // Theme.kt `appColorScheme`의 when · SettingsScreen 테마 목록과 같이 바꾼다(빠뜨리면 새 테마가 재시작 때 1로 돌아간다).
        private val THEME_IDS = 1..9

        /** 저장된 테마 id가 지금 있는 테마(1..9)가 아니면 기본 테마로 연다. */
        internal fun themeIdOrDefault(stored: Int): Int = if (stored in THEME_IDS) stored else DEFAULT_THEME_ID
    }

    /** 실패 안내만 지운다(진행 중 인식 · 성공 결과 · 미리 선택은 그대로). */
    fun clearOcrError() {
        if (ocrState.value is OcrState.Error) ocrState.value = OcrState.Idle
    }

    fun resetOcrState() {
        ocrJob?.cancel() // 화면 이탈/진입 시 진행 중 작업도 버린다. 완료돼도 다른 화면에 결과를 흘리지 않는다
        ocrJob = null
        ocrState.value = OcrState.Idle
        cancelPreselect()
    }
}
