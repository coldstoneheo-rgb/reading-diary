package com.example

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 시험 소스에서 `ReadingViewModel(`을 직접 만드는 곳은 모두 [ViewModelCleanupRule.keep]을 거치거나
 * 자기 ViewModelStore로 비운다(FirstRunSafetyTest). 새 시험이 이 규칙을 빠뜨리면 그 VM이 **다른** 시험을 간헐적으로 깨뜨린다.
 */
class ViewModelCleanupPolicyTest {

  // FirstRunSafetyTest = 자기 ViewModelStore + tearDown에서 비움 · 나머지 둘은 규칙 자신과 이 시험(글자로만 나온다)
  private val ownStore = setOf("FirstRunSafetyTest.kt", "ViewModelCleanupRule.kt", "ViewModelCleanupPolicyTest.kt")

  private fun testDir(): File = File("src/test/java/com/example").also {
    assertTrue("expected app/src/test/java/com/example to exist (작업 디렉터리 = app 모듈)", it.isDirectory)
  }

  @Test
  fun everyTestViewModelIsCleared() {
    val dir = testDir()
    val kept = dir.walkTopDown().count { it.isFile && it.extension == "kt" && it.name !in ownStore && "viewModels.keep(ReadingViewModel(" in it.readText() }
    assertTrue("규칙을 쓰는 시험 파일이 0개 — 검사가 헛돈다", kept > 0)
    val offenders = dir.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name !in ownStore }
      .flatMap { f ->
        f.readLines().mapIndexedNotNull { i, line ->
          val code = line.substringBefore("//")
          val constructs = Regex("(^|[^.\\w])ReadingViewModel\\(").containsMatchIn(code) && !code.trimStart().startsWith("*")
          if (constructs && !code.contains("viewModels.keep(ReadingViewModel(")) "${f.name}:${i + 1}" else null
        }
      }.toList()
    assertTrue("ViewModelCleanupRule.keep 없이 만든 ReadingViewModel: $offenders", offenders.isEmpty())
  }

  @Test
  fun everyFileThatKeepsDeclaresTheRule() {
    val dir = testDir()
    val missing = dir.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "ViewModelCleanupRule.kt" }
      .filter { "viewModels.keep(" in it.readText() }
      .filterNot { "@get:Rule(order = ViewModelCleanupRule.ORDER) val viewModels = ViewModelCleanupRule()" in it.readText() }
      .map { it.name }.toList()
    assertTrue("규칙 선언이 없는 파일: $missing", missing.isEmpty())
  }
}
