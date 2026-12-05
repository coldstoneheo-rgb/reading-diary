package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.ocr.OcrOutcome
import com.example.data.ocr.PrecisePendingStore
import com.example.data.ocr.PrecisePendingStore.Owner
import com.example.data.ocr.TextExtractor
import com.example.ui.viewmodel.OcrState
import com.example.ui.viewmodel.ReadingViewModel
import com.example.data.photo.InternalDiaryPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 정밀 분석 결과 보존(설계 docs/design/PRECISE-RESULT-KEEP-2026-11.md §5):
 * 결과는 파일에 먼저 남고, 새 ViewModel(= 프로세스 죽음 뒤)이 같은 소유자로 열면 되살아난다.
 * 오류는 앞 결과를 덮지 않고, 지우기 · 저장 뒤 늦은 편집 저장이 파일을 되살리지 않는다.
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReadingViewModelPrecisePendingTest {
  @get:Rule(order = ViewModelCleanupRule.ORDER) val viewModels = ViewModelCleanupRule()
  @get:Rule val tmp = TemporaryFolder()

  private val dispatcher = StandardTestDispatcher()
  private val app get() = ApplicationProvider.getApplicationContext<Application>()
  private lateinit var store: PrecisePendingStore

  @Before fun setUp() {
    Dispatchers.setMain(dispatcher)
    store = PrecisePendingStore(tmp.newFolder("precise_pending"))
  }
  @After fun tearDown() { Dispatchers.resetMain() }

  private class FakeExtractor(var outcome: OcrOutcome) : TextExtractor {
    override suspend fun extract(bitmap: Bitmap): OcrOutcome = outcome
  }

  /** 결과를 [gate]가 열릴 때까지 붙잡는 추출기(분석이 도는 동안 화면 이탈 · 삭제를 재현). */
  private class GatedExtractor : TextExtractor {
    val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
    override suspend fun extract(bitmap: Bitmap): OcrOutcome { gate.await(); return OcrOutcome.Text("late paid result") }
  }

  private fun viewModel(
    precise: TextExtractor = FakeExtractor(OcrOutcome.Text("paid result")),
    pendingStore: PrecisePendingStore = store
  ): ReadingViewModel =
    viewModels.keep(ReadingViewModel(app, FakeExtractor(OcrOutcome.NoText), precise, InternalDiaryPhotoStore(app), pendingStore) { true })
      .also { settle() } // 프로세스당 1회 시작 정리가 시험이 미리 써 둔 파일보다 먼저 끝나게(실행 순서 무관)

  private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition() && System.currentTimeMillis() < deadline) {
      dispatcher.scheduler.advanceUntilIdle()
      Thread.sleep(20)
    }
  }

  /** IO에서 끝나는 파일 작업이 모두 빠져나가게 몇 번 돌린다. */
  private fun settle() = repeat(5) { dispatcher.scheduler.advanceUntilIdle(); Thread.sleep(30) }

  private fun photo(): android.net.Uri {
    val file = java.io.File(app.cacheDir, "precise-pending.png")
    file.outputStream().use { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
    return android.net.Uri.fromFile(file)
  }

  private fun ReadingViewModel.analyze() {
    awaitUntil { geminiKeyRegistered.value }
    setGeminiPhotoConsent(true)
    awaitUntil { preciseAnalysisAvailable.value }
    processPreciseAnalysis(photo(), 0f, false, 0f, 0f, 1f, 1f)
  }

  @Test
  fun success_isWrittenToFile_andSurvivesANewViewModel() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    assertEquals("paid result", vm.precisePending.value?.text)
    assertEquals("paid result", store.read(Owner(7, null))?.text)

    // 프로세스 죽음 = 메모리 상태 전부 사라짐. 새 ViewModel이 같은 소유자로 열면 파일에서 되살아난다.
    val reborn = viewModel()
    reborn.enterPreciseScope(7, null)
    awaitUntil { reborn.precisePending.value != null }
    assertEquals("paid result", reborn.precisePending.value?.text)
  }

  @Test
  fun dismissingTheSuccessState_doesNotLoseTheResult() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    vm.resetPreciseOcrState() // 예전 «버리기» · 창 밖 누르기가 부르던 것
    settle()

    assertEquals("paid result", vm.precisePending.value?.text)
    assertEquals("paid result", store.read(Owner(7, null))?.text)
  }

  @Test
  fun failedReanalysis_keepsThePreviousResult() = runTest(dispatcher) {
    val precise = FakeExtractor(OcrOutcome.Text("first"))
    val vm = viewModel(precise)
    vm.enterPreciseScope(7, 3)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    precise.outcome = OcrOutcome.Failed("network")
    vm.resetPreciseOcrState()
    vm.processPreciseAnalysis(photo(), 0f, false, 0f, 0f, 1f, 1f)
    awaitUntil { vm.preciseOcrState.value is OcrState.Error }
    settle()

    assertEquals("first", vm.precisePending.value?.text)
    assertEquals("first", store.read(Owner(7, 3))?.text)
  }

  @Test
  fun editKeepsReceivedTime_andDeleteThenUndoRestores() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }
    val receivedAt = vm.precisePending.value!!.receivedAt

    vm.editPrecisePending("edited")
    awaitUntil { store.read(Owner(7, null))?.text == "edited" }
    assertEquals(receivedAt, store.read(Owner(7, null))?.receivedAt)

    val deleted = vm.deletePrecisePending()!!
    settle()
    assertNull(vm.precisePending.value)
    assertNull(store.read(Owner(7, null))) // 스낵바가 떠 있는 동안에도 이미 지워져 있다(화면 이탈 안전)

    vm.restorePrecisePending(deleted)
    awaitUntil { store.read(Owner(7, null)) != null }
    assertEquals("edited", store.read(Owner(7, null))?.text)
    assertEquals(receivedAt, store.read(Owner(7, null))?.receivedAt)
  }

  @Test
  fun saveRightAfterEdit_doesNotResurrectTheFile() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    val received = vm.precisePending.value!!.receivedAt
    vm.editPrecisePending("typed just before save") // 500ms 대기 저장이 걸린 채로
    vm.clearPrecisePendingAfterSave(7, null, setOf(received)) // 저장 성공 콜백
    settle()
    dispatcher.scheduler.advanceTimeBy(ReadingViewModel.PENDING_EDIT_DEBOUNCE_MS * 4)
    settle()

    assertNull(vm.precisePending.value)
    assertNull(store.read(Owner(7, null)))
  }

  @Test
  fun clearAfterSave_leavesOtherOwners() = runTest(dispatcher) {
    store.write(Owner(7, 5), PrecisePendingStore.Pending(1L, "other diary"))
    store.write(Owner(8, null), PrecisePendingStore.Pending(1L, "other book"))
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    vm.clearPrecisePendingAfterSave(7, null, setOf(vm.precisePending.value!!.receivedAt))
    settle()

    assertNull(store.read(Owner(7, null)))
    assertEquals("other diary", store.read(Owner(7, 5))?.text)
    assertEquals("other book", store.read(Owner(8, null))?.text)
  }

  @Test
  fun resultAfterOwnerChange_isKeptForTheRequestingOwner_notShownOnTheNewOne() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    vm.analyze()
    vm.enterPreciseScope(9, null) // 결과가 오기 전에 다른 책으로 — 요청은 끊지 않는다(LC 게이트 2)
    awaitUntil { store.read(Owner(7, null)) != null }
    settle()

    assertEquals("paid result", store.read(Owner(7, null))?.text) // 요청한 소유자의 파일
    assertNull(store.read(Owner(9, null)))
    assertNull(vm.precisePending.value)
    assertEquals(OcrState.Idle, vm.preciseOcrState.value) // 새 화면에 «남겼어요»가 뜨지 않는다

    vm.enterPreciseScope(7, null)
    awaitUntil { vm.precisePending.value != null }
    assertEquals("paid result", vm.precisePending.value?.text)
  }

  @Test
  fun save_doesNotDeleteAResultThisScreenNeverHandled() = runTest(dispatcher) {
    // 같은 책의 다른 새 기록에서 받아 두고 손대지 않은 결과
    store.write(Owner(7, null), PrecisePendingStore.Pending(111L, "from another new record"))
    val vm = viewModel()
    vm.enterPreciseScope(7, null)
    awaitUntil { vm.precisePending.value != null }

    vm.clearPrecisePendingAfterSave(7, null, handledReceivedAt = emptySet())
    settle()

    assertEquals("from another new record", store.read(Owner(7, null))?.text)
    assertEquals("from another new record", vm.precisePending.value?.text)
  }

  @Test
  fun writeFailure_doesNotCrash_andKeepsTheResultOnScreen() = runTest(dispatcher) {
    val blocked = PrecisePendingStore(tmp.newFile("not-a-folder")) // 루트가 파일이라 쓰기가 실패한다
    val vm = viewModel(pendingStore = blocked)
    vm.enterPreciseScope(7, null)
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    assertEquals("paid result", vm.precisePending.value?.text)
    assertEquals(false, vm.preciseLastPersisted.value)
    assertEquals(OcrState.Success("paid result"), vm.preciseOcrState.value)
  }

  @Test
  fun leavingTheForm_beforeTheResult_keepsItInTheFile_notMarkedForTheNextForm() = runTest(dispatcher) {
    val gated = GatedExtractor()
    val vm = viewModel(gated)
    vm.enterPreciseScope(7, null)
    vm.analyze()
    settle()
    vm.leavePreciseScope() // 저장하지 않고 나감(재생성 아님)
    gated.gate.complete(Unit)
    awaitUntil { store.read(Owner(7, null)) != null }
    settle()

    assertEquals("late paid result", store.read(Owner(7, null))?.text)
    assertNull(vm.precisePending.value)
    assertEquals(OcrState.Idle, vm.preciseOcrState.value) // 다음 폼에 «남겼어요» · «이 화면에서 받음»이 넘어가지 않는다

    vm.enterPreciseScope(7, null) // 같은 책의 다음 새 기록
    awaitUntil { vm.precisePending.value != null }
    assertEquals("late paid result", vm.precisePending.value?.text)
  }

  @Test
  fun deletingTheBookWhileAnalysing_leavesNoFile() = runTest(dispatcher) {
    val gated = GatedExtractor()
    val vm = viewModel(gated)
    vm.enterPreciseScope(7, null)
    vm.analyze()
    settle()
    vm.deleteBook(7) {}
    settle()
    gated.gate.complete(Unit)
    settle()

    assertNull(store.read(Owner(7, null)))
    assertEquals(false, store.fileFor(Owner(7, null)).parentFile!!.exists())
  }

  @Test
  fun deleteBookAndDeleteDiary_removeOnlyTheirFiles() = runTest(dispatcher) {
    val vm = viewModel()
    store.write(Owner(7, null), PrecisePendingStore.Pending(1L, "book 7 new"))
    store.write(Owner(8, 5), PrecisePendingStore.Pending(1L, "diary 5"))
    store.write(Owner(8, 6), PrecisePendingStore.Pending(1L, "diary 6"))

    vm.deleteBook(7) {}
    vm.deleteDiary(5)
    settle()

    assertNull(store.read(Owner(7, null)))
    assertNull(store.read(Owner(8, 5)))
    assertEquals("diary 6", store.read(Owner(8, 6))?.text)
  }

  @Test
  fun startupSweep_deletesNothingWhenTheDbQueryFails() = runTest(dispatcher) {
    val vm = viewModel()
    store.write(Owner(99, null), PrecisePendingStore.Pending(1L, "unknown book"))

    var removed = -1
    val job = kotlinx.coroutines.GlobalScope.launch { removed = vm.sweepOrphanPrecisePending { error("db down") } }
    awaitUntil { job.isCompleted }

    assertEquals(0, removed)
    assertEquals("unknown book", store.read(Owner(99, null))?.text)
  }

  @Test
  fun lateLeaveOfTheOldForm_doesNotClearTheNewFormsScope() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, null, "form-A")
    vm.enterPreciseScope(7, null, "form-B") // 전환 애니메이션 중 새 폼이 먼저 들어옴
    vm.leavePreciseScope("form-A")           // 옛 폼의 onDispose가 뒤늦게 돈다
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    assertEquals("paid result", vm.precisePending.value?.text)
    assertEquals("paid result", store.read(Owner(7, null))?.text)
  }

  @Test
  fun explicitOwnerFromTheScreen_isUsedEvenIfTheScopeWasCleared() = runTest(dispatcher) {
    val vm = viewModel()
    vm.enterPreciseScope(7, 3, "form-A")
    vm.leavePreciseScope("form-A")
    awaitUntil { vm.geminiKeyRegistered.value }
    vm.setGeminiPhotoConsent(true)
    awaitUntil { vm.preciseAnalysisAvailable.value }
    vm.processPreciseAnalysis(photo(), 0f, false, 0f, 0f, 1f, 1f, bookId = 7, diaryId = 3)
    awaitUntil { store.read(Owner(7, 3)) != null }

    assertEquals("paid result", store.read(Owner(7, 3))?.text) // 유료 결과가 어디에도 안 남는 길 0
  }

  @Test
  fun resultArrivingAfterAnotherNewRecordOpened_isShownAsNotFromThatForm_andSurvivesItsSave() = runTest(dispatcher) {
    // LC 재게이트 차단 1: A에서 보내고 나감 → 결과 전에 같은 책의 새 기록 B를 엶 → 결과 도착
    val gated = GatedExtractor()
    val vm = viewModel(gated)
    vm.enterPreciseScope(7, null, "form-A")
    vm.analyze()
    settle()
    vm.leavePreciseScope("form-A")
    vm.enterPreciseScope(7, null, "form-B")
    settle()
    gated.gate.complete(Unit)
    awaitUntil { vm.precisePending.value != null }
    settle()

    assertEquals("late paid result", vm.precisePending.value?.text) // B에도 칸으로 보인다
    // Success를 내보내지 않으므로 B 화면은 이 결과를 «이 화면에서 받음» 목록에 넣지 않는다 → 제목 = «다른 새 기록에서 받은 결과»
    assertEquals(OcrState.Idle, vm.preciseOcrState.value)

    // B를 결과를 쓰지 않고 저장 → B가 다룬 받은 시각은 없다 → 파일이 남는다(A 나가기 창의 약속)
    vm.clearPrecisePendingAfterSave(7, null, handledReceivedAt = emptySet())
    settle()
    assertEquals("late paid result", store.read(Owner(7, null))?.text)
  }

  @Test
  fun changingThePhoto_leavesTheCardAlone() = runTest(dispatcher) {
    // LC 재게이트 차단 2: 화면의 clearShownPhoto는 VM에서 resetOcrState만 부른다(아래 소스 고정 · 앞 두 줄은 예전 경로) — 어느 쪽도 칸을 건드리지 않는다
    val vm = viewModel()
    vm.enterPreciseScope(7, null, "form-A")
    vm.analyze()
    awaitUntil { vm.precisePending.value != null }

    vm.clearUnderlinePreselect()
    vm.clearOcrError()
    vm.resetOcrState()
    settle()

    assertEquals("paid result", vm.precisePending.value?.text)
    assertEquals("paid result", store.read(Owner(7, null))?.text)

    val screen = java.io.File("src/main/java/com/example/ui/screens/OcrDiaryScreen.kt").readText()
    val clearShownPhoto = screen.substringAfter("fun clearShownPhoto() {").substringBefore("fun showNewPhoto(")
    org.junit.Assert.assertFalse("사진 바꾸기가 정밀 분석 칸을 건드린다", clearShownPhoto.contains("precise", ignoreCase = true))
  }
}
