package io.github.artohoikkala.ahparser

/**
 * Executes a sequence of parsers in order.
 * If any required parser fails, the stream index, [ParseContext], and accumulated [RowStream.issues]
 * are restored to their initial state via [RowStream.Checkpoint].
 */
public class SeqParser<R>(
    public val parsers: List<Parser<*>>,
    private val mapper: (List<Any?>) -> R
) : Parser<R>() {

    public override fun doParse(stream: RowStream): R? {
        val start = stream.checkpoint()
        val results = ArrayList<Any?>(parsers.size)

        for (p in parsers) {
            val beforeParser = stream.checkpoint()
            val r = p.parse(stream)

            if (r == null) {
                if (p.isRequired) {
                    stream.restore(start)
                    return null
                }
                stream.restore(beforeParser)
            }
            results.add(r)
        }

        return mapper(results)
    }

    public override fun grammar(): String = parsers
        .map { it.grammar() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        for (p in parsers) {
            p.gatherRules(rules, visited)
        }
    }
}
