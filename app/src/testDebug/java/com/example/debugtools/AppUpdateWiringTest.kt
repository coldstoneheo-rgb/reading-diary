package com.example.debugtools

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.core.app.ApplicationProvider
import com.example.data.update.UpdateBandState
import com.example.data.update.UpdatePromptMemory
import com.example.ui.viewmodel.AppUpdateViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * MainActivity가 쓰는 배선(AppUpdateViewModel.forApp — 기본 인자 UpdatePromptMemory.process)이 실제로 컨트롤러를 만들고 동작하는지.
 * 생성자 인자 순서가 어긋나 뒤따르는 람다가 다른 매개변수로 들어가던 결함(#128 첫 head)을 이 경로가 잡는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateWiringTest {
  private val app get() = ApplicationProvider.getApplicationContext<Application>()

  @Before @After fun resetProcessMemory() { UpdatePromptMemory.process.done = false }

  private fun vmFor(intent: Intent?) =
    AppUpdateViewModel.forApp(app, intent).create(AppUpdateViewModel::class.java, MutableCreationExtras())

  @Test fun activityWiring_fakeManager_showsBand_andLaterIsProcessWide() {
    val vm = vmFor(Intent().putExtra(UpdateManagerSource.EXTRA, "available"))
    vm.controller.check(); shadowOf(Looper.getMainLooper()).idle()
    assertEquals(UpdateBandState.Available, vm.controller.state.value)
    vm.controller.later()
    assertTrue("«나중에»는 프로세스 기억에 남아야 한다", UpdatePromptMemory.process.done)
    // Activity가 다시 만들어져 새 ViewModel이 생겨도 묻지 않는다.
    val again = vmFor(Intent().putExtra(UpdateManagerSource.EXTRA, "available"))
    again.controller.check(); shadowOf(Looper.getMainLooper()).idle()
    assertEquals(UpdateBandState.Hidden, again.controller.state.value)
  }

  @Test fun activityWiring_realManagerWithoutPlay_isQuiet() {
    val vm = vmFor(Intent())
    vm.controller.check(); shadowOf(Looper.getMainLooper()).idle()
    assertEquals(UpdateBandState.Hidden, vm.controller.state.value)
  }
}
