package com.example

import com.example.data.api.GeminiApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 정밀 분석(Gemini) 요청 고정(유료 정책 문항 8 · 2026-12-04).
 * 모델 이름은 Google 목록의 Stable 이름을 직접 적고(내려간 이름의 자동 연결에 기대지 않음),
 * 답하기 전에 따져 보는 양은 오늘 동작(기본 medium)을 글자로 못박는다. 실제 호출 0 — 요청 본문만 본다.
 */
class GeminiRequestTest {

  @Test
  fun modelIsTheListedStableFlash() {
    assertEquals("gemini-3.6-flash", GeminiApiClient.MODEL)
  }

  @Test
  fun requestPinsTodaysThinkingLevel() {
    val json = GeminiApiClient.requestJson("지어낸 지시", "AAAA")
    val level = json.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel")
    // 오늘 동작(모델 기본 medium)을 글자로. MINIMAL로 바꾸는 것은 측정 뒤 상수 한 줄 + 이 단언 한 줄
    assertEquals("MEDIUM", level)
  }

  @Test
  fun requestStillCarriesPromptAndImage() {
    val parts = GeminiApiClient.requestJson("지어낸 지시", "AAAA").getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
    assertEquals("지어낸 지시", parts.getJSONObject(0).getString("text"))
    val inline = parts.getJSONObject(1).getJSONObject("inlineData")
    assertEquals("image/jpeg", inline.getString("mimeType"))
    assertEquals("AAAA", inline.getString("data"))
  }

  @Test
  fun modelNameIsWrittenInOnePlaceOnly() {
    // 앱 코드에 «gemini-숫자» 꼴 이름이 상수 한 줄 밖에 없다 — 옛 이름이 화면 문구 · 설정에 남지 않는다.
    val hits = File("src/main").walkTopDown()
      .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
      .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (Regex("gemini-\\d").containsMatchIn(line)) "${f.name}:${i + 1}" else null } }
      .toList()
    assertEquals(1, hits.size)
    assertTrue(hits.single().startsWith("GeminiApiClient.kt:"))
  }
}
