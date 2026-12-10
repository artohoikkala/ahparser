package io.github.artohoikkala.ahparser

/**
 * Terminal parser matching a regular expression pattern and capturing multiple groups.
 *
 * @param T The mapped result type.
 * @property name Optional grammar rule name.
 * @property regex Regular expression pattern string.
 * @property mapper Function mapping captured groups (starting from group 1) to [T].
 */
public open class RegexMultiParser<T>(
    public val name: String?,
    public val regex: String,
    private val ruleDescription: String?,
    public val mapper: (List<String?>) -> T
) : Parser<T>() {

    public constructor(
        name: String?,
        regex: String,
        mapper: (List<String?>) -> T
    ) : this(name, regex, null, mapper)

    private val pattern: Regex = if (regex.startsWith("^")) Regex(regex.removePrefix("^")) else Regex(regex)

    public override fun description(): String? = ruleDescription ?: super.description()

    public override fun doParse(stream: RowStream): T? {
        if (stream.currIndex > stream.rowText.length) return null
        val match = pattern.matchAt(stream.rowText, stream.currIndex) ?: return null

        val groups = if (match.groups.size > 1) {
            (1 until match.groups.size).map { match.groups[it]?.value }
        } else {
            listOf(match.value)
        }

        stream.advance(match.value.length)

        return mapper(groups)
    }

    public override fun grammar(): String = name ?: "/$regex/"

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (name == null) return
        if (!visited.add(this)) return
        if (name !in rules) rules[name] = GrammarRule(name, "/$regex/", description(), category())
    }
}
