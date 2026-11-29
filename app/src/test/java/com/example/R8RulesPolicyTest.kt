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
