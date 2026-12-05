package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R8 구성 고정(2번째 빌드 · 2026-11-27 r8Debug 에뮬레이터 실행 점검).
 * ML Kit는 등록기(…Registrar)를 리플렉션으로 인자 없는 생성자에서 만든다. R8 full mode가 그 생성자를 지우면
 * 디버그 빌드 · 단위 시험은 모두 통과하는데 출시 빌드에서만 글자 인식이 오류, 바코드 스캐너가 조용히 안 열린다.
 * 단위 시험으로는 R8 결과를 볼 수 없으므로 규칙 줄과 «실행 점검 빌드가 release와 같은 규칙을 읽는다»를 소스로 고정한다.
 */
class R8RulesPolicyTest {

  private val rules = File("proguard-rules.pro")
  private val gradle = File("build.gradle.kts")

  @Test
  fun keepsMlKitRegistrarConstructors() {
    val lines = rules.readLines().map { it.trim() }.filterNot { it.startsWith("#") }
    assertTrue("proguard-rules.pro에 ML Kit 등록기 생성자 유지 규칙이 없다", "-keep class com.google.mlkit.**Registrar { <init>(); }" in lines)
  }

  @Test
  fun r8DebugIsReleaseWithTheDebugKey() {
    val code = gradle.readText()
    val block = Regex("create\\(\"r8Debug\"\\)\\s*\\{([^}]*)\\}").find(code)?.groupValues?.get(1)
    assertTrue("r8Debug 빌드 타입이 없다", block != null)
    // 블록 안 줄이 정확히 이 넷뿐이다 — 중첩 블록 · debuggable · 축소 · 규칙 파일을 따로 바꾸는 줄이 끼면 실패한다.
    // 접미사는 Play 설치본 옆에 나란히 깔기 위한 것(3번째 빌드 · 사용자 폰 점검)이고 R8 결과에 닿지 않는다.
    val lines = block!!.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("//") }
    assertEquals(
      listOf(
        "initWith(getByName(\"release\"))",
        "signingConfig = signingConfigs.getByName(\"debugConfig\")",
        "matchingFallbacks += listOf(\"release\")",
        "applicationIdSuffix = \".r8check\"",
      ),
      lines
    )
    assertTrue("r8Debug 블록 안에 중첩 블록이 있다", !block.contains("{"))
  }

  /**
   * 릴리스 유지 검사(2026-12-01): 축소 결과에서 «있어야 하는 클래스 · 생성자»가 빠지거나 이름이 바뀌면 빌드가 멈춘다.
   * 검사 자체는 R8 결과(mapping.txt · dex)를 보는 Gradle 단계라 단위 시험이 돌리지 못한다 — 목록 꼴과 배선만 고정한다.
   * 배선이 실제로 빌드를 멈추는지는 음성 대조(목록에 없는 줄 1개 → 축소 태스크 실패)로만 보증된다(REPORT 2026-12-01 §4).
   */
  @Test
  fun releaseKeepsListCoversNameBuiltClasses() {
    val lines = File("release-keeps.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    val entry = Regex("""^[\w.$]+\.([\w$]+): \1\([\w.$, ]*\)( \| rename-ok)?$""") // 배열 인자는 검사기 descriptor()가 못 읽으므로 꼴에서 막는다
    lines.forEach { assertTrue("꼴이 아니다(클래스: 단순이름(인자) [| rename-ok]): $it", entry.matches(it)) }
    listOf(
      "androidx.core.app.CoreComponentFactory: CoreComponentFactory()",
      "com.google.mlkit.vision.text.internal.TextRegistrar: TextRegistrar()",
      "com.example.data.AppDatabase_Impl: AppDatabase_Impl()",
      "com.example.MainActivity: MainActivity()",
    ).forEach { assertTrue("release-keeps.txt에 없다: $it", it in lines) }
    // ViewModel 줄은 (Application) 생성자 · rename-ok (ViewModelCleanupPolicyTest가 «이름(»을 생성 코드로 읽으므로 나눠서 본다)
    val vm = lines.singleOrNull { it.startsWith("com.example.ui.viewmodel.ReadingViewModel: ") }
    assertTrue("release-keeps.txt에 ViewModel 줄이 없다", vm != null && vm.endsWith("(android.app.Application) | rename-ok"))
    // 이름 문자열로 찾는 것(매니페스트 · meta-data · Room _Impl)에 rename-ok가 붙으면 이름 검사가 빠진다
    lines.filter { it.endsWith("| rename-ok") }.forEach {
      assertTrue("rename-ok는 클래스 참조로 만드는 ViewModel만: $it", it.startsWith("com.example.ui.viewmodel."))
    }
  }

  @Test
  fun everyMinifyTaskChecksReleaseKeeps() {
    val code = gradle.readText()
    assertTrue("release-keeps.txt를 읽지 않는다", "file(\"release-keeps.txt\")" in code)
    assertTrue("축소 태스크마다 검사가 걸리지 않는다", "it.name.startsWith(\"minify\") && it.name.endsWith(\"WithR8\")" in code)
    assertTrue("검사가 mapping.txt를 보지 않는다", "outputs/mapping/\$variant/mapping.txt" in code)
    assertTrue("검사가 dex를 dexdump로 보지 않는다", "ProcessBuilder(dexdump.path, dex.path)" in code)
    assertTrue("검사가 빌드를 멈추지 않는다", "throw GradleException(" in code)
    assertTrue("빈 목록이 통과한다", "if (required.isEmpty()) fail(" in code)
    // 이름으로 붙는 검사라 AGP가 태스크 이름을 바꾸면 조용히 빠진다 — 설정 단계에서 세 태스크가 있는지 본다
    listOf("minifyReleaseWithR8", "minifyReleaseR8CheckWithR8", "minifyR8DebugWithR8").forEach {
      assertTrue("검사 붙을 태스크 확인에서 빠졌다: $it", "\"$it\"" in code)
    }
    assertTrue("검사 붙을 태스크가 없어도 빌드가 멈추지 않는다", Regex("""if \(missing\.isNotEmpty\(\)\) \{\s+throw GradleException\(""").containsMatchIn(code))
  }

  /** 폰에 Play 설치본과 나란히 깔릴 때 아이콘 이름으로 가른다 — r8Debug 이름이 main 이름과 달라야 한다. */
  @Test
  fun r8DebugHasItsOwnLabel() {
    val name = Regex("<string name=\"app_name\">([^<]*)</string>")
    val main = name.find(File("src/main/res/values/strings.xml").readText())?.groupValues?.get(1)
    val check = name.find(File("src/r8Debug/res/values/strings.xml").readText())?.groupValues?.get(1)
    assertTrue("r8Debug app_name이 없다", check != null)
    assertTrue("r8Debug 이름이 main과 같다: $check", check != main)
  }
}
