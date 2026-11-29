package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.example.ui.screens.PrecisePendingSection
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 정밀 분석 결과 칸(설계 PRECISE-RESULT-KEEP-2026-11 §2 · §6): 동작은 아이콘 셋(낭독 이름) · 글이 곧 편집 칸 ·
 * 이 화면에서 받지 않은 결과는 제목이 그렇게 말한다. 393dp 폭에서 아이콘 셋이 모두 보인다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp")
class PrecisePendingSectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun show(fromThisScreen: Boolean = true, newRecord: Boolean = true, calls: MutableList<String> = mutableListOf()) {
    composeTestRule.setContent {
      MyApplicationTheme {
        PrecisePendingSection(
          text = "결과 글",
          receivedAt = 0L,
          fromThisScreen = fromThisScreen,
          newRecord = newRecord,
          expanded = true,
          onToggle = { calls += "toggle" },
          onEdit = { calls += "edit:$it" },
          onReplace = { calls += "replace" },
          onAppend = { calls += "append" },
          onDelete = { calls += "delete" },
          modifier = Modifier.width(393.dp)
        )
      }
    }
  }

  @Test
  fun threeIconActionsHaveSpokenNames_andCallTheirActions() {
    val calls = mutableListOf<String>()
    show(calls = calls)
    composeTestRule.onNodeWithContentDescription("밑줄 문장을 이 결과로 바꾸기").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithContentDescription("밑줄 문장 뒤에 덧붙이기").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithContentDescription("정밀 분석 결과 지우기").assertIsDisplayed().performClick()
    assertEquals(listOf("replace", "append", "delete"), calls)
  }

  @Test
  fun textIsTheEditor() {
    val calls = mutableListOf<String>()
    show(calls = calls)
    composeTestRule.onNodeWithTag("precise_pending_text").performTextReplacement("고친 글")
    assertEquals("edit:고친 글", calls.last())
  }

  @Test
  fun resultFromAnotherNewRecordSaysSo() {
    show(fromThisScreen = false, newRecord = true)
    composeTestRule.onNodeWithText("다른 새 기록에서 받은 결과", substring = true).assertIsDisplayed()
  }

  @Test
  fun earlierResultOfTheSameRecordSaysSo() {
    show(fromThisScreen = false, newRecord = false)
    composeTestRule.onNodeWithText("앞서 이 기록에서 받은 결과", substring = true).assertIsDisplayed()
  }
}
