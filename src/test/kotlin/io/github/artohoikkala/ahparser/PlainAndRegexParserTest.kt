package io.github.artohoikkala.ahparser

import kotlin.test.Test
import kotlin.test.*

class PlainAndRegexParserTest {

    @Test
    fun testPlainMatchesAndConsumes() {
        val parser = plain("abc")
        val stream = RowStream("abcdef")

        val result = parser.parse(stream)

        assertEquals("abc", result)
        assertEquals("def", stream.currText)
        assertEquals(3, stream.currIndex)
    }

    @Test
    fun testPlainDoesNotMatchAndDoesNotAdvanceStream() {
        val parser = plain("xyz")
        val stream = RowStream("abcdef")

        val result = parser.parse(stream)

        assertNull(result)
        assertEquals("abcdef", stream.currText)
        assertEquals(0, stream.currIndex)
    }

    @Test
    fun testPlainWithMapper() {
        val parser = plain("123") { it.toInt() }
        val stream = RowStream("12345")

        val result = parser.parse(stream)

        assertEquals(123, result)
        assertEquals("45", stream.currText)
    }

    @Test
    fun testPlainWithLookahead() {
        // Matches 'val', only if followed by whitespace (lookahead does not consume whitespace)
        val parser = PlainParser("val_keyword", "val", "(?=\\s)") { it }

        val streamSuccess = RowStream("val x = 1")
        val resSuccess = parser.parse(streamSuccess)
        assertEquals("val", resSuccess)
        assertEquals(" x = 1", streamSuccess.currText) // Whitespace is preserved!

        val streamFail = RowStream("value = 1")
        val resFail = parser.parse(streamFail)
        assertNull(resFail)
        assertEquals("value = 1", streamFail.currText)
    }

    @Test
    fun testPlainWithNonZeroWidthLookaheadDoesNotConsumeLookahead() {
        val kwParser = PlainParser("val_keyword", "val", "\\s") { it }
        val s1 = RowStream("val x = 1")
        assertEquals("val", kwParser.parse(s1))
        assertEquals(" x = 1", s1.currText)
        assertEquals(3, s1.currIndex)

        val keyParser = PlainParser("key", "foo", ":") { it }
        val s2 = RowStream("foo:bar")
        assertEquals("foo", keyParser.parse(s2))
        assertEquals(":bar", s2.currText)
        assertEquals(3, s2.currIndex)

        val sFail = RowStream("foobar")
        assertNull(keyParser.parse(sFail))
        assertEquals("foobar", sFail.currText)
        assertEquals(0, sFail.currIndex)
    }

    @Test
    fun testRegexWithAndWithoutCaptureGroup() {
        // Without capture group (returns group 0)
        val numParser = regex("\\d+")
        val stream1 = RowStream("1234abc")
        val res1 = numParser.parse(stream1)
        assertEquals("1234", res1)
        assertEquals("abc", stream1.currText)

        // With capture group (returns group 1)
        val taggedParser = regex("@([A-Za-z]+)")
        val stream2 = RowStream("@Paul and others")
        val res2 = taggedParser.parse(stream2)
        assertEquals("Paul", res2)
        assertEquals(" and others", stream2.currText)
    }

    @Test
    fun testRegexMultiWithMultipleCaptureGroups() {
        // Captures reference e.g. "Sec 1:1"
        val refParser = RegexMultiParser<Triple<String?, Int?, Int?>>(
            "reference",
            "([A-Za-z0-9]+)\\s+(\\d+):(\\d+)"
        ) { groups ->
            Triple(groups[0], groups[1]?.toIntOrNull(), groups[2]?.toIntOrNull())
        }
        val stream = RowStream("Sec 1:1 text")

        val result = refParser.parse(stream)

        assertEquals(Triple("Sec", 1, 1), result)
        assertEquals(" text", stream.currText)
    }

    @Test
    fun testPeekDoesNotAdvanceStream() {
        val peekP = peek(plain("abc"))
        val stream = RowStream("abcdef")

        val result = peekP.parse(stream)

        assertEquals("abc", result)
        // Stream stays at exact initial position
        assertEquals("abcdef", stream.currText)
        assertEquals(0, stream.currIndex)

        // Following parser can now parse from that exact position
        val actual = plain("abc").parse(stream)
        assertEquals("abc", actual)
        assertEquals("def", stream.currText)
    }

    @Test
    fun testPeekFailsWithoutAdvancingStream() {
        val peekP = peek(plain("xyz"))
        val stream = RowStream("abcdef")

        val result = peekP.parse(stream)

        assertNull(result)
        assertEquals("abcdef", stream.currText)
        assertEquals(0, stream.currIndex)
    }
}
