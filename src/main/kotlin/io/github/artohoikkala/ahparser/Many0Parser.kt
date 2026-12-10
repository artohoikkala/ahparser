package io.github.artohoikkala.ahparser

/**
 * Matches zero or more occurrences of [child]. Always succeeds, returning a list of results.
 * The final non-matching probe is rolled back via [RowStream.Checkpoint].
 */
public class Many0Parser<E>(private val child: Parser<E>) : Parser<List<E>>() {
    public override fun doParse(stream: RowStream): List<E> {
        return buildList {
            while (!stream.isEmpty) {
                val cp = stream.checkpoint()
                val parsed = child.parse(stream)
                if (parsed == null) {
                    stream.restore(cp)
                    break
                }
                add(parsed)
                if (stream.currIndex == cp.index) break
            }
        }
    }

    public override fun grammar(): String {
        val inner = child.grammar()
        return if (inner.isEmpty()) "" else "$inner*"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        child.gatherRules(rules, visited)
    }
}
