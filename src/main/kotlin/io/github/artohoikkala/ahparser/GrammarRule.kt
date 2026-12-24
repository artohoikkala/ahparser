package io.github.artohoikkala.ahparser

/**
 * Represents a single grammar production rule.
 *
 * @property name The rule identifier (e.g. "row" or "book").
 * @property definition The EBNF definition of the rule (e.g. "prefix stage book ...").
 * @property description An optional human- or AI-readable description.
 * @property category Optional grouping category for generated documentation.
 */
public data class GrammarRule(
    public val name: String,
    public val definition: String,
    public val description: String? = null,
    public val category: String? = null,
) {
    /**
     * Returns a plain EBNF production string: name = definition
     */
    public fun toEbnf(): String = "$name = $definition"

    /**
     * Formats the rule as a Markdown section with title, optional description, and fenced code block.
     */
    public fun toMarkdown(codeLanguage: String = "ebnf", headingLevel: Int = 3): String = buildString {
        append("#".repeat(headingLevel)).append(" `").append(name).append("`\n")
        val desc = description?.trim()
        if (!desc.isNullOrEmpty()) {
            append(desc).append("\n\n")
        }
        append("```").append(codeLanguage).append("\n")
        append(toEbnf()).append("\n")
        append("```")
    }
}
