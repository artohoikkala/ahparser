package io.github.artohoikkala.ahparser

/**
 * Base class for composite grammar rules, allowing recursive and named grammar definitions.
 *
 * @param T The type of value produced by this parser.
 * @property name The name of the grammar rule.
 * @property ruleDescription An optional description of the rule.
 * @property ruleSupplier A supplier returning the child parser delegate.
 */
public abstract class CompositeParser<T> protected constructor(
    public val name: String,
    private val ruleDescription: String? = null,
    public val ruleSupplier: () -> Parser<T>
) : Parser<T>() {

    protected constructor(name: String, ruleSupplier: () -> Parser<T>) : this(name, null, ruleSupplier)

    private val cachedRule: Parser<T> by lazy(ruleSupplier)

    private fun rule(): Parser<T> = cachedRule

    public override fun description(): String? = ruleDescription ?: super.description()

    public override fun doParse(stream: RowStream): T? {
        return rule().parse(stream)
    }

    public override fun grammar(): String = name

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (!visited.add(this)) return
        rules[name] = GrammarRule(name, rule().grammar(), description(), category())
        rule().gatherRules(rules, visited)
    }
}
