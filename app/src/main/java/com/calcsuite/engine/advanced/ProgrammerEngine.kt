package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import com.calcsuite.engine.convert.NumericBaseEngine
import com.calcsuite.ui.i18n.EngineErrorKeysConvert
import java.math.BigInteger

/**
 * Programmer-mode expression evaluation over fixed-width bit patterns.
 *
 * Every value is an unsigned pattern of [WORD_BITS] bits; each operation
 * masks its result to the word size, so overflow wraps like hardware.
 * Division and remainder use the signed (two's-complement) reading of the
 * patterns and truncate toward zero. `>>` is an arithmetic (sign-extending)
 * shift and `>>>` is the logical one; shift counts are taken modulo the
 * word size. Literals without a prefix are read in the selected radix
 * (`0x`/`0o`/`0b` prefixes always switch radix for that literal), and a
 * literal wider than the word wraps.
 *
 * Precedence, loosest first: `|` then `^` then `&`, the shifts, `+`/`-`,
 * `*`/`/`/`%`, unary `~`/`-`/`+`, then parentheses and literals — the
 * C-family order programmers expect.
 */
object ProgrammerEngine {

    /** Radixes offered by the programmer tool. */
    val RADIXES: List<Int> = listOf(16, 10, 8, 2)

    /** Word sizes offered by the programmer tool. */
    val WORD_BITS: List<Int> = listOf(64, 32, 16, 8)

    /** Upper bound on the expression text, matching the numeric-base tool. */
    const val MAX_INPUT_LENGTH = 4096

    /** The outcome of an evaluation: a masked bit pattern plus its settings. */
    data class Result(val pattern: ULong, val wordBits: Int, val radix: Int) {
        /** The pattern read as an unsigned decimal integer. */
        val unsignedDecimal: String get() = pattern.toString()

        /** The pattern read as a signed two's-complement decimal. */
        val signedDecimal: Long get() = signExtend(pattern, wordBits)

        /** Renders the pattern in [base], reusing the numeric-base renderer. */
        fun render(
            base: Int,
            uppercase: Boolean = false,
            prefix: Boolean = false,
            groupBinary: Boolean = false,
        ): String = NumericBaseEngine.render(
            BigInteger(pattern.toString()),
            base,
            uppercase = uppercase,
            prefix = prefix,
            groupBinary = groupBinary,
        )
    }

    fun mask(wordBits: Int): ULong =
        if (wordBits >= 64) ULong.MAX_VALUE else (1UL shl wordBits) - 1UL

    /** Sign-extends a [wordBits]-wide pattern to a signed [Long]. */
    fun signExtend(pattern: ULong, wordBits: Int): Long =
        if (wordBits >= 64) {
            pattern.toLong()
        } else {
            ((pattern shl (64 - wordBits)).toLong()) shr (64 - wordBits)
        }

    /** Evaluates [expression] at [radix] and [wordBits]; errors are localized. */
    fun evaluate(expression: String, radix: Int, wordBits: Int): CalcResult<Result> {
        if (radix !in RADIXES) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Unsupported radix $radix",
                EngineErrorKeysConvert.CONVERT_PROGRAMMER_INVALID_EXPRESSION,
                "radix $radix",
            )
        }
        if (wordBits !in WORD_BITS) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Unsupported word size $wordBits",
                EngineErrorKeysConvert.CONVERT_PROGRAMMER_INVALID_EXPRESSION,
                "word size $wordBits",
            )
        }
        if (expression.length > MAX_INPUT_LENGTH) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Input is too long (at most $MAX_INPUT_LENGTH characters)",
                EngineErrorKeysConvert.CONVERT_BASE_INPUT_TOO_LONG,
                MAX_INPUT_LENGTH.toString(),
            )
        }
        if (expression.isBlank()) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Enter an expression",
                EngineErrorKeysConvert.CONVERT_PROGRAMMER_EMPTY,
            )
        }
        val mask = mask(wordBits)
        return try {
            val tokens = tokenize(expression, radix, mask)
            val pattern = Parser(tokens, wordBits, mask).parseAll()
            ok(Result(pattern, wordBits, radix))
        } catch (abort: Abort) {
            CalcResult.Err(abort.error)
        }
    }

    // ------------------------------------------------------------- tokens

    private sealed interface Token {
        data class Num(val pattern: ULong) : Token
        data class Op(val symbol: String) : Token
        data object Open : Token
        data object Close : Token
    }

    private class Abort(val error: CalcError) : RuntimeException()

    private fun abort(error: CalcError): Nothing = throw Abort(error)

    private fun invalidDigit(char: Char, radix: Int): CalcError =
        errLocalized<Nothing>(
            ErrorKind.InvalidInput,
            "Character '$char' is not a valid digit in base $radix " +
                "(valid digits: ${NumericBaseEngine.digitRange(radix)})",
            EngineErrorKeysConvert.CONVERT_BASE_INVALID_DIGIT,
            char.toString(),
            radix.toString(),
            NumericBaseEngine.digitRange(radix),
        ).let { (it as CalcResult.Err).error }

    private fun invalidExpression(detail: String): CalcError =
        errLocalized<Nothing>(
            ErrorKind.InvalidInput,
            "Invalid expression: $detail",
            EngineErrorKeysConvert.CONVERT_PROGRAMMER_INVALID_EXPRESSION,
            detail,
        ).let { (it as CalcResult.Err).error }

    private fun divisionByZero(): CalcError =
        errLocalized<Nothing>(
            ErrorKind.InvalidInput,
            "Division by zero",
            EngineErrorKeysConvert.CONVERT_PROGRAMMER_DIVISION_BY_ZERO,
        ).let { (it as CalcResult.Err).error }

    private fun tokenize(input: String, defaultRadix: Int, mask: ULong): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val n = input.length
        fun startsWith(text: String): Boolean =
            i + text.length <= n && input.substring(i, i + text.length) == text
        while (i < n) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '(' -> {
                    tokens += Token.Open
                    i++
                }
                c == ')' -> {
                    tokens += Token.Close
                    i++
                }
                c == '>' && startsWith(">>>") -> {
                    tokens += Token.Op(">>>")
                    i += 3
                }
                c == '<' && startsWith("<<") -> {
                    tokens += Token.Op("<<")
                    i += 2
                }
                c == '>' && startsWith(">>") -> {
                    tokens += Token.Op(">>")
                    i += 2
                }
                c == '+' || c == '-' || c == '*' || c == '/' || c == '%' ||
                    c == '&' || c == '|' || c == '^' || c == '~' -> {
                    tokens += Token.Op(c.toString())
                    i++
                }
                c.isDigit() || (defaultRadix == 16 && (c in 'a'..'f' || c in 'A'..'F')) -> {
                    var radix = defaultRadix
                    var j = i
                    if (c == '0' && j + 1 < n) {
                        val prefixed = when (input[j + 1].lowercaseChar()) {
                            'x' -> 16
                            'o' -> 8
                            'b' -> 2
                            else -> null
                        }
                        if (prefixed != null) {
                            radix = prefixed
                            j += 2
                        }
                    }
                    var value = 0UL
                    var sawDigit = false
                    while (j < n && (input[j].isLetterOrDigit() || input[j] == '_')) {
                        val ch = input[j]
                        if (ch == '_') {
                            j++
                            continue
                        }
                        val digit = NumericBaseEngine.digitValue(ch)
                        if (digit < 0 || digit >= radix) {
                            abort(invalidDigit(ch, radix))
                        }
                        sawDigit = true
                        value = (value * radix.toULong() + digit.toULong()) and mask
                        j++
                    }
                    if (!sawDigit) {
                        abort(invalidExpression("Missing digits after the base prefix"))
                    }
                    tokens += Token.Num(value)
                    i = j
                }
                c.isLetter() -> abort(invalidDigit(c, defaultRadix))
                else -> abort(invalidExpression("Unexpected character '$c'"))
            }
        }
        return tokens
    }

    // ------------------------------------------------------------- parser

    private class Parser(
        private val tokens: List<Token>,
        private val wordBits: Int,
        private val mask: ULong,
    ) {
        private var pos = 0

        fun parseAll(): ULong {
            val value = parseOr()
            if (pos != tokens.size) {
                abort(invalidExpression("Unexpected input after the expression"))
            }
            return value
        }

        private fun peekOp(symbol: String): Boolean =
            (tokens.getOrNull(pos) as? Token.Op)?.symbol == symbol

        private fun consumeOp(symbol: String): Boolean {
            if (!peekOp(symbol)) return false
            pos++
            return true
        }

        private fun parseOr(): ULong {
            var left = parseXor()
            while (consumeOp("|")) {
                left = (left or parseXor()) and mask
            }
            return left
        }

        private fun parseXor(): ULong {
            var left = parseAnd()
            while (consumeOp("^")) {
                left = (left xor parseAnd()) and mask
            }
            return left
        }

        private fun parseAnd(): ULong {
            var left = parseShift()
            while (consumeOp("&")) {
                left = (left and parseShift()) and mask
            }
            return left
        }

        private fun parseShift(): ULong {
            var left = parseAdditive()
            while (true) {
                val countValue = { right: ULong ->
                    (right and (wordBits - 1).toULong()).toInt()
                }
                when {
                    consumeOp("<<") -> left = (left shl countValue(parseAdditive())) and mask
                    consumeOp(">>>") -> left = (left shr countValue(parseAdditive())) and mask
                    consumeOp(">>") -> {
                        val count = countValue(parseAdditive())
                        left = (signExtend(left, wordBits) shr count).toULong() and mask
                    }
                    else -> return left
                }
            }
        }

        private fun parseAdditive(): ULong {
            var left = parseMultiplicative()
            while (true) {
                left = when {
                    consumeOp("+") -> (left + parseMultiplicative()) and mask
                    consumeOp("-") -> (left - parseMultiplicative()) and mask
                    else -> return left
                }
            }
        }

        private fun parseMultiplicative(): ULong {
            var left = parseUnary()
            while (true) {
                left = when {
                    consumeOp("*") -> (left * parseUnary()) and mask
                    consumeOp("/") -> {
                        val divisor = signExtend(parseUnary(), wordBits)
                        if (divisor == 0L) abort(divisionByZero())
                        (signExtend(left, wordBits) / divisor).toULong() and mask
                    }
                    consumeOp("%") -> {
                        val divisor = signExtend(parseUnary(), wordBits)
                        if (divisor == 0L) abort(divisionByZero())
                        (signExtend(left, wordBits) % divisor).toULong() and mask
                    }
                    else -> return left
                }
            }
        }

        private fun parseUnary(): ULong = when {
            consumeOp("~") -> parseUnary().inv() and mask
            consumeOp("-") -> (0UL - parseUnary()) and mask
            consumeOp("+") -> parseUnary()
            else -> parsePrimary()
        }

        private fun parsePrimary(): ULong = when (val token = tokens.getOrNull(pos)) {
            is Token.Num -> {
                pos++
                token.pattern
            }
            Token.Open -> {
                pos++
                val value = parseOr()
                if (tokens.getOrNull(pos) !is Token.Close) {
                    abort(invalidExpression("Missing closing parenthesis"))
                }
                pos++
                value
            }
            else -> abort(invalidExpression("Expected a number or '('"))
        }
    }
}