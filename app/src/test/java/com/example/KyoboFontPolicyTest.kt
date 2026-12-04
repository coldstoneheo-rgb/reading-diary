package com.example

import com.example.ui.theme.HandwritingFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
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
  fun releaseKeepCheckFailsWhenItsTaskIsMissing() {
    assertTrue(gradle.readText().contains("if (\"minifyReleaseWithR8\" !in tasks.names)"))
  }

  @Test
  fun pickAssetChoosesAFontFileOrNothing() {
    assertNull(HandwritingFont.pickAsset(null))
    assertNull(HandwritingFont.pickAsset(arrayOf()))
    assertNull(HandwritingFont.pickAsset(arrayOf("readme.txt")))
    assertEquals("fonts/KyoboHandwriting2020pdy.otf", HandwritingFont.pickAsset(arrayOf("x.txt", "KyoboHandwriting2020pdy.otf")))
    assertEquals("fonts/A.TTF", HandwritingFont.pickAsset(arrayOf("b.otf", "A.TTF")))
  }
}
