package io.github.artohoikkala.ahparser

/**
 * Base class for parsing issues (warnings and errors).
 *
 * @property rowNumber Row number where the issue occurred.
 * @property rowType Row type where the issue occurred.
 * @property context Context in which the issue occurred.
 * @property message Message describing the issue.
 * @property currText Remaining text at the point where the issue occurred.
 */
public open class ParseIssue(
    public val rowNumber: Int,
    public val rowType: String?,
    public val context: String?,
    public override val message: String?,
    public val currText: String?
) : RuntimeException(message) {
    public override fun toString(): String {
        return "Row: $rowNumber:$rowType, Context: $context, Message: $message, Text: $currText"
    }
}
