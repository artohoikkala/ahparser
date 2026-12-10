package io.github.artohoikkala.ahparser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RowStreamTest {

    @Test
    fun testInitialStateAndTransitions() {
        val stream = RowStream("abcdef")

        assertEquals("abcdef", stream.rowText)
        assertEquals("abcdef", stream.currText)
        assertEquals(0, stream.currIndex)
        assertFalse(stream.isEmpty)

        val skipped = stream.skip(2)
        assertEquals("ab", skipped)
        assertEquals("cdef", stream.currText)
        assertEquals(2, stream.currIndex)
        assertFalse(stream.isEmpty)

        val remaining = stream.skipAll()
        assertEquals("cdef", remaining)
        assertEquals("", stream.currText)
        assertEquals(6, stream.currIndex)
        assertTrue(stream.isEmpty)
    }

    @Test
    fun testSetIndexRewindAndSeek() {
        val stream = RowStream("hello world")
        stream.skip(6)
        assertEquals("world", stream.currText)
        assertEquals(6, stream.currIndex)

        // Rewind to beginning
        stream.setIndex(0)
        assertEquals("hello world", stream.currText)
        assertEquals(0, stream.currIndex)

        // Seek forward
        stream.setIndex(3)
        assertEquals("lo world", stream.currText)
        assertEquals(3, stream.currIndex)
    }

    @Test
    fun testWarningAndContextRecording() {
        val ctx = ParseContext(12, "a", "doc:1")
        val stream = RowStream("bad text", ctx)

        stream.warning("Something went wrong")

        assertEquals(1, stream.issues.size)
        val issue = assertIs<ParseWarning>(stream.issues[0])
        assertEquals(12, issue.rowNumber)
        assertEquals("a", issue.rowType)
        assertEquals("doc:1", issue.context)
        assertEquals("Something went wrong", issue.message)
        assertEquals("bad text", issue.currText)
    }

    @Test
    fun testMultiLineRowNumberTrackingWithLfAndCrlf() {
        val stream = RowStream("first\nsecond\r\nthird", ParseContext(10, "t", "blk"))

        assertEquals(10, stream.ctx.rowNumber)
        assertEquals("", stream.currentLinePrefix)
        assertEquals("first", stream.currentLineRemaining)
        assertEquals("first", stream.currentLineText)
        assertFalse(stream.atLineEnd)

        stream.skip(3) // "fir"
        assertEquals(10, stream.ctx.rowNumber)
        assertEquals("fir", stream.currentLinePrefix)
        assertEquals("st", stream.currentLineRemaining)
        assertEquals("first", stream.currentLineText)

        stream.skip(2) // "st" -> now at "\n"
        assertEquals(10, stream.ctx.rowNumber)
        assertTrue(stream.atLineEnd)

        stream.skip(1) // "\n" -> line 11
        assertEquals(11, stream.ctx.rowNumber)
        assertEquals("", stream.currentLinePrefix)
        assertEquals("second", stream.currentLineRemaining)
        assertEquals("second", stream.currentLineText)

        val skippedLine = stream.skipLine() // consumes "second\r\n" -> line 12
        assertEquals("second", skippedLine)
        assertEquals(12, stream.ctx.rowNumber)
        assertEquals("third", stream.currentLineRemaining)

        // Rewind back to line 11 ("second" start is index 6)
        stream.setIndex(6)
        assertEquals(11, stream.ctx.rowNumber)
        assertEquals("second", stream.currentLineRemaining)

        // Rewind to start -> line 10
        stream.setIndex(0)
        assertEquals(10, stream.ctx.rowNumber)
        assertEquals("first", stream.currentLineRemaining)

        // Seek directly to line 12 ("third" start is index 14)
        stream.setIndex(14)
        assertEquals(12, stream.ctx.rowNumber)
        assertEquals("third", stream.currentLineRemaining)
    }

    @Test
    fun testUnspecifiedRowNumberRemainsUnchangedAcrossNewlines() {
        val stream = RowStream("a\nb\nc") // default rowNumber == -1
        assertEquals(-1, stream.ctx.rowNumber)

        stream.skipLine()
        assertEquals(-1, stream.ctx.rowNumber)
        stream.setIndex(0)
        assertEquals(-1, stream.ctx.rowNumber)
    }

    @Test
    fun testErrorAndWarningUseCurrentLineRemainingOnly() {
        val stream = RowStream("ok line\nbad tail\nnext line", ParseContext(5, "x", "ctx"))
        stream.skipLine() // line 6
        stream.skip(4)    // "bad "

        stream.error("Unexpected tail")
        stream.warning("Minor note", rowType = "w")

        assertEquals(2, stream.issues.size)
        val err = assertIs<ParseError>(stream.issues[0])
        assertEquals(6, err.rowNumber)
        assertEquals("x", err.rowType)
        assertEquals("ctx", err.context)
        assertEquals("Unexpected tail", err.message)
        assertEquals("tail", err.currText)

        val warn = assertIs<ParseWarning>(stream.issues[1])
        assertEquals(6, warn.rowNumber)
        assertEquals("w", warn.rowType)
        assertEquals("tail", warn.currText)
    }

    @Test
    fun testCheckpointAndRestoreRewindsIndexContextRowNumberAndIssues() {
        val stream = RowStream("line1\nline2\nline3", ParseContext(1, "init", "c0"))
        stream.warning("keep")

        val cp = stream.checkpoint()
        stream.skipLine()
        stream.ctx.rowType = "mutated"
        stream.ctx.context = "c1"
        stream.error("discard error")
        stream.warning("discard warning")

        assertEquals(2, stream.ctx.rowNumber)
        assertEquals(3, stream.issues.size)

        stream.restore(cp)

        assertEquals(0, stream.currIndex)
        assertEquals(1, stream.ctx.rowNumber)
        assertEquals("init", stream.ctx.rowType)
        assertEquals("c0", stream.ctx.context)
        assertEquals(listOf("keep"), stream.issues.map { it.message })
    }
}
