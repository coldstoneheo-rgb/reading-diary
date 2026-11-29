package com.example.data.ocr

import java.io.File

/**
 * 저장 전 정밀 분석 결과 보관(설계 = docs/design/PRECISE-RESULT-KEEP-2026-11.md §3).
 * 유료 키로 받은 결과가 창 닫기 · 화면 이탈 · 프로세스 죽음으로 사라지지 않게 기기 파일에 둔다.
 *
 * - 경로는 숫자 id만: `<root>/<bookId>/<diaryId 또는 new>.txt` — 책 제목 · 본문 글자가 경로에 들어가지 않는다.
 * - 파일 첫 줄 = 받은 시각(epoch ms), 그 뒤 = 결과 글. 편집 저장([updateText])은 첫 줄을 바꾸지 않는다.
 * - 루트는 noBackupFilesDir 아래라 자동 백업 · 기기 이전에서 빠지고, 백업 zip(BackupArchive)에도 들어가지 않는다.
 * - 동시성은 호출자(ReadingViewModel의 mutex)가 맡는다. 이 클래스는 동기 파일 IO만 한다(JVM 시험).
 * - Gemini 클래스를 참조하지 않는다(GeminiKeyPolicyTest 범위 밖) — 글만 다룬다.
 */
class PrecisePendingStore(val root: File) {

    data class Pending(val receivedAt: Long, val text: String)

    /** 소유자: 책 id + 기록 id(새 기록이면 null). */
    data class Owner(val bookId: Int, val diaryId: Int?)

    fun fileFor(owner: Owner): File =
        File(File(root, owner.bookId.toString()), "${owner.diaryId?.toString() ?: NEW}.txt")

    fun read(owner: Owner): Pending? {
        val f = fileFor(owner)
        if (!f.isFile) return null
        val raw = runCatching { f.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val nl = raw.indexOf('\n')
        if (nl < 0) return null
        val at = raw.substring(0, nl).toLongOrNull() ?: return null
        return Pending(at, raw.substring(nl + 1))
    }

    /** 새 결과(정밀 분석 성공). 앞 결과는 덮는다 — 덮기 전 확인은 화면 몫(설계 §2-4). */
    fun write(owner: Owner, pending: Pending) {
        val f = fileFor(owner)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText("${pending.receivedAt}\n${pending.text}", Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            // Windows 등 덮어쓰는 rename이 안 되는 곳: 내용을 직접 옮긴다(옛 파일을 먼저 지우지 않는다)
            tmp.copyTo(f, overwrite = true)
            tmp.delete()
        }
    }

    /** 칸 편집 저장. 파일이 없으면(이미 지워짐) 아무것도 쓰지 않는다 — 지운 결과를 늦은 편집이 되살리지 않게. */
    fun updateText(owner: Owner, text: String): Boolean {
        val current = read(owner) ?: return false
        write(owner, current.copy(text = text))
        return true
    }

    fun delete(owner: Owner) {
        fileFor(owner).delete()
        File(root, owner.bookId.toString()).let { dir -> if (dir.list()?.isEmpty() == true) dir.delete() }
    }

    /** 기록이 지워졌다: 그 기록 id의 파일(책 폴더는 모름 — 기록 id는 앱 전체에서 하나뿐이라 모든 책 폴더에서 찾는다). */
    fun deleteDiary(diaryId: Int) {
        root.listFiles()?.forEach { dir ->
            File(dir, "$diaryId.txt").delete()
            if (dir.isDirectory && dir.list()?.isEmpty() == true) dir.delete()
        }
    }

    fun deleteBook(bookId: Int) {
        File(root, bookId.toString()).deleteRecursively()
    }

    fun deleteAll() {
        root.deleteRecursively()
    }

    /**
     * DB에 없는 책 · 기록의 파일을 지운다. 반환 = 지운 파일 수.
     * 호출자는 **DB 조회가 성공했을 때만** 부른다(조회 실패를 빈 목록으로 넘기면 전부 지워진다).
     */
    fun sweep(bookIds: Set<Int>, diaryIdsByBook: Map<Int, Set<Int>>): Int {
        var removed = 0
        root.listFiles()?.forEach { dir ->
            val bookId = dir.name.toIntOrNull()
            if (!dir.isDirectory || bookId == null || bookId !in bookIds) {
                removed += dir.walkBottomUp().count { it.isFile }
                dir.deleteRecursively()
                return@forEach
            }
            val diaries = diaryIdsByBook[bookId].orEmpty()
            dir.listFiles()?.forEach { f ->
                val stem = f.name.removeSuffix(".txt")
                val keep = f.isFile && f.name.endsWith(".txt") && (stem == NEW || stem.toIntOrNull()?.let { it in diaries } == true)
                if (!keep) { if (f.isFile) removed++; f.deleteRecursively() }
            }
            if (dir.list()?.isEmpty() == true) dir.delete()
        }
        return removed
    }

    companion object {
        const val DIR_NAME = "precise_pending"
        private const val NEW = "new"
    }
}
