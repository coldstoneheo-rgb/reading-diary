package com.example

import com.example.ui.theme.HandwritingFont
import com.example.ui.theme.handwritingSized
import com.example.ui.theme.inHandwriting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * 교보 손글씨 2020 박도연(TASK-2026-1204). 사용 조건이 재배포 · 개명 · 포맷 변경을 금하고 이 레포는 공개라서,
 * 파일은 레포 밖에 두고 빌드가 assets로 그대로 복사한다. 그 배선과 «레포에 글꼴 파일 0»을 고정한다.
 * 시험은 글꼴 파일 없이 돈다(CI와 같은 조건).
 */
class KyoboFontPolicyTest {

  private val gradle = File("build.gradle.kts")
  private val gitignore = File("../.gitignore")

  @Test
  fun noFontFileIsInTheRepo() {
    val found = File("..").walkTopDown()
      .onEnter { it.name !in setOf("build", ".gradle", ".git", ".kotlin", ".idea", "node_modules", "worktrees") }
      .filter { it.isFile && (it.extension.equals("otf", true) || it.extension.equals("ttf", true)) }
      .map { it.path }
      .toList()
    assertEquals("레포 안에 글꼴 파일이 있다(공개 레포 = 재배포)", emptyList<String>(), found)
  }

  @Test
  fun gitignoreBlocksFontFiles() {
    val lines = gitignore.readLines().map { it.trim() }
    assertTrue(".gitignore에 *.otf가 없다", "*.otf" in lines)
    assertTrue(".gitignore에 *.ttf가 없다", "*.ttf" in lines)
  }

  @Test
  fun buildCopiesTheFontAsIsAndOnlyReleaseRequiresIt() {
    val code = gradle.readText()
    assertTrue("글꼴이 생성 assets로 붙지 않는다", "variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyKyoboFont::outputDir)" in code)
    assertTrue("release만 파일을 요구해야 한다(CI · debug는 파일 없이 초록)", "required.set(variant.buildType == \"release\")" in code)
    assertTrue("파일을 이름 그대로 복사해야 한다(개명 금지)", "src.copyTo(out.resolve(src.name))" in code)
    assertTrue("공식 배포본 sha256 대조가 없다", Regex("kyoboFontSha256 = \"[0-9a-f]{64}\"").containsMatchIn(code))
    assertTrue("res/font로 넣으면 소문자 개명이 된다", "res/font" !in code.lines().filterNot { it.trim().startsWith("//") }.joinToString("\n"))
  }

  @Test
  fun pickAssetChoosesAFontFileOrNothing() {
    assertNull(HandwritingFont.pickAsset(null))
    assertNull(HandwritingFont.pickAsset(arrayOf()))
    assertNull(HandwritingFont.pickAsset(arrayOf("readme.txt")))
    assertEquals("fonts/KyoboHandwriting2020pdy.otf", HandwritingFont.pickAsset(arrayOf("A.otf", "x.txt", "KyoboHandwriting2020pdy.otf")))
    assertNull("다른 글꼴은 손글씨 자리에 쓰지 않는다", HandwritingFont.pickAsset(arrayOf("b.otf", "A.TTF")))
    assertNull("개명된 사본은 쓰지 않는다", HandwritingFont.pickAsset(arrayOf("kyobohandwriting2020pdy.otf")))
    val gradleName = Regex("val kyoboFontName = \"([^\"]+)\"").find(gradle.readText())?.groupValues?.get(1)
    assertEquals("앱과 빌드의 파일 이름이 다르다", HandwritingFont.FILE_NAME, gradleName)
  }

  /** 비교판 범위 스위치는 사용자 결정(12-06 «넣는다 ㉡») 뒤 걷었다 — 다시 들어오지 않게. */
  @Test
  fun scopeSwitchIsGone() {
    assertTrue("빌드 속성 kyobo.scope가 남았다", "kyobo.scope" !in gradle.readText() && "KYOBO_SCOPE" !in gradle.readText())
    val theme = File("src/main/java/com/example/ui/theme/HandwritingFont.kt").readText()
    assertTrue("범위 스위치 · 앱 전체(Typography) 길이 남았다", "enum class Scope" !in theme && "Typography.inHandwriting" !in theme)
  }

  @Test
  fun inHandwritingSwapsFamilyWithoutSyntheticSlantOrWeight() {
    val base = androidx.compose.ui.text.TextStyle(
      fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
      fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
    )
    assertEquals("손글씨 없으면 그대로", base, base.inHandwriting(null))
    val hw = androidx.compose.ui.text.font.FontFamily.Cursive
    val s = base.inHandwriting(hw)
    assertEquals(hw, s.fontFamily)
    assertEquals(androidx.compose.ui.text.font.FontStyle.Normal, s.fontStyle)
    assertEquals(androidx.compose.ui.text.font.FontWeight.Normal, s.fontWeight)
    val sized = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, lineHeight = 30.sp).inHandwriting(hw)
    assertEquals("손글씨 자리 크기 보정", 20f * HandwritingFont.SIZE_BOOST, sized.fontSize.value, 0.001f)
    assertEquals("줄 높이도 같이", 30f * HandwritingFont.SIZE_BOOST, sized.lineHeight.value, 0.001f)
  }

  /** 글꼴을 읽는 동안 앱 이름을 기기 글꼴로 그리지 않는다(조건 9 · 깜빡임 0). 준비되면 손글씨로 나타난다. */
  @Test
  fun titleIsNotDrawnInTheDeviceFontWhileTheFontLoads() {
    val dash = File("src/main/java/com/example/ui/screens/DashboardScreen.kt").readText()
    assertEquals("앱 이름이 읽는 동안 비워지지 않는다", 1, dash.split("modifier = Modifier.hideWhileNoteFontLoads()").size - 1)
    // 비운 동안에도 손글씨 줄 높이로 자리를 잡아, 나타날 때 아래 «전체 내역»이 밀리지 않는다.
    assertEquals("앱 이름 자리 높이를 손글씨 기준으로 잡지 않는다", 1, dash.split(".inHandwriting(noteFont()).reserveNoteSlot()").size - 1)
    val title = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
    assertEquals("비운 자리 줄 높이 = 손글씨 줄 높이", title.inHandwriting(androidx.compose.ui.text.font.FontFamily.Cursive).lineHeight, title.handwritingSized().lineHeight)
    val main = File("src/main/java/com/example/MainActivity.kt").readText()
    assertTrue("읽는 중 상태를 화면 트리에 내려 주지 않는다", "LocalHandwritingPending provides pending" in main)
    assertTrue("상한 뒤 비움을 풀지 않는다", "delay(HandwritingFont.PENDING_CAP_MS)" in main)
  }

  /** 손글씨가 붙는 자리(비교판 ㉡ = 문장 + 내 메모 + 앱 이름). 배선을 지우면 빨강. */
  @Test
  fun readingPlacesUseTheHandwritingFont() {
    val dir = File("src/main/java/com/example/ui/screens")
    fun count(file: String, needle: String) = File(dir, file).readText().split(needle).size - 1
    assertEquals("상세 문장 카드: 문장 · 메모", 1, count("BookDetailScreen.kt", ".inHandwriting(quoteFont())"))
    assertEquals("상세 문장 카드: 메모", 1, count("BookDetailScreen.kt", ".inHandwriting(noteFont())"))
    assertEquals("기억 서랍 문장(카드 · 찾기 발췌)", 2, count("KnowledgeDrawerScreen.kt", ".inHandwriting(quoteFont())"))
    assertEquals("기억 서랍 메모 2곳", 2, count("KnowledgeDrawerScreen.kt", ".inHandwriting(noteFont())"))
    assertEquals("문장 찾기 문장(펼친 것 · 접힌 발췌)", 2, count("PhraseRecallScreen.kt", ".inHandwriting(quoteFont())"))
    assertEquals("문장 찾기 메모", 1, count("PhraseRecallScreen.kt", ".inHandwriting(noteFont())"))
    assertEquals("앱 이름", 1, count("DashboardScreen.kt", ".inHandwriting(noteFont())"))
    assertEquals("기억 서랍 «책 사이의 연결» 원문 · 메모", 1, count("KnowledgeDrawerScreen.kt", ".inHandwriting(if (q.source == QuoteSource.TEXT) quoteFont() else noteFont())"))
    val main = File("src/main/java/com/example/MainActivity.kt").readText()
    assertTrue("글꼴을 화면 트리에 내려 주지 않는다", "CompositionLocalProvider(LocalHandwritingFont provides handwriting" in main)
    // 글꼴 읽기를 부르지 않으면 글꼴이 영영 null(손글씨 0)인데 위 줄만으로는 초록이다(critic 12-06).
    val onCreate = main.substringAfter("override fun onCreate").substringBefore("setContent {")
    assertTrue("onCreate에서 글꼴을 읽지 않는다", "loadHandwritingFont()" in onCreate)
  }

  // 글꼴 준비 시간 측정 로그는 사용자 폰 확인용이었다(#140 REPORT «사용자 폰 확인까지 둔다») — 확인이 끝나 서명 판(12-10)에는 남기지 않는다.
  @Test
  fun fontLoadTimingLogIsGone() {
    val main = File("src/main/java/com/example/MainActivity.kt").readText()
    val load = main.substringAfter("private fun loadHandwritingFont()").substringBefore("override fun onResume")
    assertTrue("글꼴 읽기 함수를 찾지 못했다", load.length < main.length)
    assertTrue("글꼴 읽기에 로그 줄이 남아 있다", "Log." !in load)
    assertTrue("글꼴 읽기에 측정용 시계가 남아 있다", "SystemClock" !in load)
  }
}
