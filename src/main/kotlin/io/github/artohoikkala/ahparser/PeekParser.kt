package io.github.artohoikkala.ahparser

/**
 * Positive lookahead parser that matches [parser] without consuming any characters from the stream.
 */
public class PeekParser<R>(private val parser: Parser<R>) : Parser<R>() {

    public override fun doParse(stream: RowStream): R? {
        val cp = stream.checkpoint()
        val result = parser.parse(stream)
        stream.restore(cp)
        return result
    }

    public override fun grammar(): String {
        val inner = parser.grammar()
        return if (inner.isEmpty()) "" else "peek($inner)"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        parser.gatherRules(rules, visited)
    }
}

/**
 * Negative lookahead parser that succeeds with [Unit] when [parser] does not match at the current
 * position, without consuming any characters from the stream.
 */
public class NotPeekParser(private val parser: Parser<*>) : Parser<Unit>() {

    public override fun doParse(stream: RowStream): Unit? {
        val cp = stream.checkpoint()
        val matched = parser.parse(stream) != null
        stream.restore(cp)
        return if (matched) null else Unit
    }

    public override fun grammar(): String {
        val inner = parser.grammar()
        return if (inner.isEmpty()) "" else "notPeek($inner)"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        parser.gatherRules(rules, visited)
    }
}
