package com.calcsuite.engine.algebra

import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.abs

/**
 * Rewrites the shared algebra function aliases into the polynomial grammar the
 * equation parser already understands, before that parser runs.
 *
 * `sqr`, `square`, `cube` and a whole-number `pow` become powers. Exact roots
 * of constants are folded to a number. A `cbrt`/`root`/`nroot` that cannot be
 * folded, or an exponent above degree 2, is rejected with a clear error: this
 * tool solves polynomials of degree 0, 1 or 2 and must never return a rounded
 * answer as if it were exact.
 */
internal object EquationNormalizer {

    /** Guards against expensive integer-root and constant-power searches. */
    private const val MAX_ROOT_BITS = 512
    private val MAX_FOLD_EXPONENT = BigInteger.valueOf(64)

    fun normalize(tokens: List<EqToken>, variable: String): List<EqToken> {
        val result = ArrayList<EqToken>(tokens.size)
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            when {
                token is EqToken.Name && isFunctionCall(tokens, index, variable) -> {
                    val close = matchingParen(tokens, index + 1)
                        ?: throw EqParseException(
                            "Missing closing bracket",
                            errorKey = EngineErrorKeysAlgebra.EQUATION_MISSING_CLOSING_BRACKET,
                        )
                    val spelling = token.text.lowercase()
                    val args = splitArguments(tokens, index + 2, close).map { normalize(it, variable) }
                    result.addAll(rewrite(spelling, args, variable))
                    index = close + 1
                }
                token is EqToken.Name &&
                    AlgebraFunctionAliases.isConstantAlias(token.text) &&
                    !token.text.equals(variable, ignoreCase = true) -> {
                    result.add(EqToken.Number(AlgebraFunctionAliases.PI_TEXT))
                    index++
                }
                else -> {
                    result.add(token)
                    index++
                }
            }
        }
        return result
    }

    /** An explicit variable always wins over a function with the same spelling. */
    private fun isFunctionCall(tokens: List<EqToken>, index: Int, variable: String): Boolean {
        val name = (tokens[index] as? EqToken.Name)?.text ?: return false
        return !name.equals(variable, ignoreCase = true) &&
            AlgebraFunctionAliases.isEquationFunction(name) &&
            index + 1 < tokens.size && tokens[index + 1] == EqToken.LParen
    }

    /** Index of the bracket closing the one at [openIndex], or null. */
    private fun matchingParen(tokens: List<EqToken>, openIndex: Int): Int? {
        var depth = 0
        for (i in openIndex until tokens.size) {
            when (tokens[i]) {
                EqToken.LParen -> depth++
                EqToken.RParen -> {
                    depth--
                    if (depth == 0) return i
                }
                else -> Unit
            }
        }
        return null
    }

    /** Argument token lists, split only on commas at the outer bracket level. */
    private fun splitArguments(tokens: List<EqToken>, from: Int, until: Int): List<List<EqToken>> {
        if (from >= until) return emptyList()
        val arguments = ArrayList<List<EqToken>>()
        var start = from
        var depth = 0
        for (i in from until until) {
            when (tokens[i]) {
                EqToken.LParen -> depth++
                EqToken.RParen -> depth--
                EqToken.Comma -> if (depth == 0) {
                    arguments.add(tokens.subList(start, i))
                    start = i + 1
                }
                else -> Unit
            }
        }
        arguments.add(tokens.subList(start, until))
        return arguments
    }

    private fun rewrite(name: String, args: List<List<EqToken>>, variable: String): List<EqToken> =
        when (AlgebraFunctionAliases.canonical(name)) {
            "sqr" -> powerOf(name, args, variable, 2)
            "cube" -> powerOf(name, args, variable, 3)
            "pow" -> {
                requireArity(name, args, 2)
                val exponent = wholeNumber(constantOf(args[1], variable, name))
                    ?: throw EqParseException(
                        "The exponent must be a whole number",
                        errorKey = EngineErrorKeysAlgebra.EQUATION_EXPONENT_NOT_WHOLE_NUMBER,
                    )
                powerResult(args[0], exponent, variable)
            }
            "cbrt" -> {
                requireArity(name, args, 1)
                val root = exactRoot(constantOf(args[0], variable, name), 3)
                    ?: throw unsupported(name)
                listOf(EqToken.Number(root.toPlainString()))
            }
            "root" -> {
                requireArity(name, args, 2)
                val value = constantOf(args[0], variable, name)
                val degree = wholeNumber(constantOf(args[1], variable, name))
                    ?: throw unsupported(name)
                if (degree.abs() > BigInteger.valueOf(AlgebraFunctionAliases.MAX_EXACT_EXPONENT.toLong())) {
                    throw unsupported(name)
                }
                val root = exactRoot(value, degree.toInt())
                    ?: throw unsupported(name)
                listOf(EqToken.Number(root.toPlainString()))
            }
            else -> throw unsupported(name)
        }

    private fun powerOf(name: String, args: List<List<EqToken>>, variable: String, exponent: Int): List<EqToken> {
        requireArity(name, args, 1)
        return powerResult(args[0], BigInteger.valueOf(exponent.toLong()), variable)
    }

    /**
     * Constants are folded exactly, including `cube(2)` and `pow(2, -1)`, so a
     * whole-number power is solvable even when its exponent exceeds the engine's
     * degree limit. A variable base above degree 2 is rejected explicitly.
     */
    private fun powerResult(base: List<EqToken>, exponent: BigInteger, variable: String): List<EqToken> {
        if (exponent.abs() <= MAX_FOLD_EXPONENT) {
            val constant = constantOrNull(base, variable)
            // Skip pathological literals before BigDecimal.pow allocates.
            if (constant != null && constant.precision() <= 64 && abs(constant.scale()) <= 64) {
                val folded = try {
                    if (exponent.signum() >= 0) {
                        constant.pow(exponent.toInt())
                    } else {
                        // Only terminating reciprocals are folded; anything
                        // else would have to be rounded, so it is rejected.
                        BigDecimal.ONE.divide(constant.pow(-exponent.toInt()))
                    }
                } catch (_: ArithmeticException) {
                    null
                }
                if (folded != null && folded.unscaledValue().abs().bitLength() <= MAX_ROOT_BITS) {
                    return listOf(EqToken.Number(folded.toPlainString()))
                }
            }
        }
        if (exponent.signum() < 0 || exponent > BigInteger.valueOf(2)) throw exponentsOnly()
        return powerTokens(base, exponent.toInt())
    }

    private fun constantOrNull(tokens: List<EqToken>, variable: String): BigDecimal? {
        if (tokens.isEmpty()) return null
        return try {
            val polynomial = EqParser(tokens + EqToken.End, variable).parse()
            if (polynomial.isConstant) polynomial.a0 else null
        } catch (_: EqParseException) {
            null
        }
    }

    /**
     * Double brackets keep further operators outside the rewritten power, so
     * `sqr(x)^2` becomes `((x)^2)^2` and reaches the degree check rather than a
     * confusing "unexpected ^".
     */
    private fun powerTokens(base: List<EqToken>, exponent: Int): List<EqToken> =
        listOf(EqToken.LParen, EqToken.LParen) + base +
            listOf(EqToken.RParen, EqToken.Caret, EqToken.Number(exponent.toString()), EqToken.RParen)

    private fun requireArity(name: String, args: List<List<EqToken>>, expected: Int) {
        if (args.size != expected) throw unsupported(name)
    }

    /** Evaluates an argument to an exact constant, reusing the ordinary parser. */
    private fun constantOf(tokens: List<EqToken>, variable: String, name: String): BigDecimal {
        if (tokens.isEmpty()) throw unsupported(name)
        val polynomial = EqParser(tokens + EqToken.End, variable).parse()
        if (!polynomial.isConstant) throw unsupported(name)
        return polynomial.a0
    }

    private fun wholeNumber(value: BigDecimal): BigInteger? = try {
        value.stripTrailingZeros().toBigIntegerExact()
    } catch (_: ArithmeticException) {
        null
    }

    /**
     * The exact n-th root of a constant, or null when it is not a real whole
     * number. Negative degrees mean the reciprocal of the positive-degree
     * root; zero has no negative-degree root.
     */
    private fun exactRoot(value: BigDecimal, degree: Int): BigDecimal? {
        if (degree == 0) return null
        val negative = value.signum() < 0
        if (negative && degree % 2 == 0) return null
        if (value.signum() == 0) return if (degree > 0) BigDecimal.ZERO else null
        val absDegree = kotlin.math.abs(degree)
        // 04-18: work on the reduced rational magnitude, so fractional
        // radicands with an exact rational root (27/8 -> 3/2, 0.125 -> 1/2)
        // fold too, instead of being rejected for not being integers.
        val stripped = value.abs().stripTrailingZeros()
        if (stripped.scale() > 4096 || stripped.scale() < -4096) return null
        var numerator = stripped.unscaledValue()
        var denominator = BigInteger.ONE
        if (stripped.scale() >= 0) {
            denominator = BigInteger.TEN.pow(stripped.scale())
        } else {
            numerator = numerator.multiply(BigInteger.TEN.pow(-stripped.scale()))
        }
        val gcd = numerator.gcd(denominator)
        if (gcd > BigInteger.ONE) {
            numerator = numerator.divide(gcd)
            denominator = denominator.divide(gcd)
        }
        if (numerator.bitLength() > MAX_ROOT_BITS || denominator.bitLength() > MAX_ROOT_BITS) return null
        val rootNumerator = integerRoot(numerator, absDegree) ?: return null
        val rootDenominator = integerRoot(denominator, absDegree) ?: return null
        val signed = if (negative) rootNumerator.negate() else rootNumerator
        // 04-18: fold only when the decimal result terminates. Dividing
        // without a rounding context throws ArithmeticException otherwise
        // (e.g. root(27, -1) = 1/27), and such roots are rejected rather
        // than silently rounded, matching powerResult above.
        return try {
            if (degree > 0) {
                BigDecimal(signed).divide(BigDecimal(rootDenominator))
            } else {
                BigDecimal(rootDenominator).divide(BigDecimal(signed))
            }
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun integerRoot(value: BigInteger, degree: Int): BigInteger? {
        if (degree == 1) return value
        var low = BigInteger.ONE
        var high = value
        while (low <= high) {
            val mid = low.add(high).shiftRight(1)
            val power = mid.pow(degree)
            when {
                power == value -> return mid
                power < value -> low = mid.add(BigInteger.ONE)
                else -> high = mid.subtract(BigInteger.ONE)
            }
        }
        return null
    }

    private fun exponentsOnly(): EqParseException = EqParseException(
        "Only exponents 0, 1 and 2 are supported",
        errorKey = EngineErrorKeysAlgebra.COMMON_EXPONENTS_ONLY_0_1_2,
    )

    private fun unsupported(name: String): EqParseException = EqParseException(
        "\"$name\" is not supported here; this tool solves polynomial equations of degree 0, 1 or 2",
        errorKey = EngineErrorKeysAlgebra.EQUATION_UNSUPPORTED_FUNCTION,
        errorArgs = listOf(name),
    )
}
