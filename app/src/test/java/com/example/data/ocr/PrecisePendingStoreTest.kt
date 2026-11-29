package com.example.data.ocr

import com.example.data.ocr.PrecisePendingStore.Owner
import com.example.data.ocr.PrecisePendingStore.Pending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrecisePendingStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun store() = PrecisePendingStore(tmp.newFolder("precise_pending"))

    @Test fun pathUsesNumericIdsOnly() {
        val s = store()
        assertEquals("3/new.txt", s.fileFor(Owner(3, null)).relativeTo(s.root).invariantSeparatorsPath)
        assertEquals("3/17.txt", s.fileFor(Owner(3, 17)).relativeTo(s.root).invariantSeparatorsPath)
    }

    @Test fun writeThenReadKeepsMultilineTextAndTime() {
        val s = store()
        val text = "첫 줄\n\n둘째 단락 — 끝"
        s.write(Owner(1, null), Pending(1_700_000_000_000, text))
        assertEquals(Pending(1_700_000_000_000, text), s.read(Owner(1, null)))
    }

    @Test fun editKeepsReceivedTime() {
        val s = store()
        s.write(Owner(1, 2), Pending(42L, "a"))
        assertTrue(s.updateText(Owner(1, 2), "b"))
        assertEquals(Pending(42L, "b"), s.read(Owner(1, 2)))
    }

    @Test fun lateEditAfterDeleteDoesNotResurrect() {
        val s = store()
        s.write(Owner(1, null), Pending(1L, "a"))
        s.delete(Owner(1, null))
        assertFalse(s.updateText(Owner(1, null), "late"))
        assertNull(s.read(Owner(1, null)))
    }

    @Test fun deleteOneOwnerLeavesOthers() {
        val s = store()
        s.write(Owner(1, null), Pending(1L, "new"))
        s.write(Owner(1, 5), Pending(2L, "five"))
        s.write(Owner(2, null), Pending(3L, "other"))
        s.delete(Owner(1, null))
        assertNull(s.read(Owner(1, null)))
        assertEquals("five", s.read(Owner(1, 5))?.text)
        assertEquals("other", s.read(Owner(2, null))?.text)
    }

    @Test fun deleteBookRemovesOnlyThatBook() {
        val s = store()
        s.write(Owner(1, 5), Pending(1L, "x"))
        s.write(Owner(2, null), Pending(1L, "y"))
        s.deleteBook(1)
        assertNull(s.read(Owner(1, 5)))
        assertEquals("y", s.read(Owner(2, null))?.text)
    }

    @Test fun sweepRemovesUnknownBooksAndDiariesKeepsNew() {
        val s = store()
        s.write(Owner(1, null), Pending(1L, "keep new"))
        s.write(Owner(1, 5), Pending(1L, "keep 5"))
        s.write(Owner(1, 6), Pending(1L, "gone diary"))
        s.write(Owner(9, null), Pending(1L, "gone book"))
        val removed = s.sweep(bookIds = setOf(1), diaryIdsByBook = mapOf(1 to setOf(5)))
        assertEquals(2, removed)
        assertEquals("keep new", s.read(Owner(1, null))?.text)
        assertEquals("keep 5", s.read(Owner(1, 5))?.text)
        assertNull(s.read(Owner(1, 6)))
        assertNull(s.read(Owner(9, null)))
    }

    @Test fun corruptFileReadsAsNothing() {
        val s = store()
        val f = s.fileFor(Owner(1, null)).apply { parentFile!!.mkdirs(); writeText("no time line") }
        assertNull(s.read(Owner(1, null)))
        assertTrue(f.exists())
    }
}
