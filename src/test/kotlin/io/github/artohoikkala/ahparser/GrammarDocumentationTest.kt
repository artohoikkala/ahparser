package io.github.artohoikkala.ahparser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private object TestCommandParser : CompositeParser<String>(
    "command",
    "Main command definition.",
    {
        seq(
            plain("key", "GET").describedAs("Query action keyword"),
            plain(" "),
            regex("path", "[a-z0-9/]+").describedAs("Resource path")
        ) { a, _, c -> "$a $c" }
    }
)

private object TestWithoutDescriptions : CompositeParser<String>("plainOnly", {
    plain("ok")
})

class GrammarDocumentationTest {

    @Test
    fun testGrammarRuleToEbnf() {
        val rule = GrammarRule("row", "start end", "Row description")
        assertEquals("row = start end", rule.toEbnf())
    }

    @Test
    fun testGrammarRuleToMarkdown() {
        val rule = GrammarRule("row", "part1 part2", "Full row structure.")
        val md = rule.toMarkdown("ebnf").replace("\r\n", "\n")

        val expected = """
            ### `row`
            Full row structure.

            ```ebnf
            row = part1 part2
            ```
        """.trimIndent().replace("\r\n", "\n")

        assertEquals(expected, md)
    }

    @Test
    fun testSyntaxTreeProducesPureEbnfFormat() {
        val ebnf = TestCommandParser.syntaxTree().replace("\r\n", "\n")
        val expected = """
            command = key ' ' path
            key = 'GET'
            path = /[a-z0-9/]+/
        """.trimIndent().replace("\r\n", "\n") + "\n"

        assertEquals(expected, ebnf)
    }

    @Test
    fun testSyntaxTreeMarkdownContainsHeadersCodeBlocksAndToc() {
        val md = TestCommandParser.syntaxTreeMarkdown(title = "API Grammar", includeToc = true)
            .replace("\r\n", "\n")

        assertTrue(md.startsWith("# API Grammar\n\n"))
        assertTrue(md.contains("## Rules"))
        assertTrue(md.contains("- [`command`](#command): Main command definition."))
        assertTrue(md.contains("- [`key`](#key): Query action keyword"))
        assertTrue(md.contains("- [`path`](#path): Resource path"))

        assertTrue(md.contains("### `command`\nMain command definition.\n\n```ebnf\ncommand = key ' ' path\n```"))
        assertTrue(md.contains("### `key`\nQuery action keyword\n\n```ebnf\nkey = 'GET'\n```"))
        assertTrue(md.contains("### `path`\nResource path\n\n```ebnf\npath = /[a-z0-9/]+/\n```"))
    }

    @Test
    fun testMarkdownWithoutDescriptionsProducesCleanCodeBlock() {
        val md = TestWithoutDescriptions.syntaxTreeMarkdown().replace("\r\n", "\n")

        assertTrue(md.contains("### `plainOnly`\n```ebnf\nplainOnly = 'ok'\n```"))
    }

    @Test
    fun testDescribedAsPreservedAcrossMapChaining() {
        val original = regex("num", "\\d+").describedAs("Decimal number").categorizedAs("Tokens")
        val mapped = original.map { it.toInt() }

        assertEquals("Decimal number", mapped.description())
        assertEquals("Tokens", mapped.category())
    }

    @Test
    fun testCategorizedMarkdownGroupsAndOrdersRules() {
        val leaf = regex("num", "\\d+").describedAs("Number literal.").categorizedAs("Literals")
        val root = object : CompositeParser<String>("expr", "Top expression.", { leaf }) {
            override fun category(): String = "Structure"
        }

        val md = root.syntaxTreeMarkdown(
            title = "Test Grammar",
            includeToc = true,
            categoryOrder = listOf("Structure", "Literals"),
            categoryDescriptions = mapOf("Structure" to "Top-level rules."),
            intro = "Overview paragraph."
        ).replace("\r\n", "\n")

        assertTrue(md.startsWith("# Test Grammar\n\nOverview paragraph.\n\n## Rules"))
        assertTrue(md.contains("### Structure\n\n- [`expr`](#expr): Top expression."))
        assertTrue(md.contains("### Literals\n\n- [`num`](#num): Number literal."))
        assertTrue(md.contains("## Structure\n\nTop-level rules.\n\n### `expr`"))
        assertTrue(md.contains("## Literals\n\n### `num`"))
        assertTrue(md.indexOf("## Structure") < md.indexOf("## Literals"))
    }

    @Test
    fun testSyntaxTreeEbnfNoneOmitsRuleDescriptions() {
        val ebnf = TestCommandParser.syntaxTreeEbnf(comments = EbnfCommentMode.NONE)
        val expected = """
            command = key ' ' path
            key = 'GET'
            path = /[a-z0-9/]+/
        """.trimIndent() + "\n"

        assertEquals(expected, ebnf)
    }

    @Test
    fun testSyntaxTreeEbnfFirstLineUsesFirstNonBlankLineAndSpacing() {
        val parser = object : CompositeParser<String>(
            "entry",
            "\n  First summary line.\nSecond detail line.",
            {
                seq(
                    plain("kw", "SET"),
                    plain(" "),
                    regex("blankDesc", "[a-z]+").describedAs("   \n  "),
                    plain(" "),
                    regex("value", "\\d+").describedAs("Numeric value.")
                ) { kw, _, b, _, v -> "$kw $b $v" }
            }
        ) {}

        val ebnf = parser.syntaxTreeEbnf()
        val expected = """
            (* First summary line. *)
            entry = kw ' ' blankDesc ' ' value
            kw = 'SET'
            blankDesc = /[a-z]+/

            (* Numeric value. *)
            value = /\d+/
        """.trimIndent() + "\n"

        assertEquals(expected, ebnf)
    }

    @Test
    fun testSyntaxTreeEbnfFullPreservesMultiLineDescriptions() {
        val parser = object : CompositeParser<String>(
            "record",
            "Top-level record.\r\n\r\nContains an ID and a name.",
            {
                seq(
                    regex("id", "\\d+").describedAs("Numeric identifier."),
                    plain(":"),
                    regex("name", "[a-z]+")
                ) { id, _, name -> "$id:$name" }
            }
        ) {}

        val ebnf = parser.syntaxTreeEbnf(comments = EbnfCommentMode.FULL)
        val expected = """
            (*
            Top-level record.

            Contains an ID and a name.
            *)
            record = id ':' name

            (* Numeric identifier. *)
            id = /\d+/
            name = /[a-z]+/
        """.trimIndent() + "\n"

        assertEquals(expected, ebnf)
    }

    @Test
    fun testSyntaxTreeEbnfCategorizedWithOrderAndDescriptions() {
        val num = regex("num", "\\d+").describedAs("Number literal.").categorizedAs("Literals")
        val id = regex("id", "[a-z]+").categorizedAs("Literals")
        val expr = object : CompositeParser<String>("expr", "Top expression.", { or(num, id) }) {
            override fun category(): String = "Structure"
        }

        val firstLineEbnf = expr.syntaxTreeEbnf(
            comments = EbnfCommentMode.FIRST_LINE,
            categoryOrder = listOf("Structure", "Literals"),
            categoryDescriptions = mapOf("Structure" to "Top-level rules.")
        )
        val expectedFirstLine = """
            (* === Structure === *)
            (* Top-level rules. *)

            (* Top expression. *)
            expr = ( num | id )

            (* === Literals === *)

            (* Number literal. *)
            num = /\d+/
            id = /[a-z]+/
        """.trimIndent() + "\n"

        assertEquals(expectedFirstLine, firstLineEbnf)

        val noneEbnf = expr.syntaxTreeEbnf(
            comments = EbnfCommentMode.NONE,
            categoryOrder = listOf("Structure", "Literals"),
            categoryDescriptions = mapOf("Structure" to "Top-level rules.")
        )
        val expectedNone = """
            (* === Structure === *)
            (* Top-level rules. *)
            expr = ( num | id )

            (* === Literals === *)
            num = /\d+/
            id = /[a-z]+/
        """.trimIndent() + "\n"

        assertEquals(expectedNone, noneEbnf)
    }

    @Test
    fun testSyntaxTreeEbnfMixedCategorizedAndUncategorizedRules() {
        val leaf = regex("num", "\\d+").describedAs("Number literal.").categorizedAs("Literals")
        val root = object : CompositeParser<String>("expr", "Top expression.", { leaf }) {}

        val ebnf = root.syntaxTreeEbnf(comments = EbnfCommentMode.FIRST_LINE)
        val expected = """
            (* Top expression. *)
            expr = num

            (* === Literals === *)

            (* Number literal. *)
            num = /\d+/
        """.trimIndent() + "\n"

        assertEquals(expected, ebnf)
    }

    @Test
    fun testSyntaxTreeEbnfIntroAndEmptyGrammar() {
        val singleIntro = TestCommandParser.syntaxTreeEbnf(
            intro = "Compact HTTP command grammar.",
            comments = EbnfCommentMode.NONE
        )
        val expectedSingle = """
            (* Compact HTTP command grammar. *)

            command = key ' ' path
            key = 'GET'
            path = /[a-z0-9/]+/
        """.trimIndent() + "\n"
        assertEquals(expectedSingle, singleIntro)

        val multiIntro = TestCommandParser.syntaxTreeEbnf(
            intro = "Line one.\nLine two.",
            comments = EbnfCommentMode.NONE
        )
        val expectedMulti = """
            (*
            Line one.
            Line two.
            *)

            command = key ' ' path
            key = 'GET'
            path = /[a-z0-9/]+/
        """.trimIndent() + "\n"
        assertEquals(expectedMulti, multiIntro)

        val blankIntro = TestCommandParser.syntaxTreeEbnf(
            intro = "   \n  ",
            comments = EbnfCommentMode.NONE
        )
        assertEquals(TestCommandParser.syntaxTreeEbnf(comments = EbnfCommentMode.NONE), blankIntro)

        val emptyParser = plain("ok")
        assertEquals("", emptyParser.syntaxTreeEbnf())
        assertEquals("", emptyParser.syntaxTreeEbnf(intro = "   "))
        assertEquals("(* Empty grammar *)\n", emptyParser.syntaxTreeEbnf(intro = "Empty grammar"))
    }

    @Test
    fun testSyntaxTreeEbnfEscapesClosingCommentDelimiter() {
        val parser = object : CompositeParser<String>(
            "tricky",
            "Matches literal *) safely.",
            { plain("*)") }
        ) {}

        val ebnf = parser.syntaxTreeEbnf(intro = "Intro with *) inside.")
        val expected = """
            (* Intro with * ) inside. *)

            (* Matches literal * ) safely. *)
            tricky = '*)'
        """.trimIndent() + "\n"

        assertEquals(expected, ebnf)
    }
}
