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
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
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
            // Reduce mod the full turn in BigDecimal space FIRST (02-3/02-10):
            // dividing a >40-digit angle by 15 under a fixed MathContext(40)
            // rounds away the low-order digits that decide the step, whereas
            // remainder(360) is exact for every operand already materialised.
            AngleMode.DEG -> x.remainder(BigDecimal(360))
                .divide(BigDecimal(15), MathContext(40))
            AngleMode.GRAD -> x.remainder(BigDecimal(400))
                .multiply(BigDecimal(3), MathContext(40))
                .divide(BigDecimal(50), MathContext(40))
            AngleMode.RAD -> {
                // 2π must be known to a precision that grows with the
                // argument: a truncated π shifts the reduced angle by
                // roughly |x|·(π error), which swamps the step tolerance
                // once |x| is around 10^20 or more with the 35-digit Consts.PI.
                val tau = tauFor(neededPiPrecision(x))
                val mc = MathContext(maxOf(40, tau.precision() + 2))
                x.remainder(tau).divide(tau.divide(BigDecimal(24), mc), mc)
            }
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

    /** Digits of π needed so reducing [x] mod 2π keeps ~20 correct digits. */
    fun neededPiPrecision(x: BigDecimal): Int {
        val stripped = x.stripTrailingZeros()
        val magnitudeDigits = (stripped.precision() - stripped.scale()).coerceAtLeast(1)
        return magnitudeDigits + 20
    }

    @Volatile
    private var cachedTau: BigDecimal? = null

    /** 2π to at least [needed] significant digits; Consts.TAU when that suffices. */
    fun tauFor(needed: Int): BigDecimal {
        if (needed <= Consts.TAU.precision()) return Consts.TAU
        val cached = cachedTau
        if (cached != null && cached.precision() >= needed) return cached
        val mc = MathContext(needed + 5, RoundingMode.HALF_UP)
        val computed = piMachin(mc).multiply(BigDecimal(2), mc)
        cachedTau = computed
        return computed
    }

    /** π by Machin's formula 16·atan(1/5) − 4·atan(1/239) at [mc] precision. */
    private fun piMachin(mc: MathContext): BigDecimal {
        fun arctanInv(q: Long): BigDecimal {
            val threshold = BigDecimal(BigInteger.ONE, mc.precision + 2)
            val qSquared = BigDecimal.valueOf(q * q)
            var term = BigDecimal.ONE.divide(BigDecimal.valueOf(q), mc)
            var sum = term
            var k = 1L
            while (k < 10_000_000L) {
                term = term
                    .multiply(BigDecimal.valueOf(-(2 * k - 1)), mc)
                    .divide(BigDecimal.valueOf(2 * k + 1), mc)
                    .divide(qSquared, mc)
                sum = sum.add(term, mc)
                if (term.abs().compareTo(threshold) < 0) break
                k++
            }
            return sum
        }
        return arctanInv(5).multiply(BigDecimal(16), mc)
            .subtract(arctanInv(239).multiply(BigDecimal(4), mc), mc)
    }

    /**
     * Angle in radians, already reduced in BigDecimal space (02-3). Converting
     * a huge angle to Double first destroys its low-order digits once the
     * spacing of doubles exceeds 1°/1 rad; reducing mod 360°/400 grad/2π
     * first is exact for DEG/GRAD and (with [tauFor]) accurate for RAD.
     */
    fun reducedRadians(x: BigDecimal, mode: AngleMode): Double = when (mode) {
        AngleMode.DEG -> Math.toRadians(x.remainder(BigDecimal(360)).toDouble())
        AngleMode.GRAD -> x.remainder(BigDecimal(400)).toDouble() * Math.PI / 200.0
        AngleMode.RAD -> x.remainder(tauFor(neededPiPrecision(x))).toDouble()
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
            // 02-8: negation never rounds, so no context (negate(ctx) would
            // silently round a >34-digit exact value yet keep exact = true).
            UnOp.Neg -> eval(node.operand).let { EvalValue(it.value.negate(), it.exact) }
        }
        is Expr.Postfix -> evalPostfix(node)
        is Expr.Binary -> evalBinary(node)
        is Expr.Call -> evalCall(node)
    }

    // ------------------------------------------------------------- operators

    private fun evalPostfix(node: Expr.Postfix): EvalValue = when (node.op) {
        PostOp.Percent -> {
            val v = eval(node.operand)
            // 02-8: dividing by 100 always terminates, so it stays exact.
            EvalValue(v.value.divide(BigDecimal(100)), v.exact)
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
            val delta = left.value.multiply(pct.value).divide(BigDecimal(100))
            val value = if (node.op == BinOp.Add) left.value.add(delta) else left.value.subtract(delta)
            return EvalValue(value, left.exact && pct.exact)
        }

        val l = eval(node.left)
        val r = eval(node.right)
        return when (node.op) {
            // 02-8: unbounded add/subtract. The ctx versions silently round
            // to 34 digits, so (10^40+1)-10^40 collapsed to 0 while still
            // claiming exact = true. Operands are already materialised.
            BinOp.Add -> EvalValue(l.value.add(r.value), l.exact && r.exact)
            BinOp.Sub -> EvalValue(l.value.subtract(r.value), l.exact && r.exact)
            BinOp.Mul -> multiplyValues(l, r)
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

    // 02-8: product size guard — beyond 20,000 combined digits fall back to
    // the 34-digit context and report inexact instead of materialising an
    // ever-growing exact product through repeated multiplication.
    private fun multiplyValues(l: EvalValue, r: EvalValue): EvalValue {
        val combinedDigits = l.value.precision().toLong() + r.value.precision().toLong()
        return if (combinedDigits > 20_000L) {
            EvalValue(l.value.multiply(r.value, ctx), false)
        } else {
            EvalValue(l.value.multiply(r.value), l.exact && r.exact)
        }
    }

    // 02-6: unbounded remainder. remainder(b, ctx) throws ArithmeticException
    // ("Division impossible") once the integral quotient needs more than
    // ctx.precision digits, e.g. 10^40 mod 97, and was mapped to Overflow.
    private fun exactRemainder(a: BigDecimal, b: BigDecimal): BigDecimal = a.remainder(b)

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
            val exactFlags = base.exact && exponent.exact
            // 02-7: trivial bases are exact for every integer exponent, however
            // large. Without this the guard below rejects (-1)^100001 and the
            // fall-through misreports it as a fractional power of a negative base.
            if (b.compareTo(BigDecimal.ONE) == 0) return EvalValue(BigDecimal.ONE, exactFlags)
            if (b.compareTo(BigDecimal.ONE.negate()) == 0) {
                val v = if (absExp.testBit(0)) BigDecimal.ONE.negate() else BigDecimal.ONE
                return EvalValue(v, exactFlags)
            }
            // 02-7: powers of ten (stripped unscaled value ±1, so b = ±10^m)
            // are a single scale adjustment, e.g. 10^7000 = 1E7000 exactly.
            // The old precision+2 estimate charged 4 digits per unit for base
            // 10 and pushed it into the overflowing double path.
            val strippedBase = b.stripTrailingZeros()
            if (strippedBase.unscaledValue().abs() == BigInteger.ONE) {
                val tenExponent = BigInteger.valueOf(strippedBase.scale().toLong()).multiply(ei).negate()
                if (tenExponent.abs() > BigInteger.valueOf(1_000_000)) {
                    throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE, "Power result is not representable")
                }
                val tenResult = BigDecimal(BigInteger.ONE, -tenExponent.toInt())
                val negative = strippedBase.signum() < 0 && absExp.testBit(0)
                return EvalValue(if (negative) tenResult.negate() else tenResult, exactFlags)
            }
            // Guard for memory/time: estimated result digits. The stripped
            // precision is what pow() actually multiplies (10 -> 1 digit), so
            // 2^-7000 and friends stay on the exact path (02-7).
            val estimatedDigits = absExp.toDouble() * strippedBase.precision().coerceAtLeast(1)
            if (estimatedDigits <= 20_000 && absExp <= BigInteger.valueOf(50_000)) {
                val expInt = ei.toInt()
                return if (expInt >= 0) {
                    EvalValue(b.pow(expInt), exactFlags)
                } else {
                    val positive = b.pow(-expInt)
                    divide(EvalValue(BigDecimal.ONE, true), EvalValue(positive, exactFlags))
                }
            }
            // 02-7: too large to compute exactly, but the exponent IS an
            // integer. Stay in this branch: a negative base is Overflow (the
            // result is huge or tiny but real), never the non-integer Domain
            // error; a positive base gets a BigDecimal approximation whose
            // magnitude is decided before any double conversion.
            if (b.signum() < 0) {
                throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE, "Power result is not representable")
            }
            return integerPowerApprox(b, ei)
        }
        // Non-integer exponent (02-7): 0 to a negative fractional power is a
        // division by zero, matching the integer case above, not Overflow.
        if (b.signum() == 0) {
            if (e.signum() < 0) throw evalError(ErrorKind.DivisionByZero, EngineErrorKeysCalculator.EVAL_ZERO_NEGATIVE_POWER, "0 raised to a negative power is undefined")
            return EvalValue(BigDecimal.ZERO, base.exact && exponent.exact)
        }
        if (b.signum() < 0) {
            throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_NEGATIVE_NONINTEGER_POWER, "A negative number cannot be raised to a non-integer power (no real result)")
        }
        val baseDouble = b.toDouble()
        val exponentDouble = e.toDouble()
        val result = baseDouble.pow(exponentDouble)
        if (result.isFinite() && result != 0.0 && baseDouble >= 2.2250738585072014e-308 && exponentDouble.isFinite()) {
            return inexactOrThrow(result, "Power result is not representable", EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE)
        }
        // Double pow under/overflowed (or the base underflowed to a subnormal
        // double): decide the magnitude in BigDecimal space (02-7/02-9).
        return EvalValue(scaledPositivePower(b, e), false)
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

    // ------------------------------------------------- scaled-range helpers
    // 02-9 (and 02-7): values outside the Double range are decomposed as
    // mantissa × 10^exponent10 so ln/log/exp/root/power keep working for
    // BigDecimal results such as 1e400 that toDouble() turns into ∞ or 0.

    private fun decimalExponent10(x: BigDecimal): Int {
        val s = x.stripTrailingZeros()
        return s.precision() - s.scale() - 1
    }

    private fun lnScaledPositive(x: BigDecimal): Double {
        val s = x.stripTrailingZeros()
        val exp10 = s.precision() - s.scale() - 1
        val mantissa = s.scaleByPowerOfTen(-exp10).toDouble()
        return ln(mantissa) + exp10 * ln(10.0)
    }

    private fun log10ScaledPositive(x: BigDecimal): Double {
        val s = x.stripTrailingZeros()
        val exp10 = s.precision() - s.scale() - 1
        val mantissa = s.scaleByPowerOfTen(-exp10).toDouble()
        return log10(mantissa) + exp10.toDouble()
    }

    /**
     * ln(x) near 1 in BigDecimal via ln(x) = 2*atanh((x-1)/(x+1)): the Double
     * path rounds 1+1e-17 to exactly 1.0 and returns 0, which then divides by
     * zero in log(value, base) (02-11).
     */
    private fun lnNearOne(x: BigDecimal): Double {
        val mc = MathContext(40)
        val y = x.subtract(BigDecimal.ONE).divide(x.add(BigDecimal.ONE), mc)
        val ySquared = y.multiply(y, mc)
        var term = y
        var sum = y
        var k = 1L
        while (k < 10000L) {
            term = term.multiply(ySquared, mc)
            val add = term.divide(BigDecimal.valueOf(2 * k + 1), mc)
            sum = sum.add(add, mc)
            if (add.abs().compareTo(BigDecimal("1e-42")) < 0) break
            k++
        }
        return sum.multiply(BigDecimal(2), mc).toDouble()
    }

    private fun nearOne(x: BigDecimal): Boolean =
        x.subtract(BigDecimal.ONE).abs().compareTo(BigDecimal("1e-6")) < 0

    /** ln(x) for x > 0: direct Double path in the safe range, scaled outside it. */
    private fun lnValue(x: BigDecimal): Double {
        if (nearOne(x)) return lnNearOne(x)
        val d = x.toDouble()
        val exp10 = decimalExponent10(x)
        return if (!d.isFinite() || d <= 0.0 || exp10 > 300 || exp10 < -300) lnScaledPositive(x) else ln(d)
    }

    /** log10(x) for x > 0: direct Double path in the safe range, scaled outside it. */
    private fun log10Value(x: BigDecimal): Double {
        if (nearOne(x)) return lnNearOne(x) / ln(10.0)
        val d = x.toDouble()
        val exp10 = decimalExponent10(x)
        return if (!d.isFinite() || d <= 0.0 || exp10 > 300 || exp10 < -300) log10ScaledPositive(x) else log10(d)
    }

    /**
     * exp(x) in BigDecimal: halve the argument until its Taylor series is
     * negligible at 34 digits, then square back up. Handles exp(1000) and
     * exp(-1000), which a Double turns into Infinity and 0. Results needing
     * more than about 10^6 decimal digits throw Overflow (documented bound);
     * tiny results beyond that bound underflow to an inexact 0.
     */
    private fun expBigDecimal(x: BigDecimal, what: String): BigDecimal {
        val limit = BigDecimal("2302585.092994046") // ln(10) × 10^6
        if (x.compareTo(limit) > 0) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_FUNCTION_NOT_REPRESENTABLE, "\"$what\" result is not representable", what)
        }
        if (x.compareTo(limit.negate()) < 0) return BigDecimal.ZERO
        if (x.signum() < 0) return BigDecimal.ONE.divide(expBigDecimal(x.negate(), what), ctx)
        val xd = x.toDouble()
        var squares = 0
        var divisor = 1L
        while (xd / divisor.toDouble() > 0.01) {
            divisor *= 2
            squares++
        }
        val reduced = x.divide(BigDecimal.valueOf(divisor), ctx)
        var sum = BigDecimal.ONE
        var term = BigDecimal.ONE
        var k = 1
        val epsilon = BigDecimal(BigInteger.ONE, 40)
        while (k <= 200) {
            term = term.multiply(reduced, ctx).divide(BigDecimal.valueOf(k.toLong()), ctx)
            sum = sum.add(term, ctx)
            if (term.abs().compareTo(epsilon) < 0) break
            k++
        }
        repeat(squares) { sum = sum.multiply(sum, ctx) }
        return sum
    }

    /** b^e for b > 0 via log10 magnitude, used when Double pow cannot represent it. */
    private fun scaledPositivePower(b: BigDecimal, e: BigDecimal): BigDecimal {
        val log10Result = e.multiply(BigDecimal.valueOf(log10ScaledPositive(b)), ctx)
        if (log10Result.compareTo(BigDecimal.valueOf(1_000_000)) > 0) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE, "Power result is not representable")
        }
        if (log10Result.compareTo(BigDecimal.valueOf(-1_000_000)) < 0) return BigDecimal.ZERO
        val expArg = log10Result.multiply(BigDecimal.valueOf(ln(10.0)), ctx)
        return expBigDecimal(expArg, "pow")
    }

    /** Integer power beyond the exact guard, positive base only (see power()). */
    private fun integerPowerApprox(b: BigDecimal, ei: BigInteger): EvalValue {
        val log10Result = BigDecimal(ei).multiply(BigDecimal.valueOf(log10ScaledPositive(b)), ctx)
        if (log10Result.compareTo(BigDecimal.valueOf(1_000_000)) > 0) {
            throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE, "Power result is not representable")
        }
        if (log10Result.compareTo(BigDecimal.valueOf(-1_000_000)) < 0) return EvalValue(BigDecimal.ZERO, false)
        val absExp = ei.abs()
        if (absExp <= BigInteger.valueOf(Int.MAX_VALUE.toLong())) {
            val expInt = ei.toInt()
            return try {
                if (expInt >= 0) {
                    EvalValue(b.pow(expInt, ctx), false)
                } else {
                    val positive = b.pow(-expInt, ctx)
                    EvalValue(BigDecimal.ONE.divide(positive, ctx), false)
                }
            } catch (_: ArithmeticException) {
                if (log10Result.signum() > 0) {
                    throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE, "Power result is not representable")
                } else {
                    EvalValue(BigDecimal.ZERO, false)
                }
            }
        }
        return EvalValue(scaledPositivePower(b, BigDecimal(ei)), false)
    }

    private fun sinhValue(x: BigDecimal, xd: Double): EvalValue {
        if (xd.isFinite() && abs(xd) <= 700.0) {
            return inexactOrThrow(sinh(xd), "\"sinh\" result is not representable", EngineErrorKeysCalculator.EVAL_FUNCTION_NOT_REPRESENTABLE, "sinh")
        }
        val e = expBigDecimal(x.abs(), "sinh")
        val inv = BigDecimal.ONE.divide(e, ctx)
        val diff = e.subtract(inv, ctx).divide(BigDecimal(2), ctx)
        return EvalValue(if (x.signum() < 0) diff.negate() else diff, false)
    }

    private fun coshValue(x: BigDecimal, xd: Double): EvalValue {
        if (xd.isFinite() && abs(xd) <= 700.0) {
            return inexactOrThrow(cosh(xd), "\"cosh\" result is not representable", EngineErrorKeysCalculator.EVAL_FUNCTION_NOT_REPRESENTABLE, "cosh")
        }
        val e = expBigDecimal(x.abs(), "cosh")
        val inv = BigDecimal.ONE.divide(e, ctx)
        return EvalValue(e.add(inv, ctx).divide(BigDecimal(2), ctx), false)
    }

    private fun hypotValue(x: BigDecimal, y: BigDecimal): EvalValue {
        // 02-14: go through the verified square root of x^2+y^2 (exact
        // BigDecimal sum), so perfect squares such as hypot(3,4) = 5 are
        // flagged exact instead of ≈5, and out-of-Double-range inputs use
        // the scaled candidate inside rootExactOrInexact.
        val sumSquares = x.multiply(x).add(y.multiply(y))
        return rootExactOrInexact(sumSquares, 2)
    }

    /**
     * Log result with a *verified* exact-integer fast path (02-14): the
     * candidate exponent is the nearest integer to the Double result, and
     * it is accepted only after re-powering in BigDecimal proves
     * base^n == x exactly (or base^-n * x == 1). Near-integer snapping
     * alone could mislabel results; the proof cannot. Inputs whose
     * candidate is too large to verify cheaply stay inexact.
     */
    private fun logExactOrInexact(x: BigDecimal, base: BigDecimal, result: Double): EvalValue {
        if (x.compareTo(BigDecimal.ONE) == 0) return EvalValue(BigDecimal.ZERO, true)
        if (!result.isFinite()) return EvalValue(BigDecimal.valueOf(result), false)
        val inexact = EvalValue(BigDecimal.valueOf(result), false)
        val candidate = BigDecimal.valueOf(result).setScale(0, RoundingMode.HALF_UP)
        if (candidate.abs().compareTo(BigDecimal.valueOf(100_000L)) > 0) return inexact
        val n = candidate.toInt()
        // Bound the work of the verification power (digits of base^n).
        if (n.toLong().let { if (it < 0) -it else it } * base.precision().toLong() > 200_000L) return inexact
        val verified = try {
            if (n >= 0) {
                base.pow(n).compareTo(x) == 0
            } else {
                base.pow(-n).multiply(x).compareTo(BigDecimal.ONE) == 0
            }
        } catch (_: ArithmeticException) {
            false
        }
        return if (verified) EvalValue(BigDecimal.valueOf(n.toLong()), true) else inexact
    }

    /** Scaled n-th root candidate for values outside the Double range. */
    private fun scaledRootCandidate(value: BigDecimal, degree: Int): BigDecimal {
        val a = value.abs().stripTrailingZeros()
        val exp10 = a.precision() - a.scale() - 1
        val q = Math.floorDiv(exp10, degree)
        val r = exp10 - q * degree
        val mantissa = a.scaleByPowerOfTen(r - exp10).toDouble()
        val rootDouble = when (degree) {
            2 -> sqrt(mantissa)
            3 -> cbrt(mantissa)
            else -> mantissa.pow(1.0 / degree)
        }
        val candidate = BigDecimal.valueOf(rootDouble).scaleByPowerOfTen(q)
        return if (value.signum() < 0) candidate.negate() else candidate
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
                    // 02-3: reduce in BigDecimal space before converting, or
                    // huge non-nice angles lose whole radians/degrees.
                    else -> when (node.name) {
                        "sin" -> inexact(sin(TrigTable.reducedRadians(args[0].value, angleMode)))
                        "cos" -> inexact(cos(TrigTable.reducedRadians(args[0].value, angleMode)))
                        else -> inexact(tan(TrigTable.reducedRadians(args[0].value, angleMode)))
                    }
                }
            }
            "csc" -> {
                // A non-null table entry means "nice angle", not "zero sine":
                // only sin = 0 (0°, 180°, …) is excluded. At rational nice
                // angles (sin = ±1/2, ±1) the reciprocal is exact (02-14).
                val k = TrigTable.niceIndex(args[0].value, angleMode)
                val niceSin = if (k != null) TrigTable.sin(k) else null
                if (niceSin?.signum() == 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_CSC_UNDEFINED, "csc is undefined when sin is zero")
                if (k != null && niceSin != null && TrigTable.isRational(k)) {
                    EvalValue(BigDecimal.ONE.divide(niceSin, ctx), true)
                } else {
                    val sinRadians = TrigTable.reducedRadians(args[0].value, angleMode)
                    require(sin(sinRadians) != 0.0, EngineErrorKeysCalculator.EVAL_CSC_UNDEFINED, "csc is undefined when sin is zero")
                    inexact(1.0 / sin(sinRadians))
                }
            }
            "sec" -> {
                // Mirror csc: only cos = 0 (90°, 270°, …) is excluded. The
                // double check alone misses nice angles, where cos(π/2 as a
                // double) is ≈ 6.1e-17 rather than exactly zero.
                val k = TrigTable.niceIndex(args[0].value, angleMode)
                val niceCos = if (k != null) TrigTable.cos(k) else null
                if (niceCos?.signum() == 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_SEC_UNDEFINED, "sec is undefined when cos is zero")
                if (k != null && niceCos != null && TrigTable.isRational((k + 6) % 24)) {
                    EvalValue(BigDecimal.ONE.divide(niceCos, ctx), true)
                } else {
                    val cosRadians = TrigTable.reducedRadians(args[0].value, angleMode)
                    require(cos(cosRadians) != 0.0, EngineErrorKeysCalculator.EVAL_SEC_UNDEFINED, "sec is undefined when cos is zero")
                    inexact(1.0 / cos(cosRadians))
                }
            }
            "cot" -> {
                // Mirror csc: only tan = 0 (0°, 180°, …) is excluded; at
                // 90° + k·180° the table tan is undefined (null) but cot is 0.
                // The double check alone misses 180°, where tan(π as a
                // double) is ≈ −1.2e-16 rather than exactly zero. Nice cases
                // with an exact cotangent (0 at 90° multiples, ±1 at 45°
                // multiples) are flagged exact (02-14).
                val k = TrigTable.niceIndex(args[0].value, angleMode)
                val niceExactCot: EvalValue? = if (k != null) {
                    val s = TrigTable.sin(k)
                    val c = TrigTable.cos(k)
                    when {
                        s.signum() == 0 -> throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_COT_UNDEFINED, "cot is undefined when tan is zero")
                        c.signum() == 0 -> EvalValue(BigDecimal.ZERO, true)
                        s.abs().compareTo(c.abs()) == 0 ->
                            EvalValue(if (s.signum() == c.signum()) BigDecimal.ONE else BigDecimal("-1"), true)
                        else -> null
                    }
                } else null
                if (niceExactCot != null) {
                    niceExactCot
                } else {
                    val niceTan = niceOrNull("tan", args[0])
                    if (niceTan?.signum() == 0) throw evalError(ErrorKind.Domain, EngineErrorKeysCalculator.EVAL_COT_UNDEFINED, "cot is undefined when tan is zero")
                    val tanRadians = TrigTable.reducedRadians(args[0].value, angleMode)
                    require(tan(tanRadians) != 0.0, EngineErrorKeysCalculator.EVAL_COT_UNDEFINED, "cot is undefined when tan is zero")
                    inexact(1.0 / tan(tanRadians))
                }
            }
            "asin" -> {
                require(args[0].value.abs().compareTo(BigDecimal.ONE) <= 0, EngineErrorKeysCalculator.EVAL_ASIN_RANGE, "asin requires a value between −1 and 1")
                angleResult(asin(d[0]))
            }
            "acos" -> {
                require(args[0].value.abs().compareTo(BigDecimal.ONE) <= 0, EngineErrorKeysCalculator.EVAL_ACOS_RANGE, "acos requires a value between −1 and 1")
                angleResult(acos(d[0]))
            }
            "atan" -> angleResult(atan(d[0]))
            "atan2" -> angleResult(atan2(d[0], d[1]))
            "sinh" -> sinhValue(args[0].value, d[0])
            "cosh" -> coshValue(args[0].value, d[0])
            "tanh" -> inexact(tanh(d[0]))
            "asinh" -> {
                if (d[0].isFinite()) {
                    inexact(asinh(d[0]))
                } else {
                    // |x| beyond Double range: asinh(x) = sign(x)·(ln(2|x|) − ε),
                    // ε < 1/(4x²) is far below Double precision at this magnitude.
                    val magnitude = lnScaledPositive(args[0].value.abs()) + ln(2.0)
                    EvalValue(BigDecimal.valueOf(if (args[0].value.signum() < 0) -magnitude else magnitude), false)
                }
            }
            "acosh" -> {
                require(args[0].value.compareTo(BigDecimal.ONE) >= 0, EngineErrorKeysCalculator.EVAL_ACOSH_RANGE, "acosh requires a value ≥ 1")
                if (d[0].isFinite()) {
                    inexact(acosh(d[0]))
                } else {
                    EvalValue(BigDecimal.valueOf(lnScaledPositive(args[0].value) + ln(2.0)), false)
                }
            }
            "atanh" -> {
                require(args[0].value.abs().compareTo(BigDecimal.ONE) < 0, EngineErrorKeysCalculator.EVAL_ATANH_RANGE, "atanh requires a value between −1 and 1")
                val direct = atanh(d[0])
                if (direct.isFinite()) {
                    inexact(direct)
                } else {
                    // x is within 10^-16 of ±1, so the Double saturates to ±1:
                    // atanh(x) = ½·ln((1+x)/(1−x)) evaluated in BigDecimal.
                    val x = args[0].value
                    val ratio = BigDecimal.ONE.add(x).divide(BigDecimal.ONE.subtract(x), ctx)
                    EvalValue(BigDecimal.valueOf(0.5 * lnScaledPositive(ratio)), false)
                }
            }
            "ln" -> {
                require(args[0].value.signum() > 0, EngineErrorKeysCalculator.EVAL_LN_POSITIVE, "ln requires a positive value")
                // ln(1) = 0 exactly; ln(e) stays inexact because the stored
                // e constant is itself a 35-digit approximation (02-14).
                if (args[0].value.compareTo(BigDecimal.ONE) == 0) EvalValue(BigDecimal.ZERO, args[0].exact)
                else EvalValue(BigDecimal.valueOf(lnValue(args[0].value)), false)
            }
            "log" -> {
                if (args.size == 1) {
                    require(args[0].value.signum() > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                    logExactOrInexact(args[0].value, BigDecimal.TEN, log10Value(args[0].value))
                } else {
                    require(args[0].value.signum() > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                    require(args[1].value.signum() > 0 && args[1].value.compareTo(BigDecimal.ONE) != 0, EngineErrorKeysCalculator.EVAL_LOG_BASE, "log base must be positive and not equal to 1")
                    logExactOrInexact(args[0].value, args[1].value, lnValue(args[0].value) / lnValue(args[1].value))
                }
            }
            "log10" -> {
                require(args[0].value.signum() > 0, EngineErrorKeysCalculator.EVAL_LOG_POSITIVE, "log requires a positive value")
                logExactOrInexact(args[0].value, BigDecimal.TEN, log10Value(args[0].value))
            }
            "log2" -> {
                require(args[0].value.signum() > 0, EngineErrorKeysCalculator.EVAL_LOG2_POSITIVE, "log2 requires a positive value")
                logExactOrInexact(args[0].value, BigDecimal.valueOf(2L), lnValue(args[0].value) / ln(2.0))
            }
            "exp" -> {
                if (args[0].value.signum() == 0) {
                    EvalValue(BigDecimal.ONE, args[0].exact)
                } else if (!d[0].isFinite() || d[0] > 700.0 || d[0] < -700.0) {
                    EvalValue(expBigDecimal(args[0].value, "exp"), false)
                } else {
                    inexact(exp(d[0]))
                }
            }
            // These share `power()` with the ^ operator, so domain checks,
            // exactness and overflow limits cannot drift between spellings.
            "sqr" -> power(args[0], EvalValue(BigDecimal.valueOf(2), true))
            "cube" -> power(args[0], EvalValue(BigDecimal.valueOf(3), true))
            "pow" -> power(args[0], args[1])
            "sqrt" -> {
                require(args[0].value.signum() >= 0, EngineErrorKeysCalculator.EVAL_SQRT_NONNEGATIVE, "sqrt requires a non-negative value")
                rootExactOrInexact(args[0].value, 2)
            }
            "cbrt" -> rootExactOrInexact(args[0].value, 3)
            "root" -> {
                // 02-4: validate the degree as an integer BigDecimal first.
                // roundToLong() silently rounded 1.5 -> 2 (root(16,1.5) = 4)
                // and 0.4 -> 0, misreporting both value and error kind.
                val n = requireInteger(args[1], "root")
                require(n.signum() != 0, EngineErrorKeysCalculator.EVAL_ROOT_DEGREE_ZERO, "root degree must not be zero")
                val negative = args[0].value.signum() < 0
                require(!negative || n.testBit(0), EngineErrorKeysCalculator.EVAL_EVEN_ROOT_NONNEGATIVE, "Even root requires a non-negative value")
                when {
                    n == BigInteger.ONE -> args[0]
                    n >= BigInteger.valueOf(2) && n <= BigInteger.valueOf(EvalLimits.MAX_EXACT_ROOT_DEGREE.toLong()) -> {
                        // Perfect powers are exact (root(16, 4) = 2); genuinely
                        // irrational roots keep the approximate flag.
                        val magnitude = rootExactOrInexact(args[0].value.abs(), n.toInt())
                        if (negative) EvalValue(magnitude.value.negate(), magnitude.exact) else magnitude
                    }
                    else -> {
                        // Very large or negative indices: no bounded exactness
                        // check, so the result stays approximate as before.
                        val reciprocal = 1.0 / n.toDouble()
                        val result = if (negative) -(-d[0]).pow(reciprocal) else d[0].pow(reciprocal)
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
            "hypot" -> hypotValue(args[0].value, args[1].value)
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
        // 02-9: outside the Double range (sqrt(1e400), sqrt(1e-400)) start
        // from a scaled candidate; the verify-and-snap checks below are
        // already BigDecimal and then find exact roots such as 1E200.
        val raw: BigDecimal = if (value.signum() != 0 && (decimalExponent10(value.abs()) > 300 || decimalExponent10(value.abs()) < -300)) {
            scaledRootCandidate(value, degree)
        } else {
            val d = value.toDouble()
            val result = when (degree) {
                2 -> sqrt(d)
                3 -> cbrt(d)
                else -> d.pow(1.0 / degree)
            }
            if (!result.isFinite()) throw evalError(ErrorKind.Overflow, EngineErrorKeysCalculator.EVAL_ROOT_NOT_REPRESENTABLE, "Root result is not representable")
            BigDecimal.valueOf(result)
        }
        val roundedValue = value.round(MathContext(30, RoundingMode.HALF_UP))
        fun isExact(candidate: BigDecimal): Boolean = try {
            candidate.pow(degree).round(MathContext(30, RoundingMode.HALF_UP))
                .compareTo(roundedValue) == 0
        } catch (_: ArithmeticException) {
            false
        }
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
