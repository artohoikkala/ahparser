package io.github.artohoikkala.ahparser

/**
 * Matches one or more occurrences of [child]. Fails (returns `null`) if the first occurrence is missing.
 * Failed probes are rolled back via [RowStream.Checkpoint].
 */
public class Many1Parser<E>(private val child: Parser<E>) : Parser<List<E>>() {

    public override fun doParse(stream: RowStream): List<E>? {
        val firstCp = stream.checkpoint()
        val first = child.parse(stream)
        if (first == null) {
            stream.restore(firstCp)
            return null
        }

        return buildList {
            add(first)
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
        return if (inner.isEmpty()) "" else "$inner+"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        child.gatherRules(rules, visited)
    }
}
