package io.github.artohoikkala.ahparser

/**
 * Terminal parser matching a regular expression pattern at the current stream position.
 *
 * @param T The mapped result type.
 * @property name Optional grammar rule name.
 * @property regex Regular expression pattern string.
 * @property mapper Function mapping the matched text (or first capture group) to [T].
 */
public open class RegexParser<T>(
    public val name: String?,
    public val regex: String,
    private val ruleDescription: String?,
    public val mapper: (String) -> T
) : Parser<T>() {

    public constructor(
        name: String?,
        regex: String,
        mapper: (String) -> T
    ) : this(name, regex, null, mapper)

    public val pattern: Regex = Regex(regex)

    // matchAt(rowText, currIndex) already anchors directly at currIndex; stripping a leading '^' matches identically without copying substrings.
    private val matchPattern: Regex = if (regex.startsWith("^")) Regex(regex.removePrefix("^")) else pattern

    public override fun description(): String? = ruleDescription ?: super.description()

    public override fun doParse(stream: RowStream): T? {
        if (stream.currIndex > stream.rowText.length) return null
        val match = matchPattern.matchAt(stream.rowText, stream.currIndex) ?: return null

        val matchedText = if (match.groups.size > 1) match.groups[1]!!.value else match.value
        stream.advance(match.value.length)

        return mapper(matchedText)
    }

    public override fun grammar(): String = name ?: "/$regex/"

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (name == null) return
        if (!visited.add(this)) return
        if (name !in rules) rules[name] = GrammarRule(name, "/$regex/", description(), category())
    }
}
