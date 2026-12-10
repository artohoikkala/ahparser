package io.github.artohoikkala.ahparser

/**
 * Terminal parser matching an exact string literal, with optional lookahead regex.
 *
 * @param T The mapped result type.
 * @property name Optional grammar rule name.
 * @property plain Literal string to match.
 * @property lookahead Optional regex pattern required immediately after [plain] without consuming it.
 * @property mapper Function mapping matched string to [T].
 */
public open class PlainParser<T>(
    public val name: String?,
    public val plain: String,
    public val lookahead: String?,
    private val ruleDescription: String?,
    public val mapper: (String) -> T
) : Parser<T>() {

    public constructor(
        name: String?,
        plain: String,
        mapper: (String) -> T
    ) : this(name, plain, null, null, mapper)

    public constructor(
        name: String?,
        plain: String,
        lookahead: String?,
        mapper: (String) -> T
    ) : this(name, plain, lookahead, null, mapper)

    public val pattern: Regex? = lookahead?.let { Regex("(${escapeRegex(plain)})$it") }

    public override fun description(): String? = ruleDescription ?: super.description()

    public override fun doParse(stream: RowStream): T? {
        return if (pattern != null) doPattern(stream) else doPlain(stream)
    }

    private fun doPattern(stream: RowStream): T? {
        if (stream.isEmpty) return null
        val match = pattern!!.matchAt(stream.rowText, stream.currIndex)

        if (match != null) {
            stream.advance(plain.length)
            return mapper(match.groupValues[1])
        }
        return null
    }

    private fun doPlain(stream: RowStream): T? {
        if (stream.startsWith(plain)) {
            stream.advance(plain.length)
            return mapper(plain)
        }
        return null
    }

    public override fun grammar(): String = name ?: "'$plain'"

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (name == null) return
        if (!visited.add(this)) return
        val def = "'$plain'" + (lookahead?.let { " # lookahead: /$it/" } ?: "")
        if (name !in rules) rules[name] = GrammarRule(name, def, description(), category())
    }
}
