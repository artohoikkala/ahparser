# AHParser

[![Maven Central](https://img.shields.io/maven-central/v/io.github.artohoikkala/ahparser)](https://central.sonatype.com/artifact/io.github.artohoikkala/ahparser)
[![CI](https://github.com/artohoikkala/ahparser/actions/workflows/ci.yml/badge.svg)](https://github.com/artohoikkala/ahparser/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A lightweight, zero-dependency Kotlin JVM parser combinator library.

AHParser is designed for building robust recursive-descent parsers with backtracking. It excels at parsing line-oriented or record-structured text into typed domain models or Abstract Syntax Trees (ASTs). Beyond parsing, it includes built-in **self-documentation** capabilities that automatically generate formal EBNF grammars and structured Markdown documentation directly from parser definitions.

---

## Key Features

- **Zero External Dependencies**: Pure Kotlin JVM (targets JVM 17+) with no third-party runtime dependencies.
- **Expressive DSL**: Familiar combinators such as `plain`, `regex`, `lineEnd`, `seq`, `and`, `or`, `any`, `opt`, `many0`, `many1`, `peek`, and `notPeek`.
- **Automatic Backtracking**: Combinators automatically rewind the cursor, context, and transient diagnostics when a branch fails.
- **Diagnostics & Recovery**: Integrated tracking of line numbers, row types, warnings, and errors via `ParseContext` and `ParseIssues`, plus declarative recovery combinators (`expect`, `expectOrNull`, `expectBoundary`, `recover`, `diagnostic`).
- **First-Class Self-Documentation**: Grammar rules can be annotated with descriptions and categories, then exported as pure EBNF (`syntaxTree()`), compact documented EBNF (`syntaxTreeEbnf()`), or structured Markdown (`syntaxTreeMarkdown()`).

---

## Installation

AHParser targets **JVM 17+** and is published to Maven Central.

### Gradle (Kotlin DSL)

```kotlin
dependencies {
    implementation("io.github.artohoikkala:ahparser:0.2.0")
}
```

### Gradle (Groovy DSL)

```groovy
dependencies {
    implementation 'io.github.artohoikkala:ahparser:0.2.0'
}
```

### Maven

```xml
<dependency>
    <groupId>io.github.artohoikkala</groupId>
    <artifactId>ahparser</artifactId>
    <version>0.2.0</version>
</dependency>
```

---

## Quick Start

```kotlin
import io.github.artohoikkala.ahparser.*

val headerParser = seq(
    plain("GET"),
    plain(" "),
    regex("[a-z0-9/]+")
) { method, _, path -> "$method -> $path" }

val stream = RowStream("GET /index.html")
val result = headerParser.parse(stream) // "GET -> /index.html"
```

---

## Core Concepts

### `RowStream`

The input stream represents a single row or a multi-line block of text being parsed. It maintains the current read position (`currIndex`), remaining text (`currText`), line-scoped views (`currentLinePrefix`, `currentLineRemaining`, `currentLineText`, `atLineEnd`), and accumulated diagnostics (`issues`).

When initialized with a non-negative `ParseContext.rowNumber`, `RowStream` automatically updates `ctx.rowNumber` across `\n` / `\r\n` boundaries during `advance(...)`, `skip(...)`, `skipLine()`, and `setIndex(...)` (including backtracking).

```kotlin
import io.github.artohoikkala.ahparser.*

val stream = RowStream(
    "GET /index.html\nHost: example",
    ParseContext(rowNumber = 1, rowType = "req", context = "http")
)
println(stream.currentLineRemaining) // "GET /index.html"
stream.skipLine()
println(stream.ctx.rowNumber)        // 2
println(stream.currentLineRemaining) // "Host: example"
stream.setIndex(0)                   // Rewinds cursor and rowNumber back to 1
```

Backtracking combinators (`SeqParser`, `ChoiceParser`, `PeekParser`, `NotPeekParser`, `Many0Parser`, `Many1Parser`, `OptionalParser`) capture and restore stream state via `RowStream.checkpoint()` / `RowStream.restore(...)`, ensuring abandoned branches never leak cursor movement, context mutations, or transient warnings/errors into `issues`.

### `ParseContext`

Carries contextual metadata throughout row parsing, such as row numbers, line types, or source references:

```kotlin
val ctx = ParseContext(rowNumber = 42, rowType = "header", context = "file.txt")
val stream = RowStream("data...", ctx)
```

### `Parser<T>`

The base abstract class for all parsers. Calling `parse(stream)` executes the parser along with lifecycle hooks (`preParse`, `validate`, `postParse`).

---

## DSL Combinators and Usage

All DSL functions live in `io.github.artohoikkala.ahparser`:

```kotlin
import io.github.artohoikkala.ahparser.*
```

### 1. Terminals: `plain`, `regex`, and `lineEnd`

Matches literal strings, regular expressions, or line boundaries:

```kotlin
// Exact literal string matching
val getParser = plain("GET")
val colon = plain(":")

// Literal with result mapping
val numParser = plain("100") { it.toInt() }

// Regular expressions
val identParser = regex("[a-zA-Z_][a-zA-Z0-9_]*")

// Regex with capture group (returns group 1 when present)
val tagParser = regex("@([a-zA-Z]+)")

// Multi-group regex matching
val refParser = RegexMultiParser(
    name = "reference",
    regex = "([A-Z]+):(\\d+)"
) { groups -> Pair(groups[0]!!, groups[1]!!.toInt()) }

// Line boundary (\r\n, \n, or end of input)
val eol = lineEnd()
```

### 2. Sequences: `and` and `seq`

Combines parsers sequentially. If any required parser fails, the stream is automatically rewound to the position before the sequence started.

```kotlin
// Sequence of two parsers
val keyValue = and(
    regex("[a-z]+"),
    plain("=")
) { key, _ -> key }

// Sequence of 3 to 10 parsers
val headerParser = seq(
    plain("GET"),
    plain(" "),
    regex("[a-z0-9/]+")
) { method, _, path -> "$method -> $path" }
```

### 3. Alternatives: `or` and `any`

Tries parsers from left to right, returning the result of the first matching option:

```kotlin
// Two alternatives
val booleanParser = or(plain("true"), plain("false"))

// Multiple alternatives
val operatorParser = any(plain("+"), plain("-"), plain("*"), plain("/"))
```

### 4. Quantifiers: `opt`, `many0`, and `many1`

```kotlin
// Optional element (returns null if missing, never fails enclosing sequence)
val prefix = opt(plain("#"))

// Zero or more repetitions (returns List<T>)
val spaces = many0(plain(" "))

// One or more repetitions (fails if first match is missing)
val digits = many1(regex("\\d"))
```

### 5. Lookahead: `peek` and `notPeek`

Tests a parser without advancing the stream cursor:

```kotlin
val peekKeyword = peek(plain("func"))
val notComment = notPeek(plain("//"))
```

### 6. Mapping: `.map`

Transforms the parsed value into domain objects:

```kotlin
data class Score(val points: Int)

val scoreParser = regex("\\d+").map { Score(it.toInt()) }
```

---

## Recursive Grammars: `CompositeParser`

Use `CompositeParser<T>` to define named grammar rules and support recursive grammar structures:

```kotlin
import io.github.artohoikkala.ahparser.*

sealed interface Expr {
    data class Num(val value: Int) : Expr
    data class Group(val inner: Expr) : Expr
}

object ExpressionParser : CompositeParser<Expr>(
    name = "expression",
    ruleDescription = "Arithmetic expression with grouping",
    ruleSupplier = {
        or(
            seq(plain("("), ExpressionParser, plain(")")) { _, inner, _ -> Expr.Group(inner) },
            regex("\\d+").map { Expr.Num(it.toInt()) }
        )
    }
)
```

---

## Self-Documentation

You can assign names, descriptions, and categories to your parsers using `.describedAs(...)`, `.categorizedAs(...)`, or through `CompositeParser`. AHParser can then inspect the grammar rules and output clean documentation.

### Example Parser Definition

```kotlin
import io.github.artohoikkala.ahparser.*

object CommandParser : CompositeParser<String>(
    name = "command",
    ruleDescription = "HTTP request line command.",
    ruleSupplier = {
        seq(
            plain("verb", "GET").describedAs("HTTP request method"),
            plain(" "),
            regex("path", "[a-z0-9/]+").describedAs("URI resource path")
        ) { verb, _, path -> "$verb $path" }
    }
)
```

### 1. Generating EBNF (`syntaxTree()`)

```kotlin
println(CommandParser.syntaxTree())
```

**Output:**
```ebnf
command = verb ' ' path
verb = 'GET'
path = /[a-z0-9/]+/
```

### 2. Generating Compact Documented EBNF (`syntaxTreeEbnf(...)`)

For a token-efficient, standard EBNF representation (for example, as a concise reference for developers or AI agents), use `syntaxTreeEbnf(...)` with `EbnfCommentMode` (`NONE`, `FIRST_LINE`, or `FULL`):

```kotlin
val compact = CommandParser.syntaxTreeEbnf(
    intro = "API Grammar Specification",
    comments = EbnfCommentMode.FIRST_LINE
)
println(compact)
```

**Output:**
```ebnf
(* API Grammar Specification *)

(* HTTP request line command. *)
command = verb ' ' path

(* HTTP request method *)
verb = 'GET'

(* URI resource path *)
path = /[a-z0-9/]+/
```

### 3. Generating Markdown Documentation (`syntaxTreeMarkdown(...)`)

```kotlin
val markdown = CommandParser.syntaxTreeMarkdown(
    title = "API Grammar Specification",
    includeToc = true
)
println(markdown)
```

**Output:**
```markdown
# API Grammar Specification

## Rules

- [`command`](#command): HTTP request line command.
- [`verb`](#verb): HTTP request method
- [`path`](#path): URI resource path

---

### `command`
HTTP request line command.

```ebnf
command = verb ' ' path
```

### `verb`
HTTP request method

```ebnf
verb = 'GET'
```

### `path`
URI resource path

```ebnf
path = /[a-z0-9/]+/
```
```

This output can be rendered in documentation systems or fed directly into AI prompts to accurately specify format requirements.

---

## Error Handling, Recovery & Diagnostics

Warnings and non-fatal errors can be recorded during parsing via `stream.warning(...)` and `stream.error(...)`, and inspected through `stream.issues`:

```kotlin
val stream = RowStream("invalid content", ParseContext(rowNumber = 10, rowType = "entry", context = "data.txt"))
val result = parser.parse(stream)

if (stream.issues.isNotEmpty()) {
    for (issue in stream.issues) {
        println("${issue.rowNumber}:${issue.rowType} [${issue.message}] at '${issue.currText}'")
    }
}
```

### Declarative Error & Recovery Combinators

AHParser provides combinators for reporting errors directly inside grammar rules without losing backtracking safety or polluting generated EBNF documentation:

- **`expect(parser, message, rowType?, fallback)`** / **`expectOrNull(parser, message, rowType?)`**: Cut + recover. If `parser` fails, rolls back partial side effects, records a `ParseError` via `stream.error(...)`, and returns a non-null fallback / `Recovered(null, failed = true)` so enclosing sequences commit rather than backtracking earlier elements. Transparent in EBNF.
- **`expectBoundary(boundary, includeInGrammar?, onTrailing)`**: Ensures `boundary` (e.g., `lineEnd()`) matches immediately; if trailing characters precede it, invokes `onTrailing` at the exact error line and advances past the boundary.
- **`recover(parser, recoverAction)`**: Catches `ParseError` thrown by `parser`, records it in `stream.issues`, synchronizes the stream (default: `RowStream.skipLine()`), and returns `Recovered(null, failed = true)` so parsing of subsequent lines continues. Normal non-matching (`null`) results still backtrack cleanly. Transparent in EBNF.
- **`diagnostic(parser, report)`**: Matches a known erroneous construct, consumes it, invokes `report` positioned at the start of the construct (accurate line number and text), and stays completely hidden from generated EBNF (`grammar()` and `gatherRules()`).

```kotlin
val blockParser = seq(
    plain("<"),
    lineEnd(),
    many0(seq(plain("+"), regex("[^\r\n]+"), lineEnd()) { _, body, _ -> body }),
    expect(and(plain(">"), lineEnd()) { _, _ -> Unit }, "Missing closing '>'", rowType = ">")
) { _, _, items, _ -> items }
```

---

## License

AHParser is released under the [MIT License](LICENSE).
