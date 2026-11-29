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
@OptIn(ExperimentalCoroutinesApi::class)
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

  private fun viewModel(precise: TextExtractor = FakeExtractor(OcrOutcome.Text("paid result"))): ReadingViewModel =
    viewModels.keep(
      ReadingViewModel(app, FakeExtractor(OcrOutcome.NoText), precise, InternalDiaryPhotoStore(app), store) { true }
    )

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
}
