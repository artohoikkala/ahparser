package io.github.artohoikkala.ahparser

/** Matches an exact literal string and returns it. */
public fun plain(plain: String): Parser<String> {
    return PlainParser(null, plain, { it })
}

/** Matches a named exact literal string and returns it. */
public fun plain(name: String, plain: String): Parser<String> {
    return PlainParser(name, plain, { it })
}

/** Matches an exact literal string and maps the result. */
public fun <T> plain(plain: String, mapper: (String) -> T): Parser<T> {
    return PlainParser(null, plain, mapper)
}

/** Matches a named exact literal string and maps the result. */
public fun <T> plain(name: String, plain: String, mapper: (String) -> T): Parser<T> {
    return PlainParser(name, plain, mapper)
}

/** Matches a regular expression pattern and returns the matched string. */
public fun regex(regex: String): Parser<String> {
    return RegexParser(null, regex, { it })
}

/** Matches a named regular expression pattern and returns the matched string. */
public fun regex(name: String, regex: String): Parser<String> {
    return RegexParser(name, regex, { it })
}

/** Matches a regular expression pattern and maps the result. */
public fun <T> regex(regex: String, mapper: (String) -> T): Parser<T> {
    return RegexParser(null, regex, mapper)
}

/** Matches a named regular expression pattern and maps the result. */
public fun <T> regex(name: String, regex: String, mapper: (String) -> T): Parser<T> {
    return RegexParser(name, regex, mapper)
}

/** Matches a line break (`\r\n` or `\n`) or end of input. */
public fun lineEnd(name: String? = null, includeInGrammar: Boolean = name != null): Parser<String> {
    return LineEndParser(name, includeInGrammar)
}

/** Tries two alternative parsers and returns the result of the first successful match. */
public fun <R> or(a: Parser<R>, b: Parser<R>): Parser<R> {
    return ChoiceParser(listOf(a, b))
}

/** Tries multiple alternative parsers and returns the result of the first successful match. */
public fun <R> any(vararg parsers: Parser<out R>): Parser<R> {
    return ChoiceParser(parsers.toList())
}

/** Parses an optional element, returning `null` if it does not match. */
public fun <R> opt(parser: Parser<R>): Parser<R?> {
    return OptionalParser(parser)
}

/** Matches zero or more occurrences of the given parser(s). */
public fun <R> many0(vararg parsers: Parser<out R>): Parser<List<R>> {
    val target = if (parsers.size == 1) parsers[0] else any(*parsers)
    return Many0Parser(target)
}

/** Matches one or more occurrences of the given parser(s). */
public fun <R> many1(vararg parsers: Parser<out R>): Parser<List<R>> {
    val target = if (parsers.size == 1) parsers[0] else any(*parsers)
    return Many1Parser(target)
}

/**
 * Expects [parser] to match at the current position. On failure, records a [ParseError] with [message]
 * and returns [fallback] (non-null) without backtracking enclosing sequences.
 */
public fun <T : Any> expect(
    parser: Parser<T>,
    message: String,
    rowType: String? = null,
    fallback: () -> T,
): Parser<T> = ExpectParser(parser, { message }, rowType, fallback)

/**
 * Expects [parser] to match at the current position. On failure, records a [ParseError] with the
 * message computed by [message] and returns [fallback] (non-null) without backtracking.
 */
public fun <T : Any> expect(
    parser: Parser<T>,
    rowType: String? = null,
    message: (RowStream) -> String,
    fallback: () -> T,
): Parser<T> = ExpectParser(parser, message, rowType, fallback)

/**
 * Expects a [Unit]-producing [parser] to match; on failure records [message] and returns [Unit].
 */
public fun expect(
    parser: Parser<Unit>,
    message: String,
    rowType: String? = null,
): Parser<Unit> = ExpectParser(parser, { message }, rowType) {}

/**
 * Expects [parser] to match, wrapping the result in [Recovered] so a missing element records [message]
 * and commits (`Recovered(null, failed = true)`) without requiring a synthetic fallback value.
 */
public fun <T> expectOrNull(
    parser: Parser<T>,
    message: String,
    rowType: String? = null,
): Parser<Recovered<T>> = ExpectParser(
    delegate = parser.map { Recovered(it, failed = false) },
    message = { message },
    rowType = rowType,
    fallback = { Recovered(null, failed = true) },
)

/**
 * Verifies that [boundary] matches immediately. If trailing characters precede [boundary],
 * invokes [onTrailing] at the error site and advances past the boundary without backtracking.
 */
public fun expectBoundary(
    boundary: Parser<*>,
    includeInGrammar: Boolean = false,
    onTrailing: (stream: RowStream, trailing: String) -> Unit,
): Parser<Unit> = ExpectBoundaryParser(boundary, includeInGrammar, onTrailing)

/**
 * Catches [ParseError] thrown by [parser], records it in [RowStream.issues], synchronizes the stream
 * via [recoverAction] (default: [RowStream.skipLine]), and returns `Recovered(null, failed = true)`.
 */
public fun <T> recover(
    parser: Parser<T>,
    recoverAction: (RowStream) -> Unit = { it.skipLine() },
): Parser<Recovered<T>> = RecoverParser(parser, recoverAction)

/**
 * Recognizes an erroneous construct via [parser], consumes it, reports an error via [report],
 * and stays hidden from generated EBNF documentation.
 */
public fun <T> diagnostic(
    parser: Parser<T>,
    report: (stream: RowStream, matched: T) -> Unit,
): Parser<Unit> = DiagnosticParser(parser, report)

/** Sequences two parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, R> and(
    p1: Parser<A>,
    p2: Parser<B>,
    mapper: (A, B) -> R
): Parser<R> = SeqParser(listOf(p1, p2)) { mapper(it[0] as A, it[1] as B) }

/** Sequences three parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    mapper: (A, B, C) -> R
): Parser<R> = SeqParser(listOf(p1, p2, p3)) { mapper(it[0] as A, it[1] as B, it[2] as C) }

/** Sequences four parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    mapper: (A, B, C, D) -> R
): Parser<R> = SeqParser(listOf(p1, p2, p3, p4)) { mapper(it[0] as A, it[1] as B, it[2] as C, it[3] as D) }

/** Sequences five parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    mapper: (A, B, C, D, E) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5)) { mapper(it[0] as A, it[1] as B, it[2] as C, it[3] as D, it[4] as E) }

/** Sequences six parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, F, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    p6: Parser<F>,
    mapper: (A, B, C, D, E, F) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5, p6)) {
        mapper(
            it[0] as A,
            it[1] as B,
            it[2] as C,
            it[3] as D,
            it[4] as E,
            it[5] as F
        )
    }

/** Sequences seven parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, F, G, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    p6: Parser<F>,
    p7: Parser<G>,
    mapper: (A, B, C, D, E, F, G) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5, p6, p7)) {
        mapper(
            it[0] as A,
            it[1] as B,
            it[2] as C,
            it[3] as D,
            it[4] as E,
            it[5] as F,
            it[6] as G,
        )
    }

/** Sequences eight parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, F, G, H, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    p6: Parser<F>,
    p7: Parser<G>,
    p8: Parser<H>,
    mapper: (A, B, C, D, E, F, G, H) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5, p6, p7, p8)) {
        mapper(
            it[0] as A,
            it[1] as B,
            it[2] as C,
            it[3] as D,
            it[4] as E,
            it[5] as F,
            it[6] as G,
            it[7] as H,
        )
    }

/** Sequences nine parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, F, G, H, I, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    p6: Parser<F>,
    p7: Parser<G>,
    p8: Parser<H>,
    p9: Parser<I>,
    mapper: (A, B, C, D, E, F, G, H, I) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5, p6, p7, p8, p9)) {
        mapper(
            it[0] as A,
            it[1] as B,
            it[2] as C,
            it[3] as D,
            it[4] as E,
            it[5] as F,
            it[6] as G,
            it[7] as H,
            it[8] as I,
        )
    }

/** Sequences ten parsers and maps their results. */
@Suppress("UNCHECKED_CAST")
public fun <A, B, C, D, E, F, G, H, I, J, R> seq(
    p1: Parser<A>,
    p2: Parser<B>,
    p3: Parser<C>,
    p4: Parser<D>,
    p5: Parser<E>,
    p6: Parser<F>,
    p7: Parser<G>,
    p8: Parser<H>,
    p9: Parser<I>,
    p10: Parser<J>,
    mapper: (A, B, C, D, E, F, G, H, I, J) -> R
): Parser<R> =
    SeqParser(listOf(p1, p2, p3, p4, p5, p6, p7, p8, p9, p10)) {
        mapper(
            it[0] as A,
            it[1] as B,
            it[2] as C,
            it[3] as D,
            it[4] as E,
            it[5] as F,
            it[6] as G,
            it[7] as H,
            it[8] as I,
            it[9] as J,
        )
    }

/** Lookahead parser that tests if [parser] matches without advancing the stream. */
public fun <R> peek(parser: Parser<R>): Parser<R> {
    return PeekParser(parser)
}

/** Negative lookahead parser that succeeds when [parser] does not match without advancing the stream. */
public fun notPeek(parser: Parser<*>): Parser<Unit> {
    return NotPeekParser(parser)
}

/** Escapes special regular expression characters in a literal string. */
public fun escapeRegex(s: String): String {
    val sb = StringBuilder()
    for (c in s.toCharArray()) {
        if ("\\^$.|?*+()[]{}".indexOf(c) >= 0) {
            sb.append('\\')
        }
        sb.append(c)
    }
    return sb.toString()
}
