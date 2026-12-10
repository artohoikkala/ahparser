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
}
