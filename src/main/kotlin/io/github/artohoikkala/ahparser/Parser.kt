package io.github.artohoikkala.ahparser

/**
 * Base class for all parser combinators.
 *
 * @param T The type of value produced by the parser.
 */
public abstract class Parser<out T> {
    public open val isRequired: Boolean = true
    private var docDescription: String? = null
    private var docCategory: String? = null

    /**
     * Executes the parser on the provided [stream] with lifecycle hooks.
     *
     * @return The parsed value of type [T], or `null` if parsing failed.
     */
    public fun parse(stream: RowStream): T? {
        preParse(stream)
        val result = doParse(stream)
        if (result != null) {
            validate(stream, result)
        }
        postParse(stream, result)
        return result
    }

    /** Hook executed immediately before [doParse]. */
    public open fun preParse(stream: RowStream) {}

    /** Hook executed after a successful [doParse] to validate the result. */
    public open fun validate(stream: RowStream, result: @UnsafeVariance T) {}

    /** Hook executed after parsing completes (whether succeeded or failed). */
    public open fun postParse(stream: RowStream, result: @UnsafeVariance T?) {}

    /** Internal parsing logic implemented by each parser type. */
    public abstract fun doParse(stream: RowStream): T?

    /** Returns the EBNF representation of this parser. */
    public abstract fun grammar(): String

    /** Returns an optional human- or AI-readable description of this rule. */
    public open fun description(): String? = docDescription

    /** Returns an optional grouping category for this rule. */
    public open fun category(): String? = docCategory

    /**
     * Attaches a documentation description to this parser.
     *
     * @param desc The description text.
     * @return This parser instance for chaining.
     */
    public fun describedAs(desc: String): Parser<T> {
        this.docDescription = desc
        return this
    }

    /**
     * Attaches a documentation category to this parser.
     *
     * @param category The category name.
     * @return This parser instance for chaining.
     */
    public fun categorizedAs(category: String): Parser<T> {
        this.docCategory = category
        return this
    }

    /**
     * Collects all grammar rules as a list of [GrammarRule] objects, preserving definition order.
     */
    public fun grammarRules(): List<GrammarRule> {
        val rules: MutableMap<String, GrammarRule> = LinkedHashMap()
        gatherRules(rules, HashSet())
        return rules.values.toList()
    }

    /**
     * Generates a flat EBNF grammar production list for the parser hierarchy.
     */
    public fun syntaxTree(): String {
        return buildString {
            for (rule in grammarRules()) {
                append(rule.toEbnf()).append("\n")
            }
        }
    }

    /**
     * Generates structured Markdown documentation of the grammar, suitable for documentation or prompts.
     *
     * @param title Optional document title.
     * @param includeToc Whether to include a table of contents.
     * @param codeLanguage Fenced code block language (default: "ebnf").
     * @param tocTitle Heading for the table of contents (default: "Rules").
     */
    public fun syntaxTreeMarkdown(
        title: String? = null,
        includeToc: Boolean = false,
        codeLanguage: String = "ebnf",
        tocTitle: String = "Rules",
        categoryOrder: List<String> = emptyList(),
        categoryDescriptions: Map<String, String> = emptyMap(),
        intro: String? = null,
    ): String {
        val rules = grammarRules()
        val hasCategories = rules.any { it.category != null }
        return buildString {
            if (!title.isNullOrBlank()) {
                append("# ").append(title).append("\n\n")
            }
            if (!intro.isNullOrBlank()) {
                append(intro.trim()).append("\n\n")
            }
            if (!hasCategories) {
                if (includeToc && rules.isNotEmpty()) {
                    append("## ").append(tocTitle).append("\n\n")
                    for (rule in rules) {
                        appendRuleTocEntry(rule)
                    }
                    append("\n---\n\n")
                }
                rules.forEachIndexed { index, rule ->
                    if (index > 0) append("\n\n")
                    append(rule.toMarkdown(codeLanguage))
                }
                if (rules.isNotEmpty()) append("\n")
                return@buildString
            }

            val grouped = groupRulesByCategory(rules, categoryOrder)
            if (includeToc && rules.isNotEmpty()) {
                append("## ").append(tocTitle).append("\n\n")
                for ((cat, catRules) in grouped) {
                    if (cat != null) {
                        append("### ").append(cat).append("\n\n")
                    }
                    for (rule in catRules) {
                        appendRuleTocEntry(rule)
                    }
                    append("\n")
                }
                append("---\n\n")
            }
            grouped.entries.forEachIndexed { groupIdx, (cat, catRules) ->
                if (groupIdx > 0) append("\n\n---\n\n")
                if (cat != null) {
                    append("## ").append(cat).append("\n\n")
                    categoryDescriptions[cat]?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        append(it).append("\n\n")
                    }
                }
                catRules.forEachIndexed { idx, rule ->
                    if (idx > 0) append("\n\n")
                    append(rule.toMarkdown(codeLanguage))
                }
            }
            if (rules.isNotEmpty()) append("\n")
        }
    }

    private fun StringBuilder.appendRuleTocEntry(rule: GrammarRule) {
        append("- [`").append(rule.name).append("`](#").append(rule.name.lowercase()).append(")")
        val firstLine = rule.description?.lines()?.firstOrNull { it.isNotBlank() }?.trim()
        if (!firstLine.isNullOrEmpty()) {
            append(": ").append(firstLine)
        }
        append("\n")
    }

    private fun groupRulesByCategory(
        rules: List<GrammarRule>,
        categoryOrder: List<String>,
    ): LinkedHashMap<String?, List<GrammarRule>> {
        val byCat = LinkedHashMap<String?, MutableList<GrammarRule>>()
        for (cat in categoryOrder) {
            byCat[cat] = mutableListOf()
        }
        for (rule in rules) {
            byCat.getOrPut(rule.category) { mutableListOf() }.add(rule)
        }
        val result = LinkedHashMap<String?, List<GrammarRule>>()
        for ((cat, list) in byCat) {
            if (list.isNotEmpty()) result[cat] = list
        }
        return result
    }

    /**
     * Recursively gathers all grammar rules into [rules].
     */
    public open fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (!visited.add(this)) return

        val gName = grammar()
        if (gName !in rules) rules[gName] = GrammarRule(gName, grammar(), description(), category())
    }

    /**
     * Transforms the parsed result using [mapper].
     */
    public fun <R> map(mapper: (T) -> R): Parser<R> {
        return object : Parser<R>() {
            override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
                this@Parser.gatherRules(rules, visited)
            }

            override fun doParse(stream: RowStream): R? {
                val parsed = this@Parser.parse(stream)
                return if (parsed == null) null else mapper(parsed)
            }

            override fun grammar(): String {
                return this@Parser.grammar()
            }

            override fun description(): String? {
                return super.description() ?: this@Parser.description()
            }

            override fun category(): String? {
                return super.category() ?: this@Parser.category()
            }
        }
    }
}
