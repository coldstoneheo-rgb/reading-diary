package com.example

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.ui.screens.PrecisePendingSection
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 정밀 분석 결과 칸 기준 이미지(설계 PRECISE-RESULT-KEEP-2026-11 §5-7): 393dp 폭에서 제목 · 아이콘 셋이 잘리지 않는지.
 * 글은 가짜 문장(책 본문 0). 받은 시각은 고정(0 = 1970-01-01)이라 기준 이미지가 시간대와 무관하게 같도록 UTC로 맞춘다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-xxhdpi", sdk = [36])
class PrecisePendingScreenshotTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun capture(name: String, fromThisScreen: Boolean) {
    val tz = java.util.TimeZone.getDefault()
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
    try {
      composeTestRule.setContent {
        MyApplicationTheme {
          Surface(color = MaterialTheme.colorScheme.surface) {
            PrecisePendingSection(
              text = "정밀 분석으로 받은 가짜 문장입니다.\n두 번째 줄도 있습니다 — 길게 이어지는 결과가 칸 안에서 줄을 바꿔 읽히는지 봅니다.",
              receivedAt = 0L,
              fromThisScreen = fromThisScreen,
              newRecord = true,
              expanded = true,
              onToggle = {}, onEdit = {}, onReplace = {}, onAppend = {}, onDelete = {},
              modifier = Modifier.padding(horizontal = 12.dp)
            )
          }
        }
      }
      composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
    } finally {
      java.util.TimeZone.setDefault(tz)
    }
  }

  @Test fun receivedHere_393dp() = capture("precise_pending_here_393dp", fromThisScreen = true)

  @Test fun fromAnotherNewRecord_393dp() = capture("precise_pending_other_393dp", fromThisScreen = false)
}
