package com.calcsuite.expr

import com.calcsuite.core.ErrorKind
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.Num
import com.calcsuite.ui.i18n.EngineErrorKeysCalculator
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.acosh
import kotlin.math.asin
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.atanh
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

internal class EvalException(
    val kind: ErrorKind,
    message: String,
    val l10n: EngineErrorMessage? = null,
) : Exception(message)

private fun evalError(kind: ErrorKind, key: String, message: String, vararg args: Any): EvalException =
    EvalException(kind, message, EngineErrorMessage(key, args.toList()))

/** Result of evaluating an expression: value plus whether it is mathematically exact. */
data class EvalValue(val value: BigDecimal, val exact: Boolean)

/** Exact values for angles that are multiples of 15°, shared by the trig functions. */
private object TrigTable {
    /** sin(k·15°) for k = 0..23 at 30 digits. */
    private val SINS: List<BigDecimal> = listOf(
        "0", "0.258819045102520762348898837624", "0.5", "0.707106781186547524400844362105",
        "0.866025403784438646763723170753", "0.965925826289068286749743199729", "1",
        "0.965925826289068286749743199729", "0.866025403784438646763723170753",
        "0.707106781186547524400844362105", "0.5", "0.258819045102520762348898837624", "0",
        "-0.258819045102520762348898837624", "-0.5", "-0.707106781186547524400844362105",
        "-0.866025403784438646763723170753", "-0.965925826289068286749743199729", "-1",
        "-0.965925826289068286749743199729", "-0.866025403784438646763723170753",
        "-0.707106781186547524400844362105", "-0.5", "-0.258819045102520762348898837624",
    ).map { BigDecimal(it) }

    /**
     * Returns `k` in 0..23 when the angle is a multiple of 15° (within a tight
     * relative tolerance), or null when the value must be computed numerically.
     */
    fun niceIndex(x: BigDecimal, mode: AngleMode): Int? {
        val kExact: BigDecimal = when (mode) {
            AngleMode.DEG -> x.divide(BigDecimal(15), MathContext(40))
            AngleMode.GRAD -> x.multiply(BigDecimal(3), MathContext(40))
                .divide(BigDecimal(50), MathContext(40))
            AngleMode.RAD -> x.divide(
                Consts.PI.divide(BigDecimal(12), MathContext(40)),
                MathContext(40),
            )
        }
        // Reduce modulo the 24-step period in BigDecimal space *before* any
        // Int conversion: toInt() wraps modulo 2^32 for |k| > Int.MAX_VALUE,
        // which would silently index the wrong entry of the table. BigDecimal
        // remainder keeps the sign of the dividend, so normalise to 0..24.
        val period = BigDecimal(24)
        val reduced = kExact.remainder(period).let {
            if (it.signum() < 0) it.add(period) else it
        }
        val nearest = reduced.setScale(0, RoundingMode.HALF_UP)
        val diff = reduced.subtract(nearest).abs()
        // Check the *reduced* angle: an unbounded relative tolerance would
        // certify a slightly-off huge angle as an exact table value.
        val tolerance = BigDecimal("1e-12").multiply(maxOf(BigDecimal.ONE, reduced.abs()))
        if (diff > tolerance) return null
        val k = nearest.toInt() // 0..24, so the conversion cannot overflow
        return if (k == 24) 0 else k
    }

    fun sin(k: Int): BigDecimal = SINS[k]

    fun cos(k: Int): BigDecimal = SINS[(k + 6) % 24]

    fun isRational(k: Int): Boolean = k % 2 == 0 // 0°, ±30°, ±90°, ±150° family

    /**
     * Evaluates sin/cos/tan at a multiple of 15°; returns (value, exact) or
     * null when the function is undefined there (tan at 90° + k·180°).
     */
    fun eval(name: String, k: Int): Pair<BigDecimal, Boolean>? = when (name) {
        "sin" -> sin(k).let { it to isRational(k) }
        "cos" -> cos(k).let { it to isRational((k + 6) % 24) }
        else -> { // tan
            val s = sin(k)
            val c = cos(k)
            when {
                c.signum() == 0 -> null
                s.signum() == 0 -> BigDecimal.ZERO to true
                s.abs().compareTo(c.abs()) == 0 -> (if (s.signum() == c.signum()) BigDecimal.ONE else BigDecimal("-1")) to true
                else -> s.divide(c, MathContext(34)) to false
            }
        }
    }
}

/** Limits chosen to keep a single evaluation bounded in time and memory. */
internal object EvalLimits {
    /** Nested expression nodes. Mirrors the parser's limit. */
    const val MAX_DEPTH = 256

    /** Largest magnitude of an integer argument, in decimal digits. */
    const val MAX_INTEGER_DIGITS = 10_000

    /** Largest number of trailing zeroes materialised by `setScale`. */
    const val MAX_SCALE = 10_000

    /** Accepted range for the `round(x, digits)` second argument. */
    const val MAX_ROUND_DIGITS = 1_000

    /** Largest `k` in `nCr`/`nPr`; larger values take too long to be useful. */
    const val MAX_COMBINATION_K = 10_000

    /**
     * Highest index for which `root` attempts an exactness check. Matches the
     * keypad's index dialog: above this the floating-point root is still
     * computed, but it is always reported as approximate.
     */
    const val MAX_EXACT_ROOT_DEGREE = 64
}

internal class Evaluator(
    private val angleMode: AngleMode,
    private val maxDepth: Int = EvalLimits.MAX_DEPTH,
) {

    private val ctx = Num.EVAL_CONTEXT
    private var depth = 0

    /**
     * Evaluation recurses once per AST node. Count the frames so a deeply
     * nested (but syntactically legal) expression fails with a normal error
     * instead of a [StackOverflowError].
     */
    fun eval(node: Expr): EvalValue {
        if (depth >= maxDepth) {
            throw evalError(
                ErrorKind.Overflow,
                EngineErrorKeysCalculator.PARSE_NESTING_TOO_DEEP,
                "Expression nesting is too deep",
            )
        }
        depth++
        return try {
            evalNode(node)
        } finally {
            depth--
        }
    }

    private fun evalNode(node: Expr): EvalValue = when (node) {
        is Expr.Num -> EvalValue(node.value, true)
        is Expr.Const -> EvalValue(node.value, true)
        is Expr.Unary -> when (node.op) {
            UnOp.Pos -> eval(node.operand)
            UnOp.Neg -> eval(node.operand).let { EvalValue(it.value.negate(ctx), it.exact) }
        }
        is Expr.Postfix -> evalPostfix(node)
        is Expr.Binary -> evalBinary(node)
        is Expr.Call -> evalCall(node)
    }

    // ------------------------------------------------------------- operators

    private fun evalPostfix(node: Expr.Postfix): EvalValue = when (node.op) {
        PostOp.Percent -> {
            val v = eval(node.operand)
            EvalValue(v.value.divide(BigDecimal(100), ctx), v.exact)
        }
        PostOp.Factorial -> factorial(eval(node.operand))
    }

    private fun evalBinary(node: Expr.Binary): EvalValue {
        // Percentage convention: in `a + b%` / `a − b%` the percentage refers to
        // the left operand (the behaviour users expect from everyday calculators).
        if ((node.op == BinOp.Add || node.op == BinOp.Sub) &&
            node.right is Expr.Postfix && node.right.op == PostOp.Percent
        ) {
            val left = eval(node.left)
            val pct = eval(node.right.operand)
            val delta = left.value.multiply(pct.value, ctx).divide(BigDecimal(100), ctx)
            val value = if (node.op == BinOp.Add) left.value.add(delta, ctx) else left.value.subtract(delta, ctx)
            return EvalValue(value, left.exact && pct.exact)
        }

        val l = eval(node.left)
        val r = eval(node.right)
        return when (node.op) {
            BinOp.Add -> EvalValue(l.value.add(r.value, ctx), l.exact && r.exact)
            BinOp.Sub -> EvalValue(l.value.subtract(r.value, ctx), l.exact && r.exact)
            BinOp.Mul -> EvalValue(l.value.multiply(r.value, ctx), l.exact && r.exact)
            BinOp.Div -> divide(l, r)
            BinOp.Mod -> {
                if (r.value.signum() == 0) throw evalError(ErrorKind.DivisionByZero, EngineErrorKeysCalculator.EVAL_REMAINDER_ZERO, "Cannot take the remainder with a zero divisor")
                EvalValue(exactRemainder(l.value, r.value), l.exact && r.exact)
            }
            BinOp.Pow -> power(l, r)
        }
    }

    private fun divide(l: EvalValue, r: EvalValue): EvalValue {
        if (r.value.signum() == 0) throw evalError(ErrorKind.DivisionByZero, EngineErrorKeysCalculator.EVAL_DIVISION_BY_ZERO, "Division by zero")
        val exact = try {
            EvalValue(l.value.divide(r.value), l.exact && r.exact)
        } catch (_: ArithmeticException) {
            EvalValue(l.value.divide(r.value, ctx), false)
        }
        return exact
    }

    private fun exactRemainder(a: BigDecimal, b: BigDecimal): BigDecimal = a.remainder(b, ctx)

    private fun power(base: EvalValue, exponent: EvalValue): EvalValue {
        val b = base.value
        val e = exponent.value
        val strippedExponent = e.stripTrailingZeros()
        val isIntegerExponent = strippedExponent.scale() <= 0
        if (isIntegerExponent) {
            // Check the decimal magnitude before materialising a BigInteger:
            // a value such as 1e999999 has a one-digit unscaled value but
            // toBigInteger() would allocate a million digits.
            requireBoundedInteger(strippedExponent, EngineErrorKeysCalculator.EVAL_EXPONENT_TOO_LARGE, "Exponent is too large")
            val ei = strippedExponent.toBigInteger()
            if (b.signum() == 0) {
                return when {
                    ei.signum() == 0 -> throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_ZERO_TO_ZERO, "0^0 is undefined")
                    ei.signum() < 0 -> throw evalError(ErrorKind.DivisionByZero, EngineErrorKeysCalculator.EVAL_ZERO_NEGATIVE_POWER, "0 raised to a negative power is undefined")
                    else -> EvalValue(BigDecimal.ZERO, true)
                }
            }
            val absExp = ei.abs()
            // Guard for memory/time: estimated result digits.
            val baseDigits = b.precision().coerceAtLeast(1) + 2
            val estimatedDigits = absExp.toDouble() * baseDigits
            if (estimatedDigits <= 20_000 && absExp <= BigInteger.valueOf(50_000)) {
                val expInt = ei.toInt()
                return if (expInt >= 0) {
                    EvalValue(b.pow(expInt), base.exact && exponent.exact)
                } else {
                    val positive = b.pow(-expInt)
                    divide(EvalValue(BigDecimal.ONE, true), EvalValue(positive, base.exact && exponent.exact))
                }
            }
            // Too large to compute exactly: fall through to floating point.
        }
        if (b.signum() < 0) {
            throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_NEGATIVE_NONINTEGER_POWER, "A negative number cannot be raised to a non-integer power (no real result)")
        }
        val result = b.toDouble().pow(e.toDouble())
        return inexactOrThrow(result, "Power result is not representable", EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE)
    }

    private fun factorial(v: EvalValue): EvalValue {
        val n = v.value.stripTrailingZeros()
        if (n.scale() > 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_FACTORIAL_INTEGER, "Factorial requires an integer")
        if (n.signum() < 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_FACTORIAL_NONNEGATIVE, "Factorial requires a non-negative integer")
        // The bound is checked on the decimal representation first, so a
        // huge exponent is rejected before toBigInteger() allocates anything.
        requireBoundedInteger(n, EngineErrorKeysCalculator.EVAL_FACTORIAL_TOO_LARGE, "Factorial larger than 10000! is not supported")
        val ni = n.toBigInteger()
        if (ni > BigInteger.valueOf(10_000)) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_FACTORIAL_TOO_LARGE, "Factorial larger than 10000! is not supported")
        }
        var acc = BigInteger.ONE
        var i = 2
        val limit = ni.toInt()
        while (i <= limit) {
            acc = acc.multiply(BigInteger.valueOf(i.toLong()))
            i++
        }
        return EvalValue(BigDecimal(acc), v.exact)
    }

    // ------------------------------------------------------------- functions

    private fun evalCall(node: Expr.Call): EvalValue {
        val args = node.args.map { eval(it) }
        val d = args.map { it.value.toDouble() }
        val allExact = args.all { it.exact }
        fun inexact(x: Double, what: String = node.name): EvalValue =
            inexactOrThrow(x, "\"${what}\" result is not representable", EngineErrorKeysCalculator.EVAL_FUNCTION_NOT_REPRESENTABLE, what)
        fun require(condition: Boolean, key: String, message: String, vararg args: Any) {
            if (!condition) throw evalError(ErrorKind.Domain, key, message, *args)
        }

        return when (node.name) {
            "sin", "cos", "tan" -> {
                val k = TrigTable.niceIndex(args[0].value, angleMode)
                val nice = if (k != null) TrigTable.eval(node.name, k) else null
                when {
                    nice != null -> EvalValue(nice.first, nice.second)
                    k != null -> throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_TAN_UNDEFINED, "tan is undefined at 90° + k·180°")
                    else -> when (node.name) {
                        "sin" -> inexact(sin(toRadians(d[0])))
                        "cos" -> inexact(cos(toRadians(d[0])))
                        else -> inexact(tan(toRadians(d[0])))
                    }
                }
            }
            "csc" -> {
                // A non-null table entry means "nice angle", not "zero sine":
                // only sin = 0 (0°, 180°, …) is excluded.
                val niceSin = niceOrNull("sin", args[0])
                if (niceSin?.signum() == 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_CSC_UNDEFINED, "csc is undefined when sin is zero")
                require(sin(toRadians(d[0])) != 0.0, EngineErrorKeysCalculator.EVAL_CSC_UNDEFINED, "csc is undefined when sin is zero")
                inexact(1.0 / sin(toRadians(d[0])))
            }
            "sec" -> {
                require(cos(toRadians(d[0])) != 0.0, EngineErrorKeysCalculator.EVAL_SEC_UNDEFINED, "sec is undefined when cos is zero")
                inexact(1.0 / cos(toRadians(d[0])))
            }
            "cot" -> {
                require(tan(toRadians(d[0])) != 0.0, EngineErrorKeysCalculator.EVAL_COT_UNDEFINED, "cot is undefined when tan is zero")
                inexact(1.0 / tan(toRadians(d[0])))
            }
            "asin" -> {
                require(d[0] in -1.0..1.0, EngineErrorKeysCalculator.EVAL_ASIN_RANGE, "asin requires a value between −1 and 1")
                angleResult(asin(d[0]))
            }
            "acos" -> {
                require(d[0] in -1.0..1.0, EngineErrorKeysCalculator.EVAL_ACOS_RANGE, "acos requires a value between −1 and 1")
                angleResult(acos(d[0]))
            }
            "atan" -> angleResult(atan(d[0]))
            "atan2" -> angleResult(atan2(d[0], d[1]))
            "sinh" -> inexact(sinh(d[0]))
            "cosh" -> inexact(cosh(d[0]))
            "tanh" -> inexact(tanh(d[0]))
            "asinh" -> inexact(asinh(d[0]))
            "acosh" -> {
                require(d[0] >= 1.0, EngineErrorKeysCalculator.EVAL_ACOSH_RANGE, "acosh requires a value ≥ 1")
                inexact(acosh(d[0]))
            }
            "atanh" -> {
                require(d[0] > -1.0 && d[0] < 1.0, EngineErrorKeysCalculator.EVAL_ATANH_RANGE, "atanh requires a value between −1 and 1")
                inexact(atanh(d[0]))
            }
            "ln" -> {
                require(d[0] > 0, EngineErrorKeysCalculator.EVAL_LN_POSITIVE, "ln requires a positive value")
                inexact(ln(d[0]))
            }
            "log" -> {
                if (args.size == 1) {
                    require(d[0] > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                    inexact(log10(d[0]))
                } else {
                    require(d[0] > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                    require(d[1] > 0 && d[1] != 1.0, EngineErrorKeysCalculator.EVAL_LOG_BASE, "log base must be positive and not equal to 1")
                    inexact(ln(d[0]) / ln(d[1]))
                }
            }
            "log10" -> {
                require(d[0] > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                inexact(log10(d[0]))
            }
            "log2" -> {
                require(d[0] > 0, EngineErrorKeysCalculator.EVAL_LOG2_POSITIVE, "log2 requires a positive value")
                inexact(ln(d[0]) / ln(2.0))
            }
            "exp" -> inexact(exp(d[0]))
            // These share `power()` with the ^ operator, so domain checks,
            // exactness and overflow limits cannot drift between spellings.
            "sqr" -> power(args[0], EvalValue(BigDecimal.valueOf(2), true))
            "cube" -> power(args[0], EvalValue(BigDecimal.valueOf(3), true))
            "pow" -> power(args[0], args[1])
            "sqrt" -> {
                require(d[0] >= 0, EngineErrorKeysCalculator.EVAL_SQRT_NONNEGATIVE, "sqrt requires a non-negative value")
                rootExactOrInexact(args[0].value, 2)
            }
            "cbrt" -> rootExactOrInexact(args[0].value, 3)
            "root" -> {
                val n = d[1].roundToLong()
                require(n != 0L, EngineErrorKeysCalculator.EVAL_ROOT_DEGREE_ZERO, "root degree must not be zero")
                val negative = args[0].value.signum() < 0
                require(!negative || n % 2 != 0L, EngineErrorKeysCalculator.EVAL_EVEN_ROOT_NONNEGATIVE, "Even root requires a non-negative value")
                when {
                    n == 1L -> args[0]
                    n in 2L..EvalLimits.MAX_EXACT_ROOT_DEGREE.toLong() -> {
                        // Perfect powers are exact (root(16, 4) = 2); genuinely
                        // irrational roots keep the approximate flag.
                        val magnitude = rootExactOrInexact(args[0].value.abs(), n.toInt())
                        if (negative) EvalValue(magnitude.value.negate(), magnitude.exact) else magnitude
                    }
                    else -> {
                        // Very large or negative indices: no bounded exactness
                        // check, so the result stays approximate as before.
                        val result = if (negative) -(-d[0]).pow(1.0 / n) else d[0].pow(1.0 / n)
                        inexact(result)
                    }
                }
            }
            "abs" -> EvalValue(args[0].value.abs(), args[0].exact)
            "sign" -> EvalValue(BigDecimal(args[0].value.signum()), args[0].exact)
            "floor" -> {
                requireRoundingScaleSafe(args[0].value)
                EvalValue(args[0].value.setScale(0, RoundingMode.FLOOR), args[0].exact)
            }
            "ceil" -> {
                requireRoundingScaleSafe(args[0].value)
                EvalValue(args[0].value.setScale(0, RoundingMode.CEILING), args[0].exact)
            }
            "round" -> {
                // Validate before toInt(): roundToLong() silently saturates and
                // toInt() would truncate again, so neither is safe here.
                val rawDigits = if (args.size == 2) args[1].value.stripTrailingZeros() else BigDecimal.ZERO
                if (rawDigits.scale() > 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_ROUND_DIGITS_INTEGER, "round requires an integer number of digits")
                if (rawDigits.abs() > BigDecimal.valueOf(EvalLimits.MAX_ROUND_DIGITS.toLong())) {
                    throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_ROUND_DIGITS_RANGE, "round digits must be between −1000 and 1000")
                }
                val digits = rawDigits.toInt()
                requireRoundingScaleSafe(args[0].value)
                EvalValue(args[0].value.setScale(digits, RoundingMode.HALF_UP), args[0].exact)
            }
            "fact" -> factorial(args[0])
            "ncr" -> combinations(args[0], args[1], ordered = false)
            "npr" -> combinations(args[0], args[1], ordered = true)
            "gcd" -> {
                val a = requireInteger(args[0], "gcd")
                val b = requireInteger(args[1], "gcd")
                EvalValue(BigDecimal(a.gcd(b)), allExact)
            }
            "lcm" -> {
                val a = requireInteger(args[0], "lcm")
                val b = requireInteger(args[1], "lcm")
                if (a.signum() == 0 || b.signum() == 0) EvalValue(BigDecimal.ZERO, allExact)
                else EvalValue(BigDecimal(a.divide(a.gcd(b)).multiply(b).abs()), allExact)
            }
            "min" -> args.minBy { it.value }
            "max" -> args.maxBy { it.value }
            "hypot" -> inexact(hypot(d[0], d[1]))
            "deg" -> EvalValue(args[0].value.multiply(BigDecimal(180), ctx).divide(Consts.PI, ctx), false)
            "rad" -> EvalValue(args[0].value.multiply(Consts.PI, ctx).divide(BigDecimal(180), ctx), false)
            else -> throw evalError(ErrorKind.Syntax, EngineErrorKeysCalculator.EVAL_UNKNOWN_FUNCTION, "Unknown function \"${node.name}\"", node.name)
        }
    }

    /**
     * Rejects a whole-valued decimal whose magnitude needs more digits than we
     * are willing to allocate, without constructing a [BigInteger] first.
     * `BigDecimal("1e999999")` has scale −999999 and precision 1; its decimal
     * magnitude is `precision − scale` digits.
     */
    private fun requireBoundedInteger(value: BigDecimal, key: String, message: String, vararg args: Any) {
        val magnitudeDigits = value.precision().toLong() - value.scale().toLong()
        if (magnitudeDigits > EvalLimits.MAX_INTEGER_DIGITS.toLong()) {
            throw evalError(ErrorKind.Overflow, key, message, *args)
        }
    }

    /** Rejects values whose trailing zeroes would have to be materialised. */
    private fun requireRoundingScaleSafe(value: BigDecimal) {
        if (value.scale() < -EvalLimits.MAX_SCALE) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_ROUND_TOO_LARGE, "Value is too large to round")
        }
    }

    private fun requireInteger(v: EvalValue, fn: String): BigInteger {
        val stripped = v.value.stripTrailingZeros()
        if (stripped.scale() > 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_REQUIRES_INTEGER, "$fn requires integer arguments", fn)
        requireBoundedInteger(stripped, EngineErrorKeysCalculator.EVAL_INTEGER_TOO_LARGE, "Integer argument is too large")
        return stripped.toBigInteger()
    }

    private fun combinations(nVal: EvalValue, rVal: EvalValue, ordered: Boolean): EvalValue {
        val n = requireInteger(nVal, if (ordered) "nPr" else "nCr")
        val r = requireInteger(rVal, if (ordered) "nPr" else "nCr")
        if (n.signum() < 0 || r.signum() < 0) {
            throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_NCR_NONNEGATIVE, "n and r must be non-negative integers")
        }
        if (r > n) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_R_EXCEEDS_N, "r must not exceed n")
        if (n > BigInteger.valueOf(1_000_000)) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_N_TOO_LARGE, "n is too large (limit 1,000,000)")
        }
        val k = if (ordered) r else minOf(r, n.subtract(r))
        // n alone is not enough: nCr(1000000, 500000) is a 15-character input
        // with an astronomical result and would run for a very long time.
        if (k > BigInteger.valueOf(EvalLimits.MAX_COMBINATION_K.toLong())) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_TERMS_LIMIT, "Too many terms to compute exactly (limit 10000)")
        }
        var result = BigInteger.ONE
        var i = 0
        val kInt = k.toInt()
        while (i < kInt) {
            result = result.multiply(n.subtract(BigInteger.valueOf(i.toLong())))
            i++
            if (!ordered) result = result.divide(BigInteger.valueOf(i.toLong()))
            if (result.bitLength() > 1_000_000) {
                throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_RESULT_TOO_LARGE, "The result is too large to compute")
            }
        }
        return EvalValue(BigDecimal(result), nVal.exact && rVal.exact)
    }

    /**
     * Real n-th root of a non-negative [value], shared by `sqrt`, `cbrt` and
     * `root`. The floating-point candidate is verified by raising it back to
     * [degree], so perfect integer and rational powers are returned exactly and
     * the UI does not mislabel them with "≈".
     */
    private fun rootExactOrInexact(value: BigDecimal, degree: Int): EvalValue {
        val d = value.toDouble()
        val result = when (degree) {
            2 -> sqrt(d)
            3 -> cbrt(d)
            else -> d.pow(1.0 / degree)
        }
        if (!result.isFinite()) throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_ROOT_NOT_REPRESENTABLE, "Root result is not representable")
        val roundedValue = value.round(MathContext(30, RoundingMode.HALF_UP))
        fun isExact(candidate: BigDecimal): Boolean = try {
            candidate.pow(degree).round(MathContext(30, RoundingMode.HALF_UP))
                .compareTo(roundedValue) == 0
        } catch (_: ArithmeticException) {
            false
        }
        val raw = BigDecimal.valueOf(result)
        if (isExact(raw)) return EvalValue(raw.stripTrailingZeros(), true)
        // A perfect power can land one ulp off (e.g. pow(27, 1/3) =
        // 3.0000000000000004). Try the short decimal before calling it inexact.
        val snapped = raw.round(MathContext(15, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (snapped != raw && isExact(snapped)) return EvalValue(snapped, true)
        return EvalValue(raw, false)
    }

    private fun isTanUndefined(x: BigDecimal): Boolean = false

    /** Convenience for the nice-angle table used by reciprocal functions. */
    private fun niceOrNull(name: String, arg: EvalValue): BigDecimal? {
        val k = TrigTable.niceIndex(arg.value, angleMode) ?: return null
        return TrigTable.eval(name, k)?.first
    }

    /**
     * Inverse trig results are angles. In degree-based modes the value is
     * snapped to the nearest half degree when it is within 1e-9 of it, which
     * turns 30.000000000000004 into exactly 30.
     */
    private fun angleResult(radians: Double): EvalValue = when (angleMode) {
        AngleMode.RAD -> inexactOrThrow(radians, "Angle result is not representable", EngineErrorKeysCalculator.EVAL_ANGLE_NOT_REPRESENTABLE)
        else -> {
            val converted = BigDecimal.valueOf(fromRadians(radians))
            val twice = converted.multiply(BigDecimal(2), MathContext(40)).setScale(0, RoundingMode.HALF_UP)
            val snapped = twice.divide(BigDecimal(2), MathContext(40)).stripTrailingZeros()
            if (converted.subtract(snapped).abs() <= BigDecimal("1e-9")) {
                EvalValue(snapped, true)
            } else {
                EvalValue(converted, false)
            }
        }
    }

    private fun toRadians(x: Double): Double = when (angleMode) {
        AngleMode.DEG -> Math.toRadians(x)
        AngleMode.GRAD -> x * Math.PI / 200.0
        AngleMode.RAD -> x
    }

    private fun fromRadians(x: Double): Double = when (angleMode) {
        AngleMode.DEG -> Math.toDegrees(x)
        AngleMode.GRAD -> x * 200.0 / Math.PI
        AngleMode.RAD -> x
    }

    private fun inexactOrThrow(x: Double, message: String, key: String, vararg args: Any): EvalValue {
        if (x.isNaN()) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_NOT_A_NUMBER, "The result is not a number")
        if (x.isInfinite()) throw evalError(ErrorKind.Overflow, key, message, *args)
        return EvalValue(BigDecimal.valueOf(x), false)
    }
}
