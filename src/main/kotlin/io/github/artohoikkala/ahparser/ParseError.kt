package io.github.artohoikkala.ahparser

/**
 * Represents a fatal parsing error that halted or failed parsing.
 */
public class ParseError(rowNumber: Int, rowType: String?, context: String?, message: String?, currText: String?) :
    ParseIssue(rowNumber, rowType, context, message, currText)
