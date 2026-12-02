package com.example

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.data.update.UpdateBandState
import com.example.ui.components.UpdateBand
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** «새 버전» 띠: 상태별 문구 · 단추 · TalkBack(제목만 알림) · 393dp 기준 이미지(밝은 · 어두운 테마). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-xxhdpi", sdk = [36])
class UpdateBandTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun show(state: UpdateBandState, themeId: Int = 1, onLater: () -> Unit = {}, onDownload: () -> Unit = {}, onRestart: () -> Unit = {}) {
    composeTestRule.setContent {
      MyApplicationTheme(themeId = themeId) { UpdateBand(state, onLater, onDownload, onRestart) }
    }
  }

  @Test fun available_hasLaterAndDownload() {
    var later = 0; var download = 0
    show(UpdateBandState.Available, onLater = { later++ }, onDownload = { download++ })
    composeTestRule.onNodeWithText("새 버전").assertExists()
    composeTestRule.onNodeWithText("앱을 쓰는 동안 새 버전을 받아 둘 수 있습니다.").assertExists()
    composeTestRule.onNodeWithTag("update_later").performClick()
    composeTestRule.onNodeWithTag("update_download").performClick()
    assertEquals(1, later); assertEquals(1, download)
  }

  @Test fun downloading_showsPercent_andOnlyTitleIsLive() {
    show(UpdateBandState.Downloading(42))
    composeTestRule.onNodeWithText("새 버전 받는 중").assertExists()
    composeTestRule.onNodeWithText("42% · 받는 동안에도 앱을 그대로 쓸 수 있습니다.").assertExists()
    composeTestRule.onNodeWithTag("update_progress").assertExists()
    composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertCountEquals(1)
    composeTestRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(androidx.compose.ui.text.AnnotatedString("새 버전 받는 중")))
      .and(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))).assertCountEquals(1)
  }

  @Test fun downloaded_hasRestartOnly() {
    var restart = 0
    show(UpdateBandState.Downloaded, onRestart = { restart++ })
    composeTestRule.onNodeWithText("새 버전 준비 끝").assertExists()
    composeTestRule.onNodeWithText("다시 시작하면 새 버전으로 바뀌며 기록은 그대로 남습니다.").assertExists()
    composeTestRule.onNodeWithTag("update_later").assertDoesNotExist()
    composeTestRule.onNodeWithTag("update_restart").performClick()
    assertEquals(1, restart)
  }

  @Test fun hidden_drawsNothing() {
    show(UpdateBandState.Hidden)
    composeTestRule.onNodeWithTag("update_band").assertDoesNotExist()
  }

  private fun capture(name: String, state: UpdateBandState, themeId: Int) {
    show(state, themeId)
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
  }

  @Test fun shot_available_light() = capture("update_band_available_light", UpdateBandState.Available, 1)
  @Test fun shot_downloading_light() = capture("update_band_downloading_light", UpdateBandState.Downloading(42), 1)
  @Test fun shot_downloaded_light() = capture("update_band_downloaded_light", UpdateBandState.Downloaded, 1)
  @Test fun shot_available_dark() = capture("update_band_available_dark", UpdateBandState.Available, 9)
  @Test fun shot_downloading_dark() = capture("update_band_downloading_dark", UpdateBandState.Downloading(42), 9)
  @Test fun shot_downloaded_dark() = capture("update_band_downloaded_dark", UpdateBandState.Downloaded, 9)
}
