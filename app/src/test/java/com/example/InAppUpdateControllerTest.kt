package com.example

import android.app.Activity
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.update.InAppUpdateController
import com.example.data.update.UpdateBandState
import com.example.data.update.UpdatePromptMemory
import com.example.ui.viewmodel.AppUpdateViewModel
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.model.AppUpdateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/**
 * 앱 안 «새 버전» 띠(Play 인앱 업데이트 · 유연한 흐름)의 네 길 + LC 게이트 보정(나중에 유지 · 관리자 생성 실패).
 * 컨트롤러마다 새 [UpdatePromptMemory]를 주어 «프로세스»를 흉내 낸다(시험끼리 섞이지 않게).
 * Play의 가짜 관리자(FakeAppUpdateManager)로 돈다 — 네트워크 · Play 스토어 0.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InAppUpdateControllerTest {
  private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

  private fun idle() = shadowOf(Looper.getMainLooper()).idle()

  /** 가짜 관리자는 런처를 쓰지 않는다 — 실행하지 않는 런처. */
  private val launcher = object : ActivityResultLauncher<IntentSenderRequest>() {
    override fun launch(input: IntentSenderRequest, options: ActivityOptionsCompat?) {}
    override fun unregister() {}
    override val contract: ActivityResultContract<IntentSenderRequest, *> = ActivityResultContracts.StartIntentSenderForResult()
  }

  private fun fakeWithUpdate() = FakeAppUpdateManager(context).apply { setUpdateAvailable(99, AppUpdateType.FLEXIBLE) }

  @Test fun available_download_progress_downloaded_restart() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    assertEquals(UpdateBandState.Available, c.state.value)

    c.startDownload(launcher); idle()
    assertTrue("Play 동의 창이 떠야 한다", fake.isConfirmationDialogVisible)
    c.onFlowResult(Activity.RESULT_OK)
    fake.userAcceptsUpdate()
    fake.downloadStarts()
    fake.setTotalBytesToDownload(200)
    fake.setBytesDownloaded(84); idle()
    assertEquals(UpdateBandState.Downloading(42), c.state.value)

    fake.downloadCompletes(); idle()
    assertEquals(UpdateBandState.Downloaded, c.state.value)

    c.restart(); idle()
    assertTrue("다시 시작은 Play 설치 화면을 연다", fake.isInstallSplashScreenVisible)
    fake.installCompletes(); idle()
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun later_isNotAskedAgainWhileProcessLives_evenAcrossActivityRecreation() {
    val fake = fakeWithUpdate()
    val process = UpdatePromptMemory()
    val vm = AppUpdateViewModel(InAppUpdateController({ fake }, process))
    vm.controller.check(); idle()
    assertEquals(UpdateBandState.Available, vm.controller.state.value)
    vm.controller.later()
    assertEquals(UpdateBandState.Hidden, vm.controller.state.value)
    // 회전 · 다크 모드 전환: ViewModel은 남고 onResume에서 다시 확인한다.
    vm.controller.check(); idle()
    assertEquals(UpdateBandState.Hidden, vm.controller.state.value)
    // API 30 이하 뒤로로 Activity가 끝나 ViewModel이 정리된 뒤 다시 열기: 새 컨트롤러여도 같은 프로세스면 묻지 않는다.
    vm.controller.dispose()
    val reopened = InAppUpdateController({ fake }, process)
    reopened.check(); idle()
    assertEquals(UpdateBandState.Hidden, reopened.state.value)
    assertFalse(fake.isConfirmationDialogVisible)
    // 다음 실행(새 프로세스)에서는 다시 묻는다.
    val nextProcess = InAppUpdateController({ fake }, UpdatePromptMemory())
    nextProcess.check(); idle()
    assertEquals(UpdateBandState.Available, nextProcess.state.value)
  }

  @Test fun playConsentRejected_isNotAskedAgainInThisRun() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    c.startDownload(launcher); idle()
    fake.userRejectsUpdate()
    c.onFlowResult(Activity.RESULT_CANCELED)
    c.check(); idle()
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun noUpdate_staysHidden() {
    val fake = FakeAppUpdateManager(context).apply { setUpdateNotAvailable() }
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun checkFailure_isQuiet() {
    val failing = failingManager()
    val c = InAppUpdateController({ failing }, UpdatePromptMemory())
    c.check(); idle()
    c.later(); c.startDownload(launcher); c.restart(); c.dispose(); idle()
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun managerCreationFailure_noPlay_isQuiet() {
    val c = InAppUpdateController({ throw IllegalStateException("Play 없음") }, UpdatePromptMemory())
    c.check(); c.later(); c.startDownload(launcher); c.onFlowResult(Activity.RESULT_OK); c.restart(); c.dispose(); idle()
    // RESULT_OK가 와도 관리자가 없으면 리스너가 없다 — «받는 중(크기 모름)»으로 멈춰 남지 않는다.
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun downloadFailure_hidesQuietly() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    c.startDownload(launcher); idle()
    fake.userAcceptsUpdate(); fake.downloadStarts(); idle()
    assertTrue(c.state.value is UpdateBandState.Downloading)
    fake.downloadFails(); idle()
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun alreadyDownloaded_onResume_showsRestart() {
    val fake = fakeWithUpdate()
    InAppUpdateController({ fake }, UpdatePromptMemory()).also { it.check(); idle(); it.startDownload(launcher) }
    fake.userAcceptsUpdate(); fake.downloadStarts(); fake.downloadCompletes(); idle()
    val reopened = InAppUpdateController({ fake }, UpdatePromptMemory())
    reopened.check(); idle()
    assertEquals(UpdateBandState.Downloaded, reopened.state.value)
  }

  @Test fun accepted_progressBandStaysThroughFirstResume_thenClearsIfPlayNeverReports() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    c.startDownload(launcher); idle()
    c.onFlowResult(Activity.RESULT_OK)
    assertEquals(UpdateBandState.Downloading(null), c.state.value)
    // 동의 창이 닫히며 바로 오는 onResume: Play가 아직 PENDING을 보내기 전이어도 진행 띠는 남는다.
    c.check(); idle()
    assertEquals(UpdateBandState.Downloading(null), c.state.value)
    // Play 소식이 끝내 없으면 유예 뒤(앱을 떠나지 않아도) 띠를 내린다.
    shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(InAppUpdateController.ACCEPT_GRACE_MS + 500))
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun acceptedAfterProcessRestart_playSilent_doesNotAskAgainAfterGrace() {
    // 동의 창이 떠 있는 동안 프로세스가 새로 떴다 — 새 기억 · 새 컨트롤러가 RESULT_OK만 받는다.
    val fake = fakeWithUpdate()
    val memory = UpdatePromptMemory()
    val c = InAppUpdateController({ fake }, memory)
    c.onFlowResult(Activity.RESULT_OK)
    assertTrue(memory.done)
    shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(InAppUpdateController.ACCEPT_GRACE_MS + 500))
    assertEquals(UpdateBandState.Hidden, c.state.value)
    c.check(); idle() // 다음 onResume — Play는 여전히 «새 판 있음»
    assertEquals(UpdateBandState.Hidden, c.state.value)
  }

  @Test fun disposedWithinGrace_scheduledCheckDoesNothing_andNoListenerReattached() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    c.startDownload(launcher); idle()
    c.onFlowResult(Activity.RESULT_OK)
    c.dispose() // 유예 안에 ViewModel이 지워짐(뒤로 닫기)
    fake.userAcceptsUpdate(); fake.downloadStarts(); fake.setTotalBytesToDownload(100); fake.setBytesDownloaded(50); idle()
    shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(InAppUpdateController.ACCEPT_GRACE_MS + 500))
    // 예약된 확인이 돌지 않았고 리스너도 다시 붙지 않았다 — Play가 진행을 보내도 상태가 그대로다.
    assertEquals(UpdateBandState.Downloading(null), c.state.value)
    c.check(); idle()
    assertEquals(UpdateBandState.Downloading(null), c.state.value)
  }

  @Test fun accepted_thenPlayReports_progressFollowsPlay() {
    val fake = fakeWithUpdate()
    val c = InAppUpdateController({ fake }, UpdatePromptMemory())
    c.check(); idle()
    c.startDownload(launcher); idle()
    c.onFlowResult(Activity.RESULT_OK)
    fake.userAcceptsUpdate(); fake.downloadStarts(); fake.setTotalBytesToDownload(100); fake.setBytesDownloaded(10); idle()
    shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(InAppUpdateController.ACCEPT_GRACE_MS + 500))
    assertEquals(UpdateBandState.Downloading(10), c.state.value)
  }

  @Test fun percentOf_unknownTotal_isNull() {
    assertEquals(null, InAppUpdateController.percentOf(10, 0))
    assertEquals(100, InAppUpdateController.percentOf(300, 200))
    assertEquals(0, InAppUpdateController.percentOf(-5, 200))
  }

  /** 모든 호출이 실패하는 관리자(Play 확인 실패 · 네트워크 없음 흉내). */
  private fun failingManager(): AppUpdateManager =
    Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AppUpdateManager::class.java)) { _, m, _ ->
      when (m.returnType) {
        Task::class.java -> Tasks.forException<Any>(RuntimeException("확인 실패"))
        java.lang.Boolean.TYPE -> throw RuntimeException("시작 실패")
        else -> throw RuntimeException("실패")
      }
    } as AppUpdateManager
}
