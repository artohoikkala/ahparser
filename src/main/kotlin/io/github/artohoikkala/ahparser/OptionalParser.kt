package io.github.artohoikkala.ahparser

/**
 * Parses an optional element, returning `null` if parsing fails without failing the enclosing sequence.
 * Failed attempts are rolled back via [RowStream.Checkpoint].
 */
public class OptionalParser<T>(private val delegate: Parser<T>) : Parser<T>() {
    public override val isRequired: Boolean = false

    public override fun doParse(stream: RowStream): T? {
        val cp = stream.checkpoint()
        val result = delegate.parse(stream)
        if (result == null) {
            stream.restore(cp)
        }
        return result
    }

    public override fun grammar(): String {
        val inner = delegate.grammar()
        return if (inner.isEmpty()) "" else "$inner?"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        delegate.gatherRules(rules, visited)
    }
}
