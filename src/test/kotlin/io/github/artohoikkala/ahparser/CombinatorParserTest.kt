package io.github.artohoikkala.ahparser

import kotlin.test.Test
import kotlin.test.*

class CombinatorParserTest {

    @Test
    fun testSeqSucceedsWhenAllMatch() {
        val parser = seq(
            plain("foo"),
            plain(" "),
            regex("\\d+") { it.toInt() }
        ) { a, _, c -> Pair(a, c) }

        val stream = RowStream("foo 42 end")
        val result = parser.parse(stream)

        assertEquals(Pair("foo", 42), result)
        assertEquals(" end", stream.currText)
    }

    @Test
    fun testSeqRewindsToBeginningWhenLastElementFails() {
        val parser = seq(
            plain("foo"),
            plain("bar"),
            plain("baz")
        ) { a, b, c -> "$a$b$c" }

        val stream = RowStream("foobarQUX")
        val result = parser.parse(stream)

        // Last "baz" fails -> entire seq fails
        assertNull(result)
        // Stream MUST rewind fully to start (index 0), not remain after "bar"!
        assertEquals("foobarQUX", stream.currText)
        assertEquals(0, stream.currIndex)
    }

    @Test
    fun testSeqWithOptionalElement() {
        val parser = seq(
            plain("start"),
            opt(plain("-optional")),
            plain("-end")
        ) { a, b, c -> Triple(a, b, c) }

        // 1. Optional present
        val s1 = RowStream("start-optional-end")
        val r1 = parser.parse(s1)
        assertEquals(Triple("start", "-optional", "-end"), r1)
        assertEquals("", s1.currText)

        // 2. Optional missing
        val s2 = RowStream("start-end")
        val r2 = parser.parse(s2)
        assertEquals(Triple("start", null, "-end"), r2)
        assertEquals("", s2.currText)

        // 3. End does not match -> rewind to start
        val s3 = RowStream("start-wrong")
        val r3 = parser.parse(s3)
        assertNull(r3)
        assertEquals("start-wrong", s3.currText)
        assertEquals(0, s3.currIndex)
    }

    @Test
    fun testOrSelectsFirstMatchAndRewinds() {
        val parser = or(plain("apple"), plain("pear"))

        val s1 = RowStream("apple juice")
        assertEquals("apple", parser.parse(s1))
        assertEquals(" juice", s1.currText)

        val s2 = RowStream("pear juice")
        assertEquals("pear", parser.parse(s2))
        assertEquals(" juice", s2.currText)

        val s3 = RowStream("banana juice")
        assertNull(parser.parse(s3))
        assertEquals("banana juice", s3.currText)
    }

    @Test
    fun testAnyBacktracksBetweenComplexBranches() {
        // Branch 1 begins matching ("foo"), but fails on ("bar").
        // Branch 2 ("foo" + "baz") succeeds!
        val branch1 = and(plain("foo"), plain("bar")) { a, b -> a + b }
        val branch2 = and(plain("foo"), plain("baz")) { a, b -> a + b }

        val parser = any(branch1, branch2)

        val stream = RowStream("foobaz-end")
        val result = parser.parse(stream)

        assertEquals("foobaz", result)
        assertEquals("-end", stream.currText)
    }

    @Test
    fun testMany0EmptySingleAndMultiple() {
        val parser = many0(plain("a"))

        // Empty match (0 items) -> returns empty list, does not advance stream
        val s0 = RowStream("bc")
        val r0 = parser.parse(s0)
        assertEquals(emptyList(), r0)
        assertEquals("bc", s0.currText)

        // 1 item
        val s1 = RowStream("abc")
        val r1 = parser.parse(s1)
        assertEquals(listOf("a"), r1)
        assertEquals("bc", s1.currText)

        // 3 items
        val s3 = RowStream("aaabc")
        val r3 = parser.parse(s3)
        assertEquals(listOf("a", "a", "a"), r3)
        assertEquals("bc", s3.currText)
    }

    @Test
    fun testMany1RequiresAtLeastOne() {
        val parser = many1(plain("x"))

        // 0 items -> fails (returns null), stream untouched
        val s0 = RowStream("abc")
        val r0 = parser.parse(s0)
        assertNull(r0)
        assertEquals("abc", s0.currText)

        // 1 item
        val s1 = RowStream("xabc")
        val r1 = parser.parse(s1)
        assertEquals(listOf("x"), r1)
        assertEquals("abc", s1.currText)

        // 3 items
        val s3 = RowStream("xxxabc")
        val r3 = parser.parse(s3)
        assertEquals(listOf("x", "x", "x"), r3)
        assertEquals("abc", s3.currText)
    }

    @Test
    fun testOptMatchingAndNonMatching() {
        val parser = opt(plain("optional"))

        val s1 = RowStream("optional thing")
        val r1 = parser.parse(s1)
        assertEquals("optional", r1)
        assertEquals(" thing", s1.currText)

        val s2 = RowStream("other thing")
        val r2 = parser.parse(s2)
        assertNull(r2)
        assertEquals("other thing", s2.currText)
    }

    @Test
    fun testSeqSevenElements() {
        val parser = seq(
            plain("1"), plain("2"), plain("3"),
            plain("4"), plain("5"), plain("6"), plain("7")
        ) { a, b, c, d, e, f, g -> "$a$b$c$d$e$f$g" }

        val stream = RowStream("1234567end")
        assertEquals("1234567", parser.parse(stream))
        assertEquals("end", stream.currText)
    }

    @Test
    fun testEscapeRegex() {
        val special = "[a+b]*(c?d)^e\$f.g|h{i}\\j"
        val escaped = escapeRegex(special)
        assertEquals("\\[a\\+b\\]\\*\\(c\\?d\\)\\^e\\\$f\\.g\\|h\\{i\\}\\\\j", escaped)
    }

    @Test
    fun testSeqExecutesChildLifecycleHooks() {
        val events = mutableListOf<String>()
        val hooked = object : PlainParser<String>(null, "ab", { it }) {
            override fun preParse(stream: RowStream) {
                events.add("pre")
                stream.ctx.rowType = "s"
            }

            override fun validate(stream: RowStream, result: String) {
                events.add("validate:$result")
                stream.ctx.context = "ctx-$result"
            }

            override fun postParse(stream: RowStream, result: String?) {
                events.add("post:$result")
            }
        }
        val parser = and(hooked, plain("cd")) { a, b -> "$a+$b" }
        val stream = RowStream("abcd")

        assertEquals("ab+cd", parser.parse(stream))
        assertEquals(listOf("pre", "validate:ab", "post:ab"), events)
        assertEquals("s", stream.ctx.rowType)
        assertEquals("ctx-ab", stream.ctx.context)
    }

    @Test
    fun testSeqRestoresContextAndIssuesOnBacktrack() {
        val mutating = object : PlainParser<String>(null, "foo", { it }) {
            override fun preParse(stream: RowStream) {
                stream.ctx.rowType = "mutated"
            }

            override fun validate(stream: RowStream, result: String) {
                stream.ctx.context = "doc:1"
                stream.warning("transient warning")
            }
        }

        // 1. Required element fails -> full backtrack restores initial ctx and issues
        val failingSeq = and(mutating, plain("bar")) { a, b -> a + b }
        val initialCtx = ParseContext(1, "init", "none")
        val s1 = RowStream("foobaz", initialCtx)
        s1.warning("existing")

        assertNull(failingSeq.parse(s1))
        assertEquals(0, s1.currIndex)
        assertEquals("foobaz", s1.currText)
        assertEquals("init", s1.ctx.rowType)
        assertEquals("none", s1.ctx.context)
        assertEquals(listOf("existing"), s1.issues.map { it.message })

        // 2. Optional element fails -> restores state only back to before optional
        val optSeq = seq(
            plain("start"),
            opt(and(mutating, plain("bar")) { a, b -> a + b }),
            plain("foobaz"),
        ) { a, optPart, c -> Triple(a, optPart, c) }
        val s2 = RowStream("startfoobaz", ParseContext(2, "orig", "ctx0"))

        assertEquals(Triple("start", null, "foobaz"), optSeq.parse(s2))
        assertEquals("", s2.currText)
        assertEquals("orig", s2.ctx.rowType)
        assertEquals("ctx0", s2.ctx.context)
        assertTrue(s2.issues.isEmpty())
    }

    @Test
    fun testSeqWithTrailingEmptyMatchers() {
        val eolParser = and(plain("head"), regex("\\s*$")) { head, tail -> "$head|$tail" }
        val s1 = RowStream("head")
        assertEquals("head|", eolParser.parse(s1))
        assertEquals("", s1.currText)

        val many0Parser = and(plain("head"), many0(plain("a"))) { head, list -> head to list }
        val s2 = RowStream("head")
        assertEquals("head" to emptyList<String>(), many0Parser.parse(s2))
        assertEquals("", s2.currText)
    }
}
