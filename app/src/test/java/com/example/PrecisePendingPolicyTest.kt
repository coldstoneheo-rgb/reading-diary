package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 정밀 분석 보류 파일의 공개 레포 · 개인정보 선(설계 PRECISE-RESULT-KEEP-2026-11 §3 · §6-4):
 * 경로는 숫자 id와 `new`만 · 백업 묶음에 실리지 않음 · 로그에 내용 · 경로를 쓰지 않음.
 */
class PrecisePendingPolicyTest {
    private val src = File("src/main/java/com/example")
    private fun read(rel: String) = File(src, rel).readText()

    @Test fun pathIsBuiltFromNumbersAndNewOnly() {
        val store = read("data/ocr/PrecisePendingStore.kt")
        // 경로를 만드는 곳은 fileFor 한 곳이고, 재료는 bookId · diaryId(Int)와 NEW뿐이다
        assertTrue(store.contains("File(File(root, owner.bookId.toString()), \"\${owner.diaryId?.toString() ?: NEW}.txt\")"))
        assertTrue(store.contains("private const val NEW = \"new\""))
        assertTrue(Regex("""data class Owner\(val bookId: Int, val diaryId: Int\?\)""").containsMatchIn(store))
    }

    @Test fun storeLivesUnderNoBackupAndBackupNeverMentionsIt() {
        val vm = read("ui/viewmodel/ReadingViewModel.kt")
        assertTrue(vm.contains("PrecisePendingStore(java.io.File(application.noBackupFilesDir, PrecisePendingStore.DIR_NAME))"))
        File(src, "data/backup").walk().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            assertFalse("${f.name}가 보류 파일을 백업에 담는다", text.contains("precise_pending") || text.contains("PrecisePendingStore"))
        }
    }

    @Test fun noLoggingInTheStoreOrItsViewModelPaths() {
        val store = read("data/ocr/PrecisePendingStore.kt")
        assertFalse(Regex("""\bLog\.[vdiwe]\(|println\(|printStackTrace\(""").containsMatchIn(store))
        val vm = read("ui/viewmodel/ReadingViewModel.kt")
        val pendingBlock = vm.substringAfter("val precisePending = MutableStateFlow").substringBefore("fun processPreciseAnalysis(")
        assertFalse(Regex("""\bLog\.[vdiwe]\(|println\(|printStackTrace\(""").containsMatchIn(pendingBlock))
    }
}
