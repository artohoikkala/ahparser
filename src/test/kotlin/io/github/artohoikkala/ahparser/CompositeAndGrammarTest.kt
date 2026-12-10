package io.github.artohoikkala.ahparser

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.*

// Recursive expression AST nodes: Expr = '(' Expr ')' | word
private sealed interface ExprNode {
    data class Word(val value: String) : ExprNode
    data class Parens(val inner: ExprNode) : ExprNode
}

private object ExprParser : CompositeParser<ExprNode>("expr", {
    or(
        seq(plain("("), ExprParser, plain(")")) { _, inner, _ ->
            ExprNode.Parens(inner)
        },
        regex("[a-z]+").map { ExprNode.Word(it) }
    )
})

private object RecursiveParser : CompositeParser<String>("recursion", {
    or(
        and(plain("("), RecursiveParser) { a, b -> a + b },
        plain("end")
    )
})

class CompositeAndGrammarTest {

    @Test
    fun testMapTransformation() {
        val parser = regex("\\d+").map { it.toInt() * 2 }
        val stream = RowStream("21 remaining")

        val result = parser.parse(stream)

        assertEquals(42, result)
        assertEquals(" remaining", stream.currText)
    }

    @Test
    fun testCompositeParserAndRecursiveGrammar() {
        // 1. Plain word
        val s1 = RowStream("fish")
        assertEquals(ExprNode.Word("fish"), ExprParser.parse(s1))

        // 2. Single parens
        val s2 = RowStream("(fish)")
        assertEquals(ExprNode.Parens(ExprNode.Word("fish")), ExprParser.parse(s2))

        // 3. Nested parens
        val s3 = RowStream("(((fish)))")
        assertEquals(
            ExprNode.Parens(ExprNode.Parens(ExprNode.Parens(ExprNode.Word("fish")))),
            ExprParser.parse(s3)
        )

        // 4. Unmatched parens fails
        val sFail = RowStream("((fish)")
        assertNull(ExprParser.parse(sFail))
    }

    @Test
    fun testSyntaxTreeProducesEbnfWithoutInfiniteLoop() {
        val ebnf = RecursiveParser.syntaxTree()

        assertTrue(ebnf.contains("recursion = "))
        assertTrue(ebnf.contains("'('"))
        assertTrue(ebnf.contains("'end'"))
    }

    @Test
    fun testConcurrentFirstParseInitializesRuleOnce() {
        val initCount = AtomicInteger(0)
        val parser = object : CompositeParser<String>("concurrent", {
            initCount.incrementAndGet()
            or(plain("alpha"), plain("beta"))
        }) {}
        val threads = 16
        val ready = CountDownLatch(threads)
        val go = CountDownLatch(1)
        val errors = ConcurrentLinkedQueue<Throwable>()
        val results = arrayOfNulls<String>(threads)
        val workers = List(threads) { i ->
            Thread {
                ready.countDown()
                go.await()
                try {
                    results[i] = parser.parse(RowStream(if (i % 2 == 0) "alpha" else "beta"))
                } catch (t: Throwable) {
                    errors.add(t)
                }
            }.apply { start() }
        }
        ready.await()
        go.countDown()
        workers.forEach { it.join() }

        assertTrue(errors.isEmpty(), errors.toString())
        assertEquals(1, initCount.get())
        for (i in 0 until threads) {
            assertEquals(if (i % 2 == 0) "alpha" else "beta", results[i])
        }
    }
}
