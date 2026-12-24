package io.github.artohoikkala.ahparser

/**
 * Controls how rule descriptions are rendered as EBNF comments in [Parser.syntaxTreeEbnf].
 */
public enum class EbnfCommentMode {
    /** Emit pure EBNF rules and category headers without rule descriptions. */
    NONE,

    /** Emit only the first non-blank line of each rule's description (matching TOC summaries). */
    FIRST_LINE,

    /** Emit the full description of each rule. */
    FULL,
}
