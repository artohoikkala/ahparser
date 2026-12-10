package io.github.artohoikkala.ahparser

/**
 * Carries contextual metadata during row parsing, such as row number and type.
 *
 * @property rowNumber Line or row index being parsed.
 * @property rowType Type tag or category of the row.
 * @property context Descriptive context or state information.
 */
public class ParseContext(public var rowNumber: Int, public var rowType: String?, public var context: String?) {
    /** Immutable snapshot of [ParseContext] state for backtracking. */
    public data class Snapshot(
        public val rowNumber: Int,
        public val rowType: String?,
        public val context: String?,
    )

    /** Captures a snapshot of the current context state. */
    public fun snapshot(): Snapshot = Snapshot(rowNumber, rowType, context)

    /** Restores this context to a previously captured [snapshot]. */
    public fun restore(snapshot: Snapshot) {
        rowNumber = snapshot.rowNumber
        rowType = snapshot.rowType
        context = snapshot.context
    }
}
