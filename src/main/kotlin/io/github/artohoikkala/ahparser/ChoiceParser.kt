package io.github.artohoikkala.ahparser

/**
 * Tries each parser in [choices] sequentially, returning the result of the first successful match.
 * Failed branches are rolled back via [RowStream.Checkpoint] so transient warnings or partial
 * consumption do not leak into subsequent branches.
 */
public class ChoiceParser<R>(private val choices: List<Parser<R>>) : Parser<R>() {

    public override fun doParse(stream: RowStream): R? {
        for (parser in choices) {
            val cp = stream.checkpoint()
            val parsed = parser.parse(stream)
            if (parsed != null) return parsed
            stream.restore(cp)
        }
        return null
    }

    public override fun grammar(): String {
        val visible = choices.map { it.grammar() }.filter { it.isNotEmpty() }
        return when (visible.size) {
            0 -> ""
            1 -> visible[0]
            else -> visible.joinToString(separator = " | ", prefix = "( ", postfix = " )")
        }
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (!visited.add(this)) return
        for (p in choices) {
            p.gatherRules(rules, visited)
        }
    }
}
