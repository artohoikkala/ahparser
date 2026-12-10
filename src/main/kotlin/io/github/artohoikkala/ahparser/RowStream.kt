package io.github.artohoikkala.ahparser

/**
 * Tracks the cursor, line number, and issues while parsing single-line or multi-line text.
 *
 * @property rowText The original input string.
 * @property ctx The contextual metadata for this stream (e.g. row number, row type).
 */
public class RowStream(
    public val rowText: String,
    public val ctx: ParseContext = ParseContext(-1, "", "")
) {
    /** Immutable snapshot of cursor position, [ParseContext], and [issues] size for backtracking. */
    public data class Checkpoint(
        public val index: Int,
        public val ctx: ParseContext.Snapshot,
        public val issuesSize: Int,
    )

    /** Collection of warnings and errors accumulated during parsing. */
    public val issues: ParseIssues = ParseIssues()

    private val trackRowNumbers: Boolean = ctx.rowNumber >= 0

    /** The remaining unparsed portion of the stream (computed lazily to avoid O(N²) copies). */
    public val currText: String
        get() = if (currIndex < rowText.length) rowText.substring(currIndex) else ""

    /** The current cursor position index within [rowText]. */
    public var currIndex: Int = 0
        private set

    /** Returns the character at [currIndex], or `null` at end of input. */
    public fun peekChar(): Char? = if (currIndex < rowText.length) rowText[currIndex] else null

    /** Returns `true` if the remaining input starts with [prefix] without allocating a substring. */
    public fun startsWith(prefix: String): Boolean = rowText.startsWith(prefix, currIndex)

    /** Consumed text on the current line before [currIndex]. */
    public val currentLinePrefix: String
        get() {
            val pos = currIndex.coerceIn(0, rowText.length)
            val lineStart = if (pos == 0) 0 else rowText.lastIndexOf('\n', pos - 1) + 1
            return rowText.substring(lineStart, pos).removeSuffix("\r")
        }

    /** Remaining text on the current line up to the next line break or end of input (excluding `\r`). */
    public val currentLineRemaining: String
        get() {
            if (currIndex >= rowText.length) return ""
            val nl = rowText.indexOf('\n', currIndex)
            val end = if (nl >= 0) nl else rowText.length
            val trimmedEnd = if (end > currIndex && rowText[end - 1] == '\r') end - 1 else end
            return rowText.substring(currIndex, trimmedEnd)
        }

    /** Full text of the current line (excluding line endings). */
    public val currentLineText: String
        get() = currentLinePrefix + currentLineRemaining

    /** Returns `true` if the cursor is at a line break (`\n`, `\r\n`) or end of input. */
    public val atLineEnd: Boolean
        get() = currIndex >= rowText.length || rowText[currIndex] == '\n' ||
            (rowText[currIndex] == '\r' && (currIndex + 1 >= rowText.length || rowText[currIndex + 1] == '\n'))

    /**
     * Advances the stream forward by [skipN] characters without allocating a return substring.
     */
    public fun advance(skipN: Int) {
        val oldIndex = currIndex
        currIndex += skipN
        updateRowNumber(oldIndex, currIndex)
    }

    /**
     * Advances the stream forward by [skipN] characters and returns the skipped substring.
     */
    public fun skip(skipN: Int): String {
        val oldIndex = currIndex
        advance(skipN)
        if (currIndex < rowText.length) {
            return rowText.substring(oldIndex, currIndex)
        }
        return if (oldIndex < rowText.length) rowText.substring(oldIndex) else ""
    }

    /**
     * Advances the stream to the end of the text and returns the skipped substring.
     */
    public fun skipAll(): String {
        return skip((rowText.length - currIndex).coerceAtLeast(0))
    }

    /**
     * Advances to the end of the current line without consuming the trailing line break,
     * returning the skipped text.
     */
    public fun skipToLineEnd(): String {
        val remaining = currentLineRemaining
        if (remaining.isNotEmpty()) {
            advance(remaining.length)
        }
        return remaining
    }

    /**
     * Advances past the remainder of the current line and its trailing line break (`\r\n` or `\n`),
     * returning the skipped line content without the line break.
     */
    public fun skipLine(): String {
        val remaining = skipToLineEnd()
        when {
            startsWith("\r\n") -> advance(2)
            startsWith("\n") -> advance(1)
            currIndex == rowText.length - 1 && rowText[currIndex] == '\r' -> advance(1)
        }
        return remaining
    }

    /**
     * Records a parse warning for the current stream position and context.
     */
    public fun warning(
        message: String?,
        rowType: String? = ctx.rowType,
        context: String? = ctx.context,
        currText: String = currentLineRemaining,
        rowNumber: Int = ctx.rowNumber,
    ) {
        issues.warning(rowNumber, rowType, context, message, currText)
    }

    /**
     * Records a non-fatal parse error without throwing, allowing parsing to continue.
     */
    public fun error(
        message: String?,
        rowType: String? = ctx.rowType,
        context: String? = ctx.context,
        currText: String = currentLineRemaining,
        rowNumber: Int = ctx.rowNumber,
    ) {
        issues.error(rowNumber, rowType, context, message, currText)
    }

    /** Returns `true` if all characters in the stream have been consumed. */
    public val isEmpty: Boolean
        get() = currIndex >= rowText.length

    /**
     * Moves the cursor to [targetIdx], updating [ParseContext.rowNumber] accordingly.
     */
    public fun setIndex(targetIdx: Int) {
        val oldIndex = currIndex
        this.currIndex = targetIdx
        updateRowNumber(oldIndex, targetIdx)
    }

    /** Captures a [Checkpoint] of the current cursor, [ParseContext], and [issues] log length. */
    public fun checkpoint(): Checkpoint = Checkpoint(currIndex, ctx.snapshot(), issues.size)

    /** Restores cursor, [ParseContext], and [issues] log to the state captured in [checkpoint]. */
    public fun restore(checkpoint: Checkpoint) {
        setIndex(checkpoint.index)
        ctx.restore(checkpoint.ctx)
        while (issues.size > checkpoint.issuesSize) {
            issues.removeAt(issues.lastIndex)
        }
    }

    private fun updateRowNumber(fromIndex: Int, toIndex: Int) {
        if (!trackRowNumbers || fromIndex == toIndex) return
        val start = fromIndex.coerceIn(0, rowText.length)
        val end = toIndex.coerceIn(0, rowText.length)
        if (start < end) {
            ctx.rowNumber += countNewlines(start, end)
        } else if (end < start) {
            ctx.rowNumber -= countNewlines(end, start)
        }
    }

    private fun countNewlines(startInclusive: Int, endExclusive: Int): Int {
        var count = 0
        for (i in startInclusive until endExclusive) {
            if (rowText[i] == '\n') count++
        }
        return count
    }

    public override fun toString(): String = currText
}
