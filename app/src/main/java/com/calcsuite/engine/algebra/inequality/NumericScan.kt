package com.calcsuite.engine.algebra.inequality

import com.calcsuite.core.formatNumber
import com.calcsuite.engine.algebra.AlgebraFunctionAliases

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Evaluates an expression at a point, returning `NaN` when it is undefined.
 *
 * `NaN` marks every way an expression can fail to exist: the logarithm of a
 * non-positive number, the square root of a negative one, a division by zero.
 * The scan uses that to find the domain.
 */
object NumericEval {

    fun eval(expr: IExpr, variables: Map<String, Double>): Double = when (expr) {
        is IExpr.Num -> expr.value.toDouble()
        is IExpr.Var -> variables[expr.name] ?: Double.NaN
        is IExpr.Neg -> -eval(expr.a, variables)
        is IExpr.Add -> eval(expr.a, variables) + eval(expr.b, variables)
        is IExpr.Sub -> eval(expr.a, variables) - eval(expr.b, variables)
        is IExpr.Mul -> eval(expr.a, variables) * eval(expr.b, variables)
        is IExpr.Div -> {
            val denominator = eval(expr.b, variables)
            if (denominator == 0.0) Double.NaN else eval(expr.a, variables) / denominator
        }
        is IExpr.Pow -> finite(powerValue(eval(expr.a, variables), eval(expr.b, variables)))
        is IExpr.Call -> call(expr, variables)
    }

    /** Infinity is not a value: turn overflow into an undefined point. */
    private fun finite(value: Double): Double = if (value.isFinite()) value else Double.NaN

    /**
     * The domain of `x^y` is shared by the power operator, `pow(x, y)` and the
     * exact power rewrites: a negative base needs a whole-number exponent, and
     * zero to a negative exponent is undefined.
     */
    private fun powerValue(base: Double, exponent: Double): Double = when {
        base.isNaN() || exponent.isNaN() -> Double.NaN
        base == 0.0 && exponent < 0.0 -> Double.NaN
        base < 0 && exponent != Math.floor(exponent) -> Double.NaN
        else -> base.pow(exponent)
    }

    /**
     * The n-th root with the value first, like the calculator's `root(x, n)`.
     * Degree 0 is undefined, an even root of a negative value is undefined, and
     * an odd root keeps the sign of its value. A negative degree is the
     * reciprocal of the positive-degree root.
     */
    private fun rootValue(value: Double, degree: Double): Double {
        if (!degree.isFinite() || degree != Math.floor(degree)) return Double.NaN
        if (degree == 0.0 || abs(degree) > 1_000_000.0) return Double.NaN
        val odd = degree % 2.0 != 0.0
        if (value < 0 && !odd) return Double.NaN
        if (value == 0.0 && degree < 0) return Double.NaN
        val magnitude = abs(value)
        val positive = when (abs(degree)) {
            2.0 -> sqrt(magnitude)
            3.0 -> Math.cbrt(magnitude)
            else -> magnitude.pow(1.0 / abs(degree))
        }
        if (!positive.isFinite()) return Double.NaN
        val signed = if (value < 0 && odd) -positive else positive
        val result = if (degree > 0) signed else 1.0 / signed
        return if (result.isFinite()) result else Double.NaN
    }

    private fun call(expr: IExpr.Call, variables: Map<String, Double>): Double {
        // Resolve aliases first: the parser stores canonical names, but a call
        // node can also be built directly by a caller or a test.
        val name = AlgebraFunctionAliases.canonical(expr.name)
        val expected = AlgebraFunctionAliases.arity(name) ?: return Double.NaN
        // Check arity before indexing so malformed trees cannot escape as an
        // array-index crash.
        if (expr.args.size != expected) return Double.NaN
        val args = expr.args.map { eval(it, variables) }
        if (args.any { it.isNaN() }) return Double.NaN
        val arg = args[0]
        return finite(when (name) {
            "abs" -> abs(arg)
            "sqrt" -> if (arg < 0) Double.NaN else sqrt(arg)
            "cbrt" -> Math.cbrt(arg)
            "sqr" -> arg * arg
            "cube" -> arg * arg * arg
            "pow" -> powerValue(arg, args[1])
            "root" -> rootValue(arg, args[1])
            "ln" -> if (arg <= 0) Double.NaN else ln(arg)
            "log" -> if (arg <= 0) Double.NaN else log10(arg)
            "log2" -> if (arg <= 0) Double.NaN else log10(arg) / log10(2.0)
            "exp" -> Math.exp(arg)
            "sin" -> Math.sin(arg)
            "cos" -> Math.cos(arg)
            "tan" -> Math.tan(arg)
            "asin" -> if (arg < -1 || arg > 1) Double.NaN else Math.asin(arg)
            "acos" -> if (arg < -1 || arg > 1) Double.NaN else Math.acos(arg)
            "atan" -> Math.atan(arg)
            "sign" -> if (arg > 0) 1.0 else if (arg < 0) -1.0 else 0.0
            "floor" -> Math.floor(arg)
            "ceil" -> Math.ceil(arg)
            "round" -> Math.round(arg).toDouble()
            "fact" -> {
                val n = arg
                if (n < 0 || n != Math.floor(n) || n > 170) Double.NaN
                else (2..n.toInt()).fold(1.0) { acc, i -> acc * i }
            }
            else -> Double.NaN
        })
    }
}

/** A point found by the scan: a zero, a pole, or a domain boundary. */
data class ScanPoint(
    val value: Double,
    val display: String,
    val isPole: Boolean,
    val isDomainBoundary: Boolean = false,
) {
    /** An integer snapped during refinement is a genuine exact endpoint. */
    val isExact: Boolean get() = !display.startsWith("≈")
}

/**
 * Scans the number line for the points where an expression is zero or
 * undefined, and for the edges of its defined intervals.
 *
 * The scan samples the expression at a fine grid, notes where the sign flips
 * (a zero) and where defined/undefined runs meet, and refines each transition.
 *
 * This is inherently approximate. Two zeros closer together than the scan
 * step can be missed, which is why every result derived from a scan is
 * labelled as approximate and the limitation is stated in the explanation.
 */
class NumericScan(
    val roots: List<ScanPoint>,
    val poles: List<ScanPoint>,
    private val samples: List<Pair<Double, Double>>,
    private val expr: IExpr? = null,
    private val variable: String? = null,
) {

    /** The sign of the expression somewhere in the open interval, and whether it satisfies the relation. */
    fun signIn(lo: Double?, hi: Double?, op: CompareOp): Triple<Int, Boolean, Double> {
        val sample = sampleBetween(lo, hi)
        val value = sample?.let(::evaluateAt) ?: Double.NaN
        val sign = when {
            !value.isFinite() -> 0
            value > 0 -> 1
            value < 0 -> -1
            else -> 0
        }
        // An undefined interval is not a zero interval. In particular, ≤ and ≥
        // must not accept values outside the expression's domain.
        val accepted = if (!value.isFinite()) false else when (op) {
            CompareOp.LT -> sign < 0
            CompareOp.GT -> sign > 0
            CompareOp.LE -> sign <= 0
            CompareOp.GE -> sign >= 0
            CompareOp.EQ -> false
        }
        return Triple(sign, accepted, sample ?: idealSample(lo, hi))
    }

    /**
     * A defined point strictly inside the open interval.
     *
     * Stored grid values are used only to locate candidates; the selected point
     * is evaluated directly. This prevents a nearby sample outside the interval
     * (commonly an undefined domain endpoint) from deciding the interval's sign.
     */
    fun sampleBetween(lo: Double?, hi: Double?): Double? {
        val inside = samples.filter { (x, value) ->
            value.isFinite() && (lo == null || x > lo) && (hi == null || x < hi)
        }
        if (inside.isNotEmpty()) {
            val ideal = idealSample(lo, hi)
            return inside.minByOrNull { abs(it.first - ideal) }!!.first
        }
        if (lo == null || hi == null || hi <= lo) return null

        // Very narrow intervals can fall between grid points. Try interior
        // points directly, but never substitute a point outside the interval.
        val width = hi - lo
        val mid = lo / 2 + hi / 2
        val candidates = listOf(mid, lo + width / 4, lo + 3 * width / 4)
        return candidates.firstOrNull { evaluateAt(it).isFinite() }
    }

    private fun idealSample(lo: Double?, hi: Double?): Double = when {
        lo != null && hi != null -> lo / 2 + hi / 2
        lo == null && hi != null -> hi - maxOf(1.0, abs(hi))
        lo != null -> lo + maxOf(1.0, abs(lo))
        else -> 0.0
    }

    private fun evaluateAt(x: Double): Double {
        val expression = expr ?: return samples.minByOrNull { abs(it.first - x) }?.second ?: Double.NaN
        val name = variable ?: return Double.NaN
        return NumericEval.eval(expression, mapOf(name to x))
    }

    companion object {
        const val RANGE = 1000.0
        const val STEPS = 4000

        fun scan(expr: IExpr, variable: String): NumericScan {
            val samples = ArrayList<Pair<Double, Double>>(STEPS + 1)
            val roots = mutableListOf<ScanPoint>()
            val poles = mutableListOf<ScanPoint>()
            val step = 2 * RANGE / STEPS

            var previousX = -RANGE
            var previousValue = NumericEval.eval(expr, mapOf(variable to previousX))
            var previousDefined = previousValue.isFinite()
            samples.add(previousX to previousValue)
            if (previousValue == 0.0) roots.add(approximateRoot(previousX))

            for (i in 1..STEPS) {
                val x = -RANGE + step * i
                val value = NumericEval.eval(expr, mapOf(variable to x))
                val defined = value.isFinite()
                samples.add(x to value)

                if (value == 0.0) roots.add(approximateRoot(x))
                if (defined != previousDefined) {
                    poles.add(refineBoundary(expr, variable, previousX, x, previousDefined))
                } else if (previousDefined && defined && previousValue != 0.0 && value != 0.0 &&
                    (previousValue > 0) != (value > 0)
                ) {
                    val refined = refineSignChange(expr, variable, previousX, x)
                    if (refined.isPole) poles.add(refined) else roots.add(refined)
                }
                previousX = x
                previousValue = value
                previousDefined = defined
            }

            return NumericScan(
                roots = roots.distinctBy { it.value }.sortedBy { it.value },
                poles = poles.distinctBy { Math.round(it.value * 1e6) }.sortedBy { it.value },
                samples = samples,
                expr = expr,
                variable = variable,
            )
        }

        private fun approximateRoot(value: Double): ScanPoint =
            ScanPoint(value, "≈" + formatNumber(value), false)

        /** Refines a sign change to a zero, or to an undefined point if it was a pole. */
        private fun refineSignChange(expr: IExpr, variable: String, lo: Double, hi: Double): ScanPoint {
            var a = lo
            var b = hi
            repeat(120) {
                if (scanTolerance(a, b) >= b - a) return approximateRoot(a / 2 + b / 2)
                val mid = a / 2 + b / 2
                val value = NumericEval.eval(expr, mapOf(variable to mid))
                if (!value.isFinite()) return refineBoundary(expr, variable, a, mid, true)
                if (value == 0.0) return approximateRoot(mid)
                val left = NumericEval.eval(expr, mapOf(variable to a))
                if ((left > 0) != (value > 0)) b = mid else a = mid
            }
            val point = a / 2 + b / 2
            return if (NumericEval.eval(expr, mapOf(variable to point)).isFinite()) {
                approximateRoot(point)
            } else {
                refineBoundary(expr, variable, a, b, true)
            }
        }

        /** Refines the edge between a defined and an undefined run. */
        private fun refineBoundary(
            expr: IExpr,
            variable: String,
            lo: Double,
            hi: Double,
            loDefined: Boolean,
        ): ScanPoint {
            var definedX = if (loDefined) lo else hi
            var undefinedX = if (loDefined) hi else lo
            for (iteration in 0 until 120) {
                if (scanTolerance(definedX, undefinedX) >= abs(undefinedX - definedX)) break
                val mid = definedX / 2 + undefinedX / 2
                val defined = NumericEval.eval(expr, mapOf(variable to mid)).isFinite()
                if (defined) definedX = mid else undefinedX = mid
            }
            val refined = snapZero(definedX / 2 + undefinedX / 2)
            // A boundary found within a few ulps of an integer is that exact
            // integer — for example the excluded point 2 of 1/(x−2) — and
            // must not be published as an approximate "≈2" endpoint.
            val nearest = Math.rint(refined)
            val exactInteger = abs(refined - nearest) < 1e-9 && nearest.isFinite()
            val value = if (exactInteger) nearest else refined
            val undefined = !NumericEval.eval(expr, mapOf(variable to value)).isFinite()
            return ScanPoint(
                value = value,
                display = if (exactInteger) formatNumber(value) else "≈" + formatNumber(value),
                isPole = undefined,
                isDomainBoundary = true,
            )
        }

        private fun scanTolerance(a: Double, b: Double): Double =
            1e-12 * maxOf(1.0, abs(a), abs(b))

        /** Avoid a misleading “≈−0” label at the common zero domain edge. */
        private fun snapZero(value: Double): Double = if (abs(value) <= 1e-12) 0.0 else value
    }
}
