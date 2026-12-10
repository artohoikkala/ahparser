package io.github.artohoikkala.ahparser

/**
 * Non-null result wrapper returned by error-recovering combinators ([ExpectParser], [RecoverParser]).
 *
 * Returning a non-null [Recovered] preserves recorded [RowStream.issues] and cursor advancement
 * inside enclosing [SeqParser] or [ChoiceParser] combinators instead of triggering a rollback.
 *
 * @property value The parsed value on success, or `null` when recovery was triggered.
 * @property failed `true` when parsing failed and error recovery was applied.
 */
public data class Recovered<out T>(
    public val value: T?,
    public val failed: Boolean = false,
) {
    /** Returns `true` if parsing succeeded without recovery. */
    public val isSuccess: Boolean get() = !failed
}

/**
 * Terminal parser matching a line boundary (`\r\n`, `\n`, or end of input).
 *
 * @property name Optional grammar rule name.
 * @property includeInGrammar Whether this boundary should appear in generated EBNF grammar.
 */
public class LineEndParser(
    public val name: String? = null,
    private val includeInGrammar: Boolean = name != null,
    private val ruleDescription: String? = null,
) : Parser<String>() {

    public override fun description(): String? = ruleDescription ?: super.description()

    public override fun doParse(stream: RowStream): String? {
        val text = stream.currText
        return when {
            text.isEmpty() -> ""
            text.startsWith("\r\n") -> stream.skip(2)
            text.startsWith("\n") -> stream.skip(1)
            else -> null
        }
    }

    public override fun grammar(): String = when {
        !includeInGrammar -> ""
        name != null -> name
        else -> "'\\n'"
    }

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (!includeInGrammar || name == null) return
        if (!visited.add(this)) return
        if (name !in rules) rules[name] = GrammarRule(name, "'\\n'", description(), category())
    }
}

/**
 * Declarative cut + recovery combinator: expects [delegate] to match at the current position.
 *
 * If [delegate] fails, rolls back any partial side effects of [delegate], records a [ParseError]
 * via [RowStream.error], and returns [fallback] (non-null) so enclosing combinators commit rather
 * than backtracking previously matched elements.
 *
 * Transparent in EBNF documentation.
 */
public class ExpectParser<T : Any>(
    private val delegate: Parser<T>,
    private val message: (RowStream) -> String,
    private val rowType: String? = null,
    private val fallback: () -> T,
) : Parser<T>() {

    public override fun doParse(stream: RowStream): T {
        val cp = stream.checkpoint()
        val parsed = delegate.parse(stream)
        if (parsed != null) return parsed
        stream.restore(cp)
        stream.error(message(stream), rowType = rowType ?: stream.ctx.rowType)
        return fallback()
    }

    public override fun grammar(): String = delegate.grammar()

    public override fun description(): String? = super.description() ?: delegate.description()

    public override fun category(): String? = super.category() ?: delegate.category()

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        delegate.gatherRules(rules, visited)
    }
}

/**
 * Verifies that [boundary] matches immediately at the current stream position.
 *
 * If trailing characters appear before [boundary], scans forward until [boundary] matches
 * (or end of input), invokes [onTrailing] with the stream positioned at the start of the trailing
 * text (preserving the exact row number and context), and then advances past the boundary.
 * Always returns [Unit] so enclosing combinators do not backtrack.
 */
public class ExpectBoundaryParser(
    private val boundary: Parser<*>,
    private val includeInGrammar: Boolean = false,
    private val onTrailing: (stream: RowStream, trailing: String) -> Unit,
) : Parser<Unit>() {

    public override fun doParse(stream: RowStream): Unit {
        val startCp = stream.checkpoint()
        if (boundary.parse(stream) != null) return Unit
        stream.restore(startCp)

        val startIdx = stream.currIndex
        while (!stream.isEmpty) {
            val probeCp = stream.checkpoint()
            if (boundary.parse(stream) != null) {
                val afterBoundaryIdx = stream.currIndex
                val afterBoundaryCtx = stream.ctx.snapshot()
                val trailing = stream.rowText.substring(startIdx, probeCp.index)
                stream.setIndex(startIdx)
                stream.ctx.restore(startCp.ctx)
                onTrailing(stream, trailing)
                stream.setIndex(afterBoundaryIdx)
                stream.ctx.restore(afterBoundaryCtx)
                return Unit
            }
            stream.restore(probeCp)
            stream.skip(1)
        }

        val trailing = stream.rowText.substring(startIdx)
        stream.setIndex(startIdx)
        stream.ctx.restore(startCp.ctx)
        onTrailing(stream, trailing)
        stream.skipAll()
        return Unit
    }

    public override fun grammar(): String = if (includeInGrammar) boundary.grammar() else ""

    public override fun description(): String? = super.description() ?: boundary.description()

    public override fun category(): String? = super.category() ?: boundary.category()

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        if (includeInGrammar) {
            boundary.gatherRules(rules, visited)
        }
    }
}

/**
 * Wraps [delegate] to catch fatal [ParseError] exceptions, record them in [RowStream.issues],
 * synchronize the stream using [recoverAction], and return a non-null `Recovered(null, failed = true)`
 * so parsing of subsequent elements can continue.
 *
 * If [delegate] returns `null` without throwing, [RecoverParser] also returns `null`, preserving
 * normal backtracking for non-matching optional or alternative branches.
 *
 * Transparent in EBNF documentation.
 */
public class RecoverParser<T>(
    private val delegate: Parser<T>,
    private val recoverAction: (RowStream) -> Unit = { it.skipLine() },
) : Parser<Recovered<T>>() {

    public override fun doParse(stream: RowStream): Recovered<T>? {
        return try {
            val parsed = delegate.parse(stream) ?: return null
            Recovered(parsed, failed = false)
        } catch (ex: ParseError) {
            stream.issues.add(ex)
            recoverAction(stream)
            Recovered(null, failed = true)
        }
    }

    public override fun grammar(): String = delegate.grammar()

    public override fun description(): String? = super.description() ?: delegate.description()

    public override fun category(): String? = super.category() ?: delegate.category()

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        delegate.gatherRules(rules, visited)
    }
}

/**
 * Recognizes a known erroneous construct via [delegate], consumes it, invokes [report] with the
 * stream positioned at the start of the matched construct (so line number and context match the
 * error site), and returns [Unit] so enclosing combinators commit rather than backtracking.
 *
 * Hidden from generated EBNF documentation: [grammar] returns an empty string and [gatherRules]
 * does not register [delegate].
 */
public class DiagnosticParser<T>(
    private val delegate: Parser<T>,
    private val report: (stream: RowStream, matched: T) -> Unit,
) : Parser<Unit>() {

    public override fun doParse(stream: RowStream): Unit? {
        val startCp = stream.checkpoint()
        val matched = delegate.parse(stream)
        if (matched == null) {
            stream.restore(startCp)
            return null
        }
        val afterIdx = stream.currIndex
        val afterCtx = stream.ctx.snapshot()
        stream.setIndex(startCp.index)
        stream.ctx.restore(startCp.ctx)
        report(stream, matched)
        stream.setIndex(afterIdx)
        stream.ctx.restore(afterCtx)
        return Unit
    }

    public override fun grammar(): String = ""

    public override fun gatherRules(rules: MutableMap<String, GrammarRule>, visited: MutableSet<Parser<*>>) {
        // Intentionally excluded from EBNF documentation.
    }
}
