package com.example.debugtools

import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

/** 4번째 빌드 ② 측정 카드(디버그 전용): 파일 이름에 글이 들어가지 않고, 기본 모드가 지우기 없는 BASE다. */
class ScanCaptureTest {

  @Test
  fun fileName_isModeAndTimeOnly() {
    val at = Calendar.getInstance(TimeZone.getDefault()).apply { set(2026, Calendar.NOVEMBER, 29, 13, 5, 9) }.time
    assertEquals("scan-BASE-20261129-130509.jpg", ScanCapture.fileName("BASE", at))
  }

  @Test
  fun modeNames() {
    assertEquals("BASE", modeName(GmsDocumentScannerOptions.SCANNER_MODE_BASE))
    assertEquals("FILTER", modeName(GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER))
    assertEquals("FULL", modeName(GmsDocumentScannerOptions.SCANNER_MODE_FULL))
  }

  /** 기본(처음 고른) 모드 = BASE · 스캐너 의존성은 디버그 · 측정 빌드에만(릴리스 · r8Debug 0). */
  @Test
  fun defaultIsBase_andScannerIsDebugOnly() {
    val src = File("src/debug/java/com/example/debugtools/ScanCaptureSection.kt").readText()
    assertTrue(src.contains("var mode by rememberSaveable { mutableIntStateOf(GmsDocumentScannerOptions.SCANNER_MODE_BASE) }"))
    val gradle = File("build.gradle.kts").readLines().map { it.trim() }
    // 카탈로그 별칭(document.scanner)과 문자열 좌표(mlkit-document-scanner) 둘 다 — 어느 쪽으로 implementation에 들어가도 잡는다
    val uses = gradle.filter { ("document.scanner" in it || "document-scanner" in it) && !it.startsWith("//") }
    assertEquals(
      listOf("debugImplementation(libs.play.services.mlkit.document.scanner)", "\"scanMeasureImplementation\"(libs.play.services.mlkit.document.scanner)"),
      uses
    )
    assertTrue(File("src/release").walkTopDown().none { it.isFile && "documentscanner" in it.readText() })
    // main에서 스캐너를 부르면 릴리스 컴파일에서야 깨진다 — 디버그 시험에서 먼저 잡는다
    assertTrue(File("src/main").walkTopDown().none { it.isFile && "documentscanner" in it.readText() })
  }
}
