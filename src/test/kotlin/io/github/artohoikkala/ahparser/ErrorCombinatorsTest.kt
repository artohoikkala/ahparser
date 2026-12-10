package io.github.artohoikkala.ahparser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ErrorCombinatorsTest {

    private fun warningThenFail(prefix: String, warningMsg: String): Parser<String> =
        object : Parser<String>() {
            override fun doParse(stream: RowStream): String? {
                if (!stream.currText.startsWith(prefix)) return null
                stream.skip(prefix.length)
                stream.ctx.rowType = "dirty"
                stream.warning(warningMsg)
                return null
            }

            override fun grammar(): String = "'$prefix'"
        }

    @Test
    fun testChoiceParserRollsBackIssuesAndCursorOnFailedBranch() {
        val parser = or(
            warningThenFail("foo", "ghost warning"),
            plain("foobar"),
        )
        val stream = RowStream("foobar", ParseContext(1, "orig", "ctx"))

        assertEquals("foobar", parser.parse(stream))
        assertEquals("", stream.currText)
        assertEquals("orig", stream.ctx.rowType)
        assertTrue(stream.issues.isEmpty(), "Failed branch must not leak issues: ${stream.issues}")
    }

    @Test
    fun testMany0Many1AndOptRollBackTransientIssuesOnFailedProbe() {
        val item = or(
            plain("a"),
            warningThenFail("b", "transient probe warning"),
        )

        val s0 = RowStream("aab", ParseContext(1, "orig", "ctx"))
        assertEquals(listOf("a", "a"), many0(item).parse(s0))
        assertEquals("b", s0.currText)
        assertEquals("orig", s0.ctx.rowType)
        assertTrue(s0.issues.isEmpty())

        val s1 = RowStream("aab", ParseContext(1, "orig", "ctx"))
        assertEquals(listOf("a", "a"), many1(item).parse(s1))
        assertEquals("b", s1.currText)
        assertTrue(s1.issues.isEmpty())

        val s1Fail = RowStream("b", ParseContext(1, "orig", "ctx"))
        assertNull(many1(item).parse(s1Fail))
        assertEquals("b", s1Fail.currText)
        assertEquals("orig", s1Fail.ctx.rowType)
        assertTrue(s1Fail.issues.isEmpty())

        val sOpt = RowStream("b", ParseContext(1, "orig", "ctx"))
        assertNull(opt(warningThenFail("b", "opt ghost")).parse(sOpt))
        assertEquals("b", sOpt.currText)
        assertEquals("orig", sOpt.ctx.rowType)
        assertTrue(sOpt.issues.isEmpty())
    }

    @Test
    fun testExpectCommitsWithoutBacktrackingPriorElementsInSeq() {
        val block = seq(
            plain("<"),
            lineEnd(),
            many0(and(plain("+"), regex("[^\r\n]+"), ) { _, body -> body }.let { p ->
                and(p, lineEnd()) { body, _ -> body }
            }),
            expect(and(plain(">"), lineEnd()) { _, _ -> Unit }, "Missing closing '>'", rowType = ">"),
        ) { _, _, notes, _ -> notes }

        // Missing '>' at EOF: notes are preserved AND error is kept (not rewound by SeqParser!)
        val sMissing = RowStream("<\n+note1\n+note2", ParseContext(10, "b", "ref"))
        val notes = block.parse(sMissing)

        assertEquals(listOf("note1", "note2"), notes)
        assertEquals("", sMissing.currText)
        val err = assertIs<ParseError>(sMissing.issues.single())
        assertEquals(12, err.rowNumber)
        assertEquals(">", err.rowType)
        assertEquals("ref", err.context)
        assertEquals("Missing closing '>'", err.message)

        // Present '>': succeeds cleanly with no errors
        val sOk = RowStream("<\n+note1\n>\n", ParseContext(10, "b", "ref"))
        assertEquals(listOf("note1"), block.parse(sOk))
        assertTrue(sOk.issues.isEmpty())
    }

    @Test
    fun testExpectRollsBackPartialDelegateWarningsBeforeRecordingError() {
        val parser = expectOrNull(
            warningThenFail("xx", "partial delegate warning"),
            "Expected token",
            rowType = "tok",
        )
        val stream = RowStream("xx", ParseContext(3, "init", "c"))
        val res = parser.parse(stream)

        assertEquals(Recovered<String>(null, failed = true), res)
        assertFalse(res!!.isSuccess)
        assertEquals(0, stream.currIndex)
        val err = assertIs<ParseError>(stream.issues.single())
        assertEquals("Expected token", err.message)
        assertEquals("tok", err.rowType)
        assertEquals(3, err.rowNumber)
    }

    @Test
    fun testExpectBoundaryReportsTrailingTextAtExactLineAndAdvancesPastBoundary() {
        val lineParser = and(
            regex("[a-z]+"),
            expectBoundary(lineEnd()) { s, trailing ->
                s.error("Unexpected trailing text", currText = trailing)
            },
        ) { word, _ -> word }

        val input = "alpha\nbeta trailing }\r\ngamma extra"
        val stream = RowStream(input, ParseContext(1, "w", "doc"))

        assertEquals("alpha", lineParser.parse(stream))
        assertEquals(2, stream.ctx.rowNumber)
        assertTrue(stream.issues.isEmpty())

        assertEquals("beta", lineParser.parse(stream))
        assertEquals(3, stream.ctx.rowNumber)
        assertEquals(1, stream.issues.size)
        val err1 = assertIs<ParseError>(stream.issues[0])
        assertEquals(2, err1.rowNumber)
        assertEquals("w", err1.rowType)
        assertEquals("doc", err1.context)
        assertEquals("Unexpected trailing text", err1.message)
        assertEquals(" trailing }", err1.currText)

        assertEquals("gamma", lineParser.parse(stream))
        assertTrue(stream.isEmpty)
        assertEquals(2, stream.issues.size)
        val err2 = assertIs<ParseError>(stream.issues[1])
        assertEquals(3, err2.rowNumber)
        assertEquals(" extra", err2.currText)
    }

    @Test
    fun testRecoverCatchesParseErrorSkipsLineAndAllowsSeqToContinue() {
        val strictLine = object : Parser<String>() {
            override fun doParse(stream: RowStream): String? {
                if (!stream.currText.startsWith("L:")) return null
                stream.skip(2)
                val body = stream.currentLineRemaining
                if (body == "BAD") {
                    throw ParseError(stream.ctx.rowNumber, "L", stream.ctx.context, "Invalid body", body)
                }
                stream.skipLine()
                return body
            }

            override fun grammar(): String = "line"
        }

        val block = seq(
            opt(recover(strictLine)),
            opt(recover(strictLine)),
            opt(recover(strictLine)),
        ) { a, b, c -> listOfNotNull(a?.value, b?.value, c?.value) }

        val stream = RowStream("L:one\nL:BAD\nL:three", ParseContext(1, "L", "blk"))
        val result = block.parse(stream)

        // Line 2 threw ParseError -> recorded and skipped; line 3 still parsed!
        assertEquals(listOf("one", "three"), result)
        assertTrue(stream.isEmpty)
        val err = assertIs<ParseError>(stream.issues.single())
        assertEquals(2, err.rowNumber)
        assertEquals("Invalid body", err.message)
        assertEquals("BAD", err.currText)

        // Non-matching line (returns null without throwing) -> normal optional skip with no error
        val sOpt = RowStream("OTHER", ParseContext(1, "L", "blk"))
        assertNull(recover(strictLine).parse(sOpt))
        assertEquals("OTHER", sOpt.currText)
        assertTrue(sOpt.issues.isEmpty())
    }

    @Test
    fun testDiagnosticConsumesErroneousConstructReportsAtStartLineAndIsHiddenFromEbnf() {
        val wrongOrderLine = and(regex("s [^\r\n]+"), lineEnd()) { line, _ -> line }
        val diag = diagnostic(wrongOrderLine) { s, matched ->
            s.error("Out-of-order line", rowType = "s", currText = matched)
        }

        val stream = RowStream("s bad line\nnext", ParseContext(7, "a", "ctx"))
        assertEquals(Unit, diag.parse(stream))
        // Cursor advanced to next line (row 8), while error was reported on row 7 with context "ctx"
        assertEquals("next", stream.currText)
        assertEquals(8, stream.ctx.rowNumber)

        val err = assertIs<ParseError>(stream.issues.single())
        assertEquals(7, err.rowNumber)
        assertEquals("s", err.rowType)
        assertEquals("ctx", err.context)
        assertEquals("Out-of-order line", err.message)
        assertEquals("s bad line", err.currText)
    }

    @Test
    fun testEbnfTransparencyAndDiagnosticHiding() {
        val header = plain("header", "HEAD").describedAs("Header marker.")
        val close = plain("close", "END").describedAs("Closing marker.")
        val badToken = regex("bad_hidden", "BAD[^\r\n]*").describedAs("Should never appear in EBNF.")

        val root = object : CompositeParser<String>(
            "block",
            "Block structure.",
            {
                seq(
                    recover(header),
                    expectBoundary(lineEnd()) { _, _ -> },
                    many0(
                        any(
                            plain("item", "ITEM").describedAs("Valid item."),
                            diagnostic(badToken) { s, _ -> s.error("Bad token") },
                        )
                    ),
                    many0(diagnostic(badToken) { s, _ -> s.error("Trailing bad token") }),
                    expect(close, "Missing END") { "END" },
                ) { h, _, items, _, c -> "${h.value}:${items.size}:$c" }
            },
        ) {}

        val ebnf = root.syntaxTree().replace("\r\n", "\n")
        val expected = """
            block = header item* close
            header = 'HEAD'
            item = 'ITEM'
            close = 'END'
        """.trimIndent().replace("\r\n", "\n") + "\n"

        assertEquals(expected, ebnf)
        assertFalse(ebnf.contains("bad_hidden"))
        assertEquals(listOf("block", "header", "item", "close"), root.grammarRules().map { it.name })

        val md = root.syntaxTreeMarkdown(title = "Block Grammar", includeToc = true)
        assertFalse(md.contains("bad_hidden"))
        assertTrue(md.contains("block = header item* close"))
    }

    @Test
    fun testSeqEightNineAndTenOverloads() {
        val p8 = seq(
            plain("1"), plain("2"), plain("3"), plain("4"),
            plain("5"), plain("6"), plain("7"), plain("8"),
        ) { a, b, c, d, e, f, g, h -> "$a$b$c$d$e$f$g$h" }
        assertEquals("12345678", p8.parse(RowStream("12345678")))

        val p9 = seq(
            plain("1"), plain("2"), plain("3"), plain("4"), plain("5"),
            plain("6"), plain("7"), plain("8"), plain("9"),
        ) { a, b, c, d, e, f, g, h, i -> "$a$b$c$d$e$f$g$h$i" }
        assertEquals("123456789", p9.parse(RowStream("123456789")))

        val p10 = seq(
            plain("1"), plain("2"), plain("3"), plain("4"), plain("5"),
            plain("6"), plain("7"), plain("8"), plain("9"), plain("0"),
        ) { a, b, c, d, e, f, g, h, i, j -> "$a$b$c$d$e$f$g$h$i$j" }
        assertEquals("1234567890", p10.parse(RowStream("1234567890")))
    }
}
