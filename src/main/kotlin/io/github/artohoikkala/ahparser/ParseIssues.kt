package io.github.artohoikkala.ahparser

/**
 * Mutable collection of parse issues (warnings and errors).
 */
public class ParseIssues : AbstractMutableList<ParseIssue>() {
    private val list = ArrayList<ParseIssue>()

    public override val size: Int get() = list.size

    public override fun get(index: Int): ParseIssue = list[index]

    public override fun add(index: Int, element: ParseIssue): Unit = list.add(index, element)

    public override fun removeAt(index: Int): ParseIssue = list.removeAt(index)

    public override fun set(index: Int, element: ParseIssue): ParseIssue = list.set(index, element)

    /** Appends a warning issue with full context details. */
    public fun warning(rowNumber: Int, rowType: String?, context: String?, message: String?, currText: String?) {
        add(ParseWarning(rowNumber, rowType, context, message, currText))
    }

    /** Appends a simple warning message with default context. */
    public fun warning(message: String?) {
        warning(-1, "", "", message, "")
    }

    /** Appends an error issue with full context details. */
    public fun error(rowNumber: Int, rowType: String?, context: String?, message: String?, currText: String?) {
        add(ParseError(rowNumber, rowType, context, message, currText))
    }

    /** Appends a simple error message with default context. */
    public fun error(message: String?) {
        error(-1, "", "", message, "")
    }

    /** Returns `true` if this collection contains at least one [ParseError]. */
    public fun hasErrors(): Boolean = any { it is ParseError }
}
