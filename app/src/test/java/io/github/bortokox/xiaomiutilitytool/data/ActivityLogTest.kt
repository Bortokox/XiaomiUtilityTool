package io.github.bortokox.xiaomiutilitytool.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ActivityLogTest {
    private fun tempFile(): File = File(Files.createTempDirectory("log").toFile(), "activity.jsonl")

    private fun entry(pkg: String, ok: Boolean = true, undo: Undo? = Undo.of(Undo.APP_RESTORE, "pkg" to pkg)) =
        LogEntry(0, 1_700_000_000_000, pkg, "Remove", ok, "Success", undo)

    @Test
    fun entriesSurviveReloadWithUndoArguments() {
        val f = tempFile()
        val a = ActivityStore(f)
        a.add(entry("com.miui.analytics"))
        a.add(entry("com.android.browser", undo = Undo.of(Undo.POWER, "pkg" to "x.y", "option" to "AUTOSTART", "enable" to false)))
        val b = ActivityStore(f).entries()
        assertEquals(2, b.size)
        assertEquals(listOf(1L, 2L), b.map { it.id })
        assertEquals(Undo.POWER, b[1].undo?.kind)
        assertEquals("false", b[1].undo?.get("enable"))
        assertTrue(b[0].canUndo)
    }

    @Test
    fun markUndoneIsPersistedAndBlocksSecondUndo() {
        val f = tempFile()
        val s = ActivityStore(f)
        val e = s.add(entry("com.miui.analytics"))
        s.markUndone(e.id)
        val reloaded = ActivityStore(f).entries().single()
        assertTrue(reloaded.undone)
        assertFalse(reloaded.canUndo)
    }

    @Test
    fun capKeepsNewestEntries() {
        val f = tempFile()
        val s = ActivityStore(f, max = 5)
        repeat(8) { s.add(entry("a.b$it")) }
        val l = ActivityStore(f, max = 5).entries()
        assertEquals(5, l.size)
        assertEquals("a.b7", l.last().pkg)
        assertEquals("a.b3", l.first().pkg)
    }

    @Test
    fun failedEntriesCannotBeUndoneAndBrokenLinesAreSkipped() {
        val f = tempFile()
        val s = ActivityStore(f)
        s.add(entry("a.b", ok = false, undo = null))
        f.appendText("not json\n")
        val l = ActivityStore(f).entries()
        assertEquals(1, l.size)
        assertNull(l[0].undo)
        assertFalse(l[0].canUndo)
        s.clear()
        assertTrue(ActivityStore(f).entries().isEmpty())
    }
}
