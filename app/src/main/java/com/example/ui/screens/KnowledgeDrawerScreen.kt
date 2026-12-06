package com.example.ui.screens

import com.example.ui.theme.inHandwriting
import com.example.ui.theme.noteFont
import com.example.ui.theme.quoteFont

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Book
import com.example.data.Diary
import com.example.data.knowledge.BookComparison
import com.example.data.knowledge.BipartiteLayout
import com.example.data.knowledge.BookMatch
import com.example.data.knowledge.GraphHit
import com.example.data.knowledge.MatchedRecord
import com.example.data.knowledge.QuoteSource
import com.example.data.knowledge.SharedWord
import com.example.data.export.MarkdownExport
import com.example.data.export.SafDocumentTree
import com.example.ui.viewmodel.ExportState
import com.example.ui.viewmodel.ReadingViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 기억 서랍 — 책 사이의 연결(ADR-003).
 * "연결"은 서로 다른 책 2권 이상의 기록에 함께 나온 단어다(Q1). 계산은 [ReadingViewModel.sharedWords]가 DB 변경 시에만 한다(Q4).
 * 단어는 형태소 분석 없는 휴리스틱으로 뽑으므로 "함께 나온 단어"라 부르고 항상 원문 구절과 함께 보인다(Q2).
 */
@Composable
fun KnowledgeDrawerScreen(
    viewModel: ReadingViewModel,
    modifier: Modifier = Modifier
) {
    val books by viewModel.books.collectAsState()
    val diaries by viewModel.diaries.collectAsState()
    val sharedWords by viewModel.sharedWords.collectAsState()
    val exportState by viewModel.exportState.collectAsState()
    val context = LocalContext.current
    // 사용자가 고른 폴더(SAF). 이번 한 번만 쓰므로 영구 권한은 잡지 않는다.
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.exportMarkdown(SafDocumentTree(context.applicationContext, uri))
    }
    KnowledgeDrawerContent(
        books = books,
        diaries = diaries,
        sharedWords = sharedWords,
        onBack = { viewModel.navigateBack() },
        modifier = modifier,
        onOpenPhraseRecall = { q -> viewModel.openPhraseRecall(q) },
        onExportMarkdown = { folderPicker.launch(null) },
        exportState = exportState
    )
    ExportResultDialog(state = exportState, onDismiss = { viewModel.dismissExportResult() })
}

/**
 * 마크다운 내보내기 결과(STAGE2-PLAN ②). Done/Error일 때만 그린다. 상태만 받는 stateless 컴포저블이라 스크린샷 테스트가 그린다.
 * 건너뛴 파일은 «덮어쓰지 않았다»를 분명히 적는다(ADR-004 Q7).
 */
@Composable
fun ExportResultDialog(state: ExportState, onDismiss: () -> Unit) {
    if (state !is ExportState.Done && state !is ExportState.Error) return
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("knowledgedrawer_export_result"),
        title = {
            Text(if (state is ExportState.Done) "마크다운 내보내기 결과" else "내보내기를 마치지 못했습니다")
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (state) {
                    is ExportState.Done -> {
                        Text(
                            "만든 파일 ${state.created.size} · 건너뛴 파일 ${state.skipped.size}",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (state.created.isEmpty()) "새로 만든 파일이 없습니다(모두 이미 있음)."
                            else "«${MarkdownExport.FOLDER_NAME}» 폴더에 새 파일로만 만들었습니다."
                        )
                        if (state.skipped.isNotEmpty()) {
                            Text("이미 같은 이름이 있어 건너뛴 파일(덮어쓰지 않았습니다):", style = MaterialTheme.typography.labelLarge)
                            state.skipped.forEach { Text("· $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (state.renamed.isNotEmpty()) {
                            Text("저장 위치가 다른 이름으로 만든 파일:", style = MaterialTheme.typography.labelLarge)
                            state.renamed.forEach { (asked, actual) ->
                                Text("· $asked → $actual", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(
                            "옵시디언 등 마크다운 노트 앱이 열 수 있는 위치라면 이 폴더를 그대로 열어 볼 수 있습니다.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    is ExportState.Error -> {
                        Text(
                            state.failedFile?.let { "«$it» 파일을 만들지 못했습니다." }
                                ?: "선택한 폴더에 파일을 만들 수 없습니다."
                        )
                        if (state.created.isNotEmpty()) {
                            Text("그 전에 만든 파일 ${state.created.size}개는 폴더에 남아 있습니다. 다시 내보내면 그 파일들은 건너뜁니다.")
                        }
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인") } }
    )
}

private const val CONNECTIONS_COLLAPSED = 3

/** 책 카드 하나가 한 번에 그리는 기록 수. 한 책에 수백 건이 걸려도 프레임이 무너지지 않게 한다. */
private const val RECORDS_PER_BOOK_COLLAPSED = 3

/** «연결 발견»을 무엇으로 보나. 목록이 기본이고 그림은 보조 뷰다(ADR-003 Q3 2단계 — 대체가 아니다). */
enum class ConnectionView { LIST, GRAPH }

/** ViewModel 없이 그릴 수 있는 본문. 스크린샷 테스트가 고정 데이터로 이 함수를 그린다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeDrawerContent(
    books: List<Book>,
    diaries: List<Diary>,
    sharedWords: List<SharedWord>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 테스트가 검색 상태를 포커스 없이 그리기 위한 초기값. 앱에서는 항상 빈 문자열이다. */
    initialQuery: String = "",
    /** 테스트가 그림 보기를 바로 그리기 위한 초기값. 앱에서는 항상 목록이다. */
    initialConnectionView: ConnectionView = ConnectionView.LIST,
    /**
     * 검색 결과에서 같은 검색어로 «문구 회상»(기간·쪽 필터)으로 간다. null이면 링크를 그리지 않는다 —
     * 스크린샷 테스트는 넘기지 않으므로 기존 기준 이미지가 그대로다.
     */
    onOpenPhraseRecall: ((String) -> Unit)? = null,
    /** 마크다운 내보내기(폴더 고르기 → 새 파일 생성만). null이면 버튼을 그리지 않는다 — 기존 기준 이미지 불변. */
    onExportMarkdown: (() -> Unit)? = null,
    exportState: ExportState = ExportState.Idle
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val titleById = remember(books) { books.associate { it.id to it.title } }
    val dateFormat = remember { SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()) }

    var searchKeyword by rememberSaveable { mutableStateOf(initialQuery) }
    var showAllConnections by rememberSaveable { mutableStateOf(false) }
    var connectionView by rememberSaveable { mutableStateOf(initialConnectionView) }
    /** 그림에서 누른 단어·선. 그 단어의 원문 카드를 그림 아래에 연다. */
    var graphHit by remember { mutableStateOf<GraphHit?>(null) }
    val query = searchKeyword.trim()

    /** 검색 중이면 책별로 묶은 비교 결과(ADR-004). 검색어가 없으면 빈 목록. */
    val bookMatches = remember(query, books, diaries) { BookComparison.compare(query, books, diaries) }
    val isSearching = query.isNotEmpty()
    val matchedRecordCount = remember(bookMatches) { BookComparison.recordCount(bookMatches) }
    val hasResults = if (isSearching) bookMatches.isNotEmpty() else diaries.isNotEmpty()
    val visibleConnections = if (showAllConnections) sharedWords else sharedWords.take(CONNECTIONS_COLLAPSED)
    val booksWithRecords = remember(diaries) { diaries.map { it.bookId }.toSet().size }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("기억 서랍", fontWeight = FontWeight.Bold)
                        Text(
                            "책 사이의 연결",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("knowledgedrawer_back_button")
                    ) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "뒤로 가기")
                    }
                },
                actions = {
                    if (onExportMarkdown != null) {
                        val running = exportState == ExportState.Running
                        IconButton(
                            onClick = {
                                if (books.isEmpty()) {
                                    Toast.makeText(context, "내보낼 책이 없습니다.", Toast.LENGTH_SHORT).show()
                                    return@IconButton
                                }
                                onExportMarkdown()
                            },
                            enabled = !running,
                            modifier = Modifier.testTag("knowledgedrawer_export_markdown")
                        ) {
                            if (running) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(imageVector = Icons.Default.SaveAlt, contentDescription = "마크다운 파일로 내보내기", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            if (diaries.isEmpty()) {
                                Toast.makeText(context, "내보낼 기록이 없습니다.", Toast.LENGTH_SHORT).show()
                                return@IconButton
                            }
                            clipboardManager.setText(AnnotatedString(buildMarkdown(books, diaries)))
                            Toast.makeText(context, "기록을 마크다운으로 복사했습니다. 메모 앱에 붙여넣으세요.", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier.testTag("knowledgedrawer_copy_markdown")
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "마크다운으로 복사", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 가치 제안 배너(ADR-003 Q9)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoStories,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "읽은 책의 밑줄이 서로 이어질 때, 새로운 생각이 태어납니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        lineHeight = 15.sp
                    )
                }
            }

            // 내 기록 검색 + 함께 나온 단어 칩(누르면 검색어로)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "내 기록 검색",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = searchKeyword,
                    onValueChange = { searchKeyword = it },
                    placeholder = { Text("구절, 메모, 책 제목으로 찾기") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchKeyword.isNotEmpty()) {
                            IconButton(onClick = { searchKeyword = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "지우기")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("knowledgedrawer_search_field"),
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true
                )
                if (sharedWords.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("knowledgedrawer_word_chips"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sharedWords, key = { it.word }) { sw ->
                            val chipIcon: (@Composable () -> Unit)? = if (sw.userTagged) {
                                { Icon(Icons.Default.Tag, contentDescription = "내 태그", modifier = Modifier.size(14.dp)) }
                            } else null
                            SuggestionChip(
                                onClick = { searchKeyword = sw.word },
                                label = { Text("#${sw.word}") },
                                icon = chipIcon
                            )
                        }
                    }
                }
            }

            if (!hasResults) {
                Text(
                    text = if (query.isEmpty()) "기록 0개" else "일치하는 기록 0개",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (diaries.isEmpty()) "아직 기록이 없습니다. 책 페이지를 찍어 밑줄 구절을 남겨 보세요."
                            else "일치하는 기록이 없습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("knowledgedrawer_results_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 연결 발견: 검색 중이 아닐 때만. 서로 다른 책에 함께 나온 단어(ADR-003 Q1·Q3 1단계)
                    if (query.isEmpty()) {
                        item(key = "connections_header") {
                            if (sharedWords.isEmpty()) {
                                SectionHeader(title = "연결 발견", subtitle = "서로 다른 책의 기록에 함께 나온 단어")
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        SectionHeader(
                                            title = "연결 발견 ${sharedWords.size}개",
                                            subtitle = "서로 다른 책의 기록에 함께 나온 단어"
                                        )
                                    }
                                    ConnectionViewToggle(
                                        view = connectionView,
                                        onToggle = {
                                            connectionView = if (connectionView == ConnectionView.LIST) ConnectionView.GRAPH else ConnectionView.LIST
                                        }
                                    )
                                }
                            }
                        }
                        if (sharedWords.isEmpty()) {
                            item(key = "connections_empty") {
                                Text(
                                    text = if (booksWithRecords < 2) "다른 책에서 구절을 한 개 더 모으면 연결이 나타납니다."
                                    else "아직 두 책에 함께 나온 단어가 없습니다. 메모에 #태그를 붙이면 바로 연결됩니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    modifier = Modifier.testTag("knowledgedrawer_connections_empty")
                                )
                            }
                        } else if (connectionView == ConnectionView.GRAPH) {
                            item(key = "connections_graph") {
                                ConnectionGraphSection(
                                    sharedWords = sharedWords,
                                    titleById = titleById,
                                    hit = graphHit,
                                    onHit = { graphHit = it }
                                )
                            }
                        } else {
                            items(visibleConnections, key = { "conn_" + it.word }) { sw ->
                                ConnectionCard(sharedWord = sw)
                            }
                            if (sharedWords.size > CONNECTIONS_COLLAPSED) {
                                item(key = "connections_toggle") {
                                    TextButton(
                                        onClick = { showAllConnections = !showAllConnections },
                                        modifier = Modifier.testTag("knowledgedrawer_connections_toggle")
                                    ) {
                                        Text(if (showAllConnections) "접기" else "연결 ${sharedWords.size - CONNECTIONS_COLLAPSED}개 더 보기")
                                    }
                                }
                            }
                        }
                        item(key = "records_header") {
                            SectionHeader(title = "기록 ${diaries.size}개", subtitle = null)
                        }
                        items(diaries, key = { "diary_" + it.id }) { diary ->
                            DiaryResultCard(diary = diary, bookTitle = titleById[diary.bookId], dateFormat = dateFormat)
                        }
                    } else {
                        // 검색 중: 책별 비교(ADR-004). "여러 책에서 나왔다"는 사실 자체를 먼저 보여준다.
                        item(key = "compare_header") {
                            CompareHeader(query = query, bookCount = bookMatches.size, recordCount = matchedRecordCount)
                        }
                        if (onOpenPhraseRecall != null) {
                            item(key = "phrase_recall_link") {
                                TextButton(
                                    onClick = { onOpenPhraseRecall(query) },
                                    modifier = Modifier.testTag("knowledgedrawer_phrase_recall_link")
                                ) {
                                    Icon(Icons.Default.FormatQuote, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("문구 회상에서 기간·쪽으로 좁혀 보기")
                                }
                            }
                        }
                        items(bookMatches, key = { "book_" + it.bookId }) { match ->
                            BookMatchCard(match = match, dateFormat = dateFormat)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 검색 결과 머리말. 두 권 이상에서 나왔을 때가 이 화면의 주인공이다 —
 * "A 책을 떠올리며 검색했는데 B 책에서도 그때 쓴 내 메모가 나온다"는 경험(ADR-004).
 */
@Composable
private fun CompareHeader(query: String, bookCount: Int, recordCount: Int) {
    if (bookCount >= 2) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("knowledgedrawer_compare_header"),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "'$query'는 ${bookCount}권의 책에 있습니다",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "기록 ${recordCount}개. 각 책에서 그때 내가 무엇을 썼는지 나란히 보세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    } else {
        SectionHeader(title = "일치하는 기록 ${recordCount}개", subtitle = null)
    }
}

/** 책 한 권의 비교 열. 내가 쓴 메모를 발췌보다 앞에 둔다 — 비교의 대상은 문장이 아니라 그때의 생각이다. */
@Composable
private fun BookMatchCard(match: BookMatch, dateFormat: SimpleDateFormat) {
    var expanded by rememberSaveable(match.bookId) { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("knowledgedrawer_book_" + match.bookId),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = match.bookTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (match.author.isNotBlank()) {
                        Text(
                            text = match.author,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
                Text(
                    text = "기록 ${match.records.size}개",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            val visible = if (expanded) match.records else match.records.take(RECORDS_PER_BOOK_COLLAPSED)
            visible.forEach { record ->
                MatchedRecordRow(record = record, dateFormat = dateFormat)
            }
            if (match.records.size > RECORDS_PER_BOOK_COLLAPSED) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("knowledgedrawer_book_toggle_" + match.bookId)
                ) {
                    Text(
                        text = if (expanded) "접기" else "기록 ${match.records.size - RECORDS_PER_BOOK_COLLAPSED}개 더 보기",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchedRecordRow(record: MatchedRecord, dateFormat: SimpleDateFormat) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // 내 메모가 먼저. 검색어가 메모에서 나왔다면 그것이 이 기록의 핵심이다.
        if (record.note.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (record.matchedInNote) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "그때 내 생각",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                    )
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.bodySmall.inHandwriting(noteFont()),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Default.FormatQuote,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = record.excerpt,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic).inHandwriting(quoteFont()),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = record.matchKind.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = "p.${record.page} • " + dateFormat.format(Date(record.createdAt)),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String?) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            )
        }
    }
}

/** «목록 ｜ 그림» 전환. 지금 보이는 쪽을 굵게 표시한다. */
@Composable
private fun ConnectionViewToggle(view: ConnectionView, onToggle: () -> Unit) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    TextButton(
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier
            .semantics {
                // 굵기·색만으로 알리지 않는다: 스크린리더가 지금 상태를 읽게 한다.
                stateDescription = if (view == ConnectionView.LIST) "목록 보기 중" else "그림 보기 중"
            }
            .testTag("knowledgedrawer_view_toggle")
    ) {
        Text(
            text = "목록",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (view == ConnectionView.LIST) FontWeight.Bold else FontWeight.Normal,
            color = if (view == ConnectionView.LIST) active else inactive
        )
        Text(text = " ｜ ", style = MaterialTheme.typography.labelMedium, color = inactive)
        Text(
            text = "그림",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (view == ConnectionView.GRAPH) FontWeight.Bold else FontWeight.Normal,
            color = if (view == ConnectionView.GRAPH) active else inactive
        )
    }
}

/**
 * 그림 보기: 책 ｜ 단어 이분 그래프 + 상한에 걸렸다는 고지 + 누른 단어의 원문 카드.
 * 그래프는 크기를 안 뒤 `remember(sharedWords, size)`로 계산한다(ViewModel 변경 없음 — 순수·저비용).
 */
@Composable
private fun ConnectionGraphSection(
    sharedWords: List<SharedWord>,
    titleById: Map<Int, String>,
    hit: GraphHit?,
    onHit: (GraphHit) -> Unit
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { GraphHeight.toPx() }
        val graph = remember(sharedWords, titleById, widthPx, heightPx, density) {
            knowledgeGraphFor(sharedWords, titleById, widthPx, heightPx, density)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KnowledgeGraphCanvas(
                graph = graph,
                onHit = onHit,
                selected = hit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(GraphHeight)
            )
            if (graph.truncated) {
                // 숨김을 숨기지 않는다: 상한 때문에 덜 그렸다는 사실을 그림 바로 아래 한 줄로.
                Text(
                    text = "일부만 표시 — 단어 ${BipartiteLayout.MAX_WORDS}개·책 ${BipartiteLayout.MAX_BOOKS}권·선 ${BipartiteLayout.MAX_EDGES}개까지 그립니다. 전체는 목록에서 보세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.testTag("knowledgedrawer_graph_truncated")
                )
            }
            ConnectionGraphSelection(sharedWords = sharedWords, hit = hit)
        }
    }
}

/** 그림에서 누른 단어의 원문 카드. 아무것도 누르지 않았으면 안내 한 줄. */
@Composable
private fun ConnectionGraphSelection(sharedWords: List<SharedWord>, hit: GraphHit?) {
    val selectedWord = when (hit) {
        is GraphHit.Word -> hit.word
        is GraphHit.Edge -> hit.word
        null -> null
    }
    val selected = sharedWords.firstOrNull { it.word == selectedWord }
    if (selected == null) {
        Text(
            text = "단어나 선을 누르면 두 책의 원문이 열립니다.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
    } else {
        ConnectionCard(sharedWord = selected, highlightBookId = (hit as? GraphHit.Edge)?.bookId)
    }
}

/**
 * 연결 카드: 단어 하나와 그 단어가 나온 서로 다른 책의 구절들.
 * 접힌 상태에서는 책마다 첫 구절만, 펼치면 전부. 원문이 항상 보이므로 휴리스틱 오탐은 사용자 눈에 곧 걸러진다(ADR-003 Q2).
 */
@Composable
private fun ConnectionCard(sharedWord: SharedWord, highlightBookId: Int? = null) {
    var expanded by rememberSaveable(sharedWord.word) { mutableStateOf(false) }
    val quotes = remember(sharedWord, expanded) {
        if (expanded) sharedWord.quotes else sharedWord.quotes.distinctBy { it.bookId }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (expanded) "구절 접기" else "구절 모두 보기") { expanded = !expanded }
            .testTag("knowledgedrawer_connection_${sharedWord.word}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "#${sharedWord.word}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (sharedWord.userTagged) {
                    Text(
                        text = "내 태그",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "책 ${sharedWord.bookCount}권 · 구절 ${sharedWord.quotes.size}개",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
            quotes.forEach { q ->
                // 그림에서 선(책↔단어)을 눌러 열었으면 그 책의 구절을 강조한다.
                val rowModifier = if (q.bookId == highlightBookId) {
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                        .padding(4.dp)
                        .testTag("knowledgedrawer_connection_highlight_${q.bookId}")
                } else Modifier
                Row(modifier = rowModifier, verticalAlignment = Alignment.Top) {
                    Text(
                        text = "${q.bookTitle} p.${q.page}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        modifier = Modifier.width(96.dp)
                    )
                    // 단어가 실제로 들어 있는 원문. 메모·태그에서 나온 단어는 메모를 보여 근거가 비지 않게 한다(ADR-003 Q2).
                    Text(
                        text = if (q.source == QuoteSource.TEXT) q.text else "메모 · ${q.text}",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = if (q.source == QuoteSource.TEXT) FontStyle.Italic else FontStyle.Normal)
                            .inHandwriting(if (q.source == QuoteSource.TEXT) quoteFont() else noteFont()),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (!expanded && sharedWord.quotes.size > quotes.size) {
                Text(
                    text = "구절 ${sharedWord.quotes.size - quotes.size}개 더 보기",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DiaryResultCard(diary: Diary, bookTitle: String?, dateFormat: SimpleDateFormat) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bookTitle ?: "책 정보 없음",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(8.dp)) {
                    Icon(
                        imageVector = Icons.Default.FormatQuote,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = diary.selectedText,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic).inHandwriting(quoteFont()),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (diary.notes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "나의 생각: ${diary.notes}",
                    style = MaterialTheme.typography.bodySmall.inHandwriting(noteFont()),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "p.${diary.page} • " + dateFormat.format(Date(diary.createdAt)),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End
            )
        }
    }
}

/** 기록 전체를 마크다운으로. `[[책 제목]]`은 범용 위키링크 문법이다(ADR-003 Q6). */
internal fun buildMarkdown(books: List<Book>, diaries: List<Diary>): String {
    val sb = StringBuilder()
    sb.append("# 나만의 기억 서랍\n\n")
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    diaries.forEach { d ->
        val b = books.find { it.id == d.bookId }
        sb.append("## [[${b?.title ?: "독서기록"}]] - p.${d.page}\n")
        sb.append("- 저자: ${b?.author ?: "미상"}\n")
        sb.append("- 발췌:\n  > ${d.selectedText}\n")
        if (d.notes.isNotEmpty()) sb.append("- 나의 생각:\n  ${d.notes}\n")
        sb.append("- 기록 시각: ${fmt.format(Date(d.createdAt))}\n\n")
    }
    return sb.toString()
}
