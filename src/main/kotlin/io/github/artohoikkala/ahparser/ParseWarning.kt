package io.github.artohoikkala.ahparser

/**
 * Represents a non-fatal warning discovered during parsing.
 */
public class ParseWarning(rowNumber: Int, rowType: String?, context: String?, message: String?, currText: String?) :
    ParseIssue(rowNumber, rowType, context, message, currText)
