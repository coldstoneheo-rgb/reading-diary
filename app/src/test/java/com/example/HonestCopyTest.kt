package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ADR-003: 화면 문구가 앱이 실제로 하는 일과 어긋나지 않게 고정한다.
 * 가짜 백업·복원(Q7)처럼 "동작 없이 성공을 말하는" 문구가 프로덕션 소스에 다시 들어오면 실패한다.
 * 소스 grep 방식은 GeminiKeyPolicyTest.geminiClient_isNotReferencedByAnyProductionPath와 같다.
 */
class HonestCopyTest {

  /** 프로덕션 소스와 리소스(문구가 strings.xml로 옮겨져도 잡히도록). */
  private fun mainSources(): List<File> {
    val mainSrc = File("src/main")
    assertTrue("expected app/src/main to exist", mainSrc.isDirectory)
    return mainSrc.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.toList()
  }

  @Test
  fun noFakeBackupOrRestoreCopyInProductionSources() {
    // 제거된 가짜 기능의 문구. 실제 백업/복원 구현이 들어오는 PR에서만 이 목록을 줄일 수 있다.
    val forbidden = listOf(
      "클라우드 백업 및 복원",
      "데이터 백업 및 복원",
      "클라우드 동기화",
      "동기화 실행",
      "백업 동기화가 안전하게 완료",
      "복원 진행하기",
      "클라우드 아카이브",
      "iCloud",
      "runSimulatedProgress",
      // 마크다운 내보내기는 되돌리는 기능이 없으므로 «백업»이 아니다(ADR-005 §6, STAGE2-PLAN ②).
      "마크다운 백업"
    )
    val offenders = mainSources().flatMap { file ->
      val text = file.readText()
      forbidden.filter { text.contains(it) }.map { "${file.path}: \"$it\"" }
    }
    assertTrue("fake backup/restore copy found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }

  /** 저장 코드 없이 «저장되었습니다»를 띄우던 이미지 저장 버튼과, 글만 보내면서 이미지라고 부르던 문구. 실제 이미지 저장을 만드는 PR에서만 줄인다. */
  @Test
  fun noFakeImageSaveOrImageShareCopy() {
    val forbidden = listOf("갤러리로 성공적으로 저장", "이미지 저장", "이미지 카드", "SNS 공유", "컬러 필터", "공유 다이얼로그를 호출")
    val offenders = mainSources().flatMap { file ->
      val text = file.readText()
      forbidden.filter { text.contains(it) }.map { "${file.path}: \"$it\"" }
    }
    assertTrue("fake image save/share copy found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }

  /** 공유 시트로 나가는 글 전부 — 편집창 글과 책 정보뿐이고 빈 칸은 빠진다. */
  @Test
  fun shareText_isExactlyTheSentenceAndTheBook() {
    assertEquals("\"문장\"\n\n『책』 · 지은이 · 12쪽", com.example.ui.screens.diaryShareText("문장", "책", "지은이", "12"))
    assertEquals("\"문장\"\n\n『책』", com.example.ui.screens.diaryShareText("문장", "책", " ", ""))
  }

  /** 글자 인식 모델은 설치할 때 미리 받게 선언한다(첫 인식이 모델 내려받기로 실패하지 않게). */
  @Test
  fun manifest_declaresInstallTimeKoreanOcrModel() {
    val manifest = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
    val value = Regex("com\\.google\\.mlkit\\.vision\\.DEPENDENCIES\"\\s+android:value=\"([^\"]*)\"").find(manifest)?.groupValues?.get(1)
    assertTrue("value=$value", value.orEmpty().split(",").containsAll(listOf("ocr_korean", "barcode_ui")))
  }

  /** 안드로이드 기본 로봇 아이콘으로 되돌아가지 않게 한다. */
  @Test
  fun launcherIcon_isNotTheDefaultTemplate() {
    val drawables = File("src/main/res/drawable")
    assertFalse(File(drawables, "ic_launcher_background.xml").readText().contains("#3DDC84", ignoreCase = true))
    assertFalse(File(drawables, "ic_launcher_foreground.xml").readText().contains("M31,63.928"))
    for (name in listOf("ic_launcher", "ic_launcher_round")) {
      val adaptive = File("src/main/res/mipmap-anydpi-v26/$name.xml").readText()
      for (layer in listOf("background", "foreground", "monochrome")) assertTrue(adaptive.contains("@drawable/ic_launcher_$layer"))
      // 기본 템플릿의 구형 아이콘(크기로 식별: 초기 커밋의 xxxhdpi 바이트 수)이 아니다.
      assertFalse(File("src/main/res/mipmap-xxxhdpi/$name.webp").length() in listOf(5743L, 11709L))
    }
    // 2026-12-03 확정 그림(꺾쇠 안 «문장서랍»): 앞층·단색층이 밀도마다 있는 그림을 가리킨다.
    for ((layer, art) in listOf("foreground" to "ic_launcher_art", "monochrome" to "ic_launcher_mono_art")) {
      val xml = File(drawables, "ic_launcher_$layer.xml").readText()
      assertTrue(layer, xml.contains("<bitmap") && xml.contains("@drawable/$art"))
    }
    for (d in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) for (art in listOf("ic_launcher_art", "ic_launcher_mono_art")) {
      assertTrue("$d/$art", File("src/main/res/drawable-$d/$art.webp").length() > 0)
    }
  }

  /** ADR-003 실행 7: 도서 검색 안내가 존재하지 않는 키 입력 화면으로 보내면 안 된다(오너 결정: 키 입력 UI 없음, ADR-005 §4). */
  @Test
  fun noDeadEndKeySetupCopyInProductionSources() {
    val forbidden = listOf(
      Regex("API 설정하기"),
      // "키를 설정에 등록해 주세요"류의 지시문만 잡는다. "키가 등록되어 있지 않습니다"라는 사실 서술은 허용.
      Regex("(네이버|Naver|카카오|Kakao).{0,20}(키|Key).{0,20}(설정|등록|추가)(해|하)", RegexOption.IGNORE_CASE)
    )
    val offenders = mainSources().flatMap { file ->
      val text = file.readText()
      forbidden.filter { it.containsMatchIn(text) }.map { "${file.path}: /${it.pattern}/" }
    }
    assertTrue("dead-end key setup copy found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }

  /** 명세 §3.5: 사진을 보관하기 시작했으므로 «저장하지 않는다»는 옛 문구가 앱·처리방침에 남으면 거짓이다. */
  @Test
  fun noPhotoNotStoredCopy() {
    val forbidden = listOf("사진 자체는 일기에 저장되지 않습니다", "사진은 일기에 저장되지 않")
    val policy = File("../docs/privacy/privacy-policy.html")
    assertTrue("expected privacy policy at ${policy.path}", policy.isFile)
    val offenders = (mainSources() + policy).flatMap { file ->
      val text = file.readText()
      forbidden.filter { text.contains(it) }.map { "${file.path}: \"$it\"" }
    }
    assertTrue("stale photo copy found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }

  /**
   * ADR-004 Q8: «옵시디언»은 내보내기 구현이 소스에 있을 때만 허용한다. 조건 = [root] 아래
   * `src/main/java/com/example/data/export/DocumentTree.kt`가 있고 `DocumentsContract.createDocument`를 포함한다.
   */
  private fun obsidianExportImplemented(root: File): Boolean {
    val tree = File(root, "src/main/java/com/example/data/export/DocumentTree.kt")
    return tree.isFile && tree.readText().contains("DocumentsContract.createDocument")
  }

  /** 조건 판정 자체를 고정한다: 파일이 없거나 SAF 생성 호출이 없으면 다시 금지된다. */
  @Test
  fun obsidianAllowanceRequiresSafExportImplementation() {
    val root = kotlin.io.path.createTempDirectory("honestcopy").toFile()
    try {
      assertFalse("no export file → forbidden", obsidianExportImplemented(root))
      val file = File(root, "src/main/java/com/example/data/export/DocumentTree.kt")
      file.parentFile!!.mkdirs()
      file.writeText("interface DocumentTree { fun existingNames(): Set<String> }")
      assertFalse("export file without createDocument → forbidden", obsidianExportImplemented(root))
      file.writeText("val x = DocumentsContract.createDocument(resolver, parent, mime, name)")
      assertTrue("export file with createDocument → allowed", obsidianExportImplemented(root))
      file.delete()
      assertFalse("file deleted → forbidden again", obsidianExportImplemented(root))
      // 실제 프로덕션 소스는 지금 조건을 만족한다(이 PR이 구현을 넣었다).
      assertTrue(obsidianExportImplemented(File(".")))
    } finally {
      root.deleteRecursively()
    }
  }

  /** ADR-003 Q6: 기억 서랍은 LLM 생성도, 타사 앱 연동도 하지 않는다. 그렇게 읽히는 단어를 app/src/main에서 금지한다. */
  @Test
  fun noOverstatedFeatureVocabularyInProductionSources() {
    // «옵시디언»은 내보내기 구현이 있을 때만 허용(ADR-004 Q8). 나머지는 무조건 금지.
    val obsidian = if (obsidianExportImplemented(File("."))) emptyList()
    else listOf(Regex("Obsidian", RegexOption.IGNORE_CASE), Regex("옵시디언"))
    val forbidden = obsidian + listOf(
      Regex("\\bRAG\\b", RegexOption.IGNORE_CASE),
      Regex("Logseq", RegexOption.IGNORE_CASE), Regex("뇌세포"), Regex("브레인 링킹"), Regex("매칭 연동률"),
      Regex("연결 성공 지식"), Regex("지능형 기억"), Regex("v1\\.2\\.0"),
      // 옛 앱 이름들. 앱 이름은 «문장서랍»(2026-11-25 사용자 결정, 그 앞 이름은 ADR-005).
      Regex("나만의 서재 다이어리"), Regex("독서 ?다이어리")
    )
    val offenders = mainSources().flatMap { file ->
      val text = file.readText()
      forbidden.filter { it.containsMatchIn(text) }.map { "${file.path}: /${it.pattern}/" }
    }
    assertTrue("overstated vocabulary found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }
}
