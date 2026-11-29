package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok
import kotlin.math.abs

/**
 * Limits, infinite series and convergence, Taylor/Maclaurin expansions,
 * summation/product notation and differential equations.
 */
object CalculusEngine {

    /** Largest number of terms accepted by a sum or a product. */
    private const val MAX_SUM_TERMS = 100_000L
    private const val MAX_PRODUCT_TERMS = 5_000L

    /** Bounds on the index itself, so `k.toDouble()` stays meaningful. */
    private const val MAX_INDEX_MAGNITUDE = 1_000_000_000L

    /** How many terms the convergence heuristics are allowed to sample. */
    private const val MAX_SAMPLE_TERMS = 5_000L

    // ---------------------------------------------------------------- limits

    fun limit(
        expr: String,
        varName: String,
        pointText: String,
        fromRight: Boolean,
        fromLeft: Boolean,
    ): CalcResult<LimitResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val point = pointText.trim().toDoubleOrNull()
            ?: return errLocalized(ErrorKind.InvalidInput, "The limit point must be a number", EngineErrorKeysCalculus.LIMIT_POINT_NOT_NUMBER)
        val n = (node as CalcResult.Ok).value
        val v = varName.lowercase()

        // Try direct substitution first.
        val direct = Evaluator.eval(n, mapOf(v to point)).valueOrNull()
        if (direct != null && !direct.isInfinite() && !direct.isNaN()) {
            return ok(
                LimitResult(
                    NodePrinter.print(n), NodePrinter.format(direct), "Direct substitution",
                    listOf("The function is continuous at the point, so lim = f(${NodePrinter.format(point)}) = ${NodePrinter.format(direct)}"),
                ),
            )
        }
        if (point.isInfinite()) {
            return ok(infiniteLimit(n, v, point))
        }
        val side = when {
            fromRight && fromLeft -> "both sides"
            fromRight -> "from the right"
            else -> "from the left"
        }
        val sidePhrase = if (fromRight && fromLeft) "from both sides" else side
        val value = numericLimit(n, v, point, fromRight, fromLeft)
            ?: return errLocalized(ErrorKind.Domain, "The limit could not be determined (discontinuous or undefined near the point)",
            EngineErrorKeysCalculus.LIMIT_UNDETERMINED)
        return ok(
            LimitResult(
                NodePrinter.print(n),
                if (value.isNaN()) "does not exist" else NodePrinter.format(value),
                "Numerical ($side)",
                listOf(
                    "Direct substitution is undefined, so the limit is taken from multiple " +
                        "nearby scales $sidePhrase.",
                    "lim($v → ${NodePrinter.format(point)}) = " + if (value.isNaN()) "does not exist" else NodePrinter.format(value),
                ),
            ),
        )
    }

    private fun sampleAtInfinity(node: Node, v: String, sign: Double, magnitudes: List<Double>): List<Double> =
        magnitudes.map { x -> Evaluator.eval(node, mapOf(v to sign * x)).valueOrNull() ?: Double.NaN }

    private fun infiniteLimit(node: Node, v: String, point: Double): LimitResult {
        // Use two separated scales. Large samples distinguish asymptotes from
        // growth; moderate samples still show exponential growth after the
        // large evaluations overflow.
        val sign = if (point > 0) 1.0 else -1.0
        val large = sampleAtInfinity(node, v, sign, listOf(1e4, 1e6, 1e8, 1e10, 1e12))
        val moderate = sampleAtInfinity(node, v, sign, listOf(1.0, 2.0, 4.0, 8.0, 16.0))
        val estimate = classifyInfinitySamples(large) ?: classifyInfinitySamples(moderate)
        val verdict = when {
            estimate == null -> "does not exist"
            estimate.isNaN() -> "does not exist"
            else -> NodePrinter.format(estimate)
        }
        return LimitResult(
            NodePrinter.print(node), verdict, "Numerical (large x)",
            listOf(
                "Evaluated at several separated magnitudes of x to test convergence, " +
                    "growth and oscillation.",
                "lim($v → ${if (point > 0) "+∞" else "−∞"}) = $verdict",
            ),
        )
    }

    /**
     * Classifies a sequence sampled at growing magnitudes. A stable sequence
     * has a finite asymptote; a monotone sequence whose increments do not die
     * away is unbounded; a non-converging bounded sequence oscillates.
     */
    private fun classifyInfinitySamples(samples: List<Double>): Double? {
        val values = samples.filter { it.isFinite() }
        if (values.size < 2) return null
        val first = values.first()
        val last = values.last()
        val scale = maxOf(1.0, values.maxOf { abs(it) })
        if (values.maxOf { it } - values.minOf { it } <= 1e-9 * scale) return last

        val increments = values.zipWithNext { a, b -> b - a }
        val increasing = increments.all { it > 0.0 }
        val decreasing = increments.all { it < 0.0 }
        val incrementThreshold = 1e-10 * maxOf(1.0, abs(last))

        // A shrinking envelope approaching zero is convergence to zero, not
        // negative divergence (important for e^(-x) and 1/x).
        val magnitudes = values.map { abs(it) }
        val shrinkingToZero = magnitudes.zipWithNext { a, b -> b <= a }.all { it } &&
            abs(last) <= 1e-6 * maxOf(1.0, abs(first))
        if (shrinkingToZero) return 0.0

        if (increasing && increments.last() > incrementThreshold) return Double.POSITIVE_INFINITY
        if (decreasing && abs(increments.last()) > incrementThreshold) return Double.NEGATIVE_INFINITY
        // Monotone with vanishing increments is approaching a finite asymptote.
        if (increasing || decreasing) return last
        return Double.NaN
    }

    private fun numericLimit(node: Node, v: String, point: Double, right: Boolean, left: Boolean): Double? {
        val rightEstimate = if (right) oneSidedLimit(node, v, point, 1.0) else null
        val leftEstimate = if (left) oneSidedLimit(node, v, point, -1.0) else null
        if (right && left) {
            if (rightEstimate == null || leftEstimate == null) return null
            if (rightEstimate.isNaN() || leftEstimate.isNaN()) return Double.NaN
            if (rightEstimate.isInfinite() || leftEstimate.isInfinite()) {
                return if (rightEstimate == leftEstimate) rightEstimate else Double.NaN
            }
            if (abs(rightEstimate - leftEstimate) > 1e-5 * maxOf(1.0, abs(rightEstimate))) {
                return Double.NaN
            }
            return (rightEstimate + leftEstimate) / 2
        }
        return rightEstimate ?: leftEstimate
    }

    /** Estimate a finite-point limit from one side using four decreasing offsets. */
    private fun oneSidedLimit(node: Node, v: String, point: Double, direction: Double): Double? {
        val scale = maxOf(1.0, abs(point))
        val offsets = listOf(1e-2, 1e-4, 1e-6, 1e-8).map { it * scale }
        val values = offsets.map { h ->
            Evaluator.eval(node, mapOf(v to point + direction * h)).valueOrNull() ?: Double.NaN
        }.filter { it.isFinite() }
        if (values.size < 2) return null

        val magnitudes = values.map { abs(it) }
        val growing = magnitudes.zipWithNext { a, b -> b >= a * 0.95 }.all { it } &&
            magnitudes.last() > magnitudes.first() * 4.0
        if (growing) {
            return if (values.last() > 0) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
        }

        val last = values.last()
        // The offsets shrink by 100 each step, so a removable singularity
        // approaches its limit at the same rate: (x²−1)/(x−1) at 1 gives
        // 2.01, 2.0001, … The *increments* shrink even though the early
        // values differ by more than any fixed absolute tolerance.
        val increments = values.zipWithNext { a, b -> abs(b - a) }
        if (increments.size >= 2 && increments.last() <= 1e-6 * maxOf(1.0, abs(last)) &&
            increments.last() <= increments.first() * 0.01
        ) return last

        val shrinking = magnitudes.zipWithNext { a, b -> b <= a }.all { it } &&
            magnitudes.last() <= 1e-7 * maxOf(1.0, magnitudes.first())
        if (shrinking) return 0.0

        // Defined samples that neither converge nor diverge monotonically are
        // oscillatory (for example sin(1/x)); do not publish the last sample.
        return Double.NaN
    }

    // -------------------------------------------------------- infinite series

    fun series(expr: String, varName: String, firstTerm: Long, lastTerm: Long): CalcResult<SeriesResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val v = indexVariable(n, varName)
        if (lastTerm < firstTerm) {
            return errLocalized(ErrorKind.InvalidInput, "The last index must not be below the first index",
                EngineErrorKeysCalculus.SERIES_LAST_INDEX_BELOW_FIRST)
        }
        // Work in Long: `lastTerm - firstTerm` in Int/Long can wrap when the
        // caller passes extreme indices.
        val rangeTooLong = firstTerm <= Long.MAX_VALUE - MAX_SAMPLE_TERMS &&
            lastTerm > firstTerm + MAX_SAMPLE_TERMS
        val cappedLast = if (rangeTooLong) firstTerm + MAX_SAMPLE_TERMS else lastTerm

        // Geometric: r^k  ->  converges when |r| < 1. The exponent must be the
        // index being summed over, otherwise x^2 is not a geometric series.
        if (n is Node.Pow && n.b is Node.Var && n.a is Node.Num &&
            n.b.name.lowercase() == v
        ) {
            val r = n.a.value
            // geometricSeries reports divergence, convergence or an overflow
            // in the same result type as every other series.
            return geometricSeries(v, firstTerm, lastTerm, r)
        }
        // k^p is a p-series: it converges only when p < −1. Two sampled terms
        // get smaller for the harmonic series too, so the size heuristic below
        // must not be allowed to call that series convergent.
        if (n is Node.Pow && n.a is Node.Var) {
            val p = numericExponent(n.b)
            if (p != null) {
                val pVerdict = when {
                    p >= 0.0 -> "Diverges (terms do not approach zero)"
                    p >= -1.0 -> "Diverges (p-series with p ≤ 1)"
                    else -> "Converges (p-series with p > 1)"
                }
                return ok(
                    SeriesResult(
                        NodePrinter.print(n), pVerdict,
                        listOf(
                            "∑ from $firstTerm to $lastTerm of ${NodePrinter.print(n)}",
                            "A p-series converges exactly when its exponent is less than −1.",
                        ),
                    ),
                )
            }
        }
        // Divergent helper: n^k or k^n grows.
        if (n is Node.Pow) {
            val term = Evaluator.eval(n, mapOf(v to firstTerm.toDouble())).valueOrNull() ?: 0.0
            val sampleIndex = if (firstTerm > Long.MAX_VALUE - 50) Long.MAX_VALUE else firstTerm + 50
            val large = Evaluator.eval(n, mapOf(v to sampleIndex.toDouble())).valueOrNull() ?: term
            val verdict = if (abs(large) > abs(term)) "Diverges (terms do not approach zero)" else "Converges numerically"
            return ok(
                SeriesResult(
                    NodePrinter.print(n), verdict,
                    listOf(
                        "Terms: ${NodePrinter.format(term)}, … , ${NodePrinter.format(large)}",
                        "A necessary condition for convergence is that the terms approach 0.",
                    ),
                ),
            )
        }
        val terms = finiteSumTerms(n, v, firstTerm, cappedLast)
        val verdict = when {
            abs(firstTerm.toDouble()) > 1e15 || rangeTooLong -> "Series too long to evaluate"
            else -> "Partial sum over the given (finite) range"
        }
        return ok(
            SeriesResult(
                NodePrinter.print(n), verdict,
                listOf(
                    "∑ from ${firstTerm} to ${lastTerm} of ${NodePrinter.print(n)}",
                    if (terms != null) "Partial sum = ${NodePrinter.format(terms)}" else "The terms could not be evaluated",
                ),
            ),
        )
    }

    private fun geometricSeries(index: String, first: Long, last: Long, r: Double): CalcResult<SeriesResult> {
        val converges = abs(r) < 1.0
        val steps = mutableListOf<String>(
            "∑ from $first to $last of r^$index with r = ${NodePrinter.format(r)}",
            "Geometric series converges when |r| < 1; here |r| = ${NodePrinter.format(abs(r))}.",
        )
        if (!converges) {
            steps.add("The ratio test shows the terms do not shrink, so the sum has no finite value.")
            return ok(SeriesResult("r^$index", "Diverges (|r| ≥ 1)", steps))
        }
        // `last + 1` would wrap to Long.MIN_VALUE at Long.MAX_VALUE.
        if (last == Long.MAX_VALUE) {
            return errLocalized(ErrorKind.Overflow, "The last index is too large for a geometric sum",
                EngineErrorKeysCalculus.SERIES_GEOMETRIC_LAST_INDEX_TOO_LARGE)
        }
        val lastPlusOne = last + 1
        // ∑ from k=a to b of r^k = (r^a − r^(b+1)) ÷ (1 − r)
        val num = Math.pow(r, first.toDouble()) - Math.pow(r, lastPlusOne.toDouble())
        val sum = num / (1 - r)
        if (!sum.isFinite()) {
            return errLocalized(ErrorKind.Overflow, "The geometric sum is not representable",
                EngineErrorKeysCalculus.SERIES_GEOMETRIC_NOT_REPRESENTABLE)
        }
        val value = NodePrinter.format(sum)
        steps.add("Exact sum = (r^$first − r^$lastPlusOne) ÷ (1 − r) = $value")
        return ok(SeriesResult("r^$index", "Converges", steps))
    }

    /** A numeric exponent, including a leading minus such as `k^-2`. */
    private fun numericExponent(n: Node): Double? = when (n) {
        is Node.Num -> n.value
        is Node.Neg -> numericExponent(n.a)?.let { -it }
        else -> null
    }

    private fun finiteSumTerms(node: Node, v: String, from: Long, to: Long): Double? {
        if (from > to) return null
        var sum = 0.0
        for (k in from..to) {
            val term = Evaluator.eval(node, mapOf(v to k.toDouble())).valueOrNull() ?: return null
            if (!term.isFinite()) return null
            sum += term
            if (!sum.isFinite()) return null
        }
        return sum
    }

    // ------------------------------------------------------------ Taylor

    fun taylor(expr: String, varName: String, centreText: String, orderText: String): CalcResult<SeriesResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val a = centreText.trim().toDoubleOrNull()
            ?: return errLocalized(ErrorKind.InvalidInput, "The centre must be a number", EngineErrorKeysCalculus.TAYLOR_CENTRE_NOT_NUMBER)
        val order = orderText.trim().toIntOrNull()
            ?: return errLocalized(ErrorKind.InvalidInput, "The order must be a whole number", EngineErrorKeysCalculus.TAYLOR_ORDER_NOT_WHOLE)
        if (order < 0 || order > 12) return errLocalized(ErrorKind.InvalidInput, "Choose an order between 0 and 12", EngineErrorKeysCalculus.TAYLOR_ORDER_OUT_OF_RANGE)
        val v = indexVariable(n, varName)

        val steps = mutableListOf("Maclaurin/Taylor expansion of ${NodePrinter.print(n)} about $v = ${NodePrinter.format(a)}")
        var current = n
        var factorial = 1.0
        val terms = mutableListOf<String>()
        val f0 = Evaluator.eval(current, mapOf(v to a)).valueOrNull()
            ?: return errLocalized(ErrorKind.Domain, "The function is not defined at $v = ${NodePrinter.format(a)}",
                EngineErrorKeysCalculus.TAYLOR_NOT_DEFINED_AT, v, NodePrinter.format(a))
        terms.add("f(a) = ${NodePrinter.format(f0)}")
        for (k in 1..order) {
            val d = DifferentiationEngine.differentiate(current, v).valueOrNull()
                ?: return errLocalized(ErrorKind.Domain, "The function cannot be differentiated that many times symbolically",
                EngineErrorKeysCalculus.TAYLOR_DIFFERENTIATION_FAILED)
            // Each derivative is simplified before the next one is taken. Without
            // this the tree grows without bound — differentiating a constant
            // such as (5/2^1)/10 through the quotient rule leaves a removable
            // singularity that evaluates to "undefined" even though the true
            // derivative is exactly 0.
            current = Simplifier.simplify(d)
            factorial *= k
            val fk = Evaluator.eval(current, mapOf(v to a)).valueOrNull()
            if (fk == null) { steps.add("The $k-th derivative is undefined at the centre."); break }
            val coeff = fk / factorial
            val pow = if (k == 1) "$v" else if (k == 2) "$v²" else "$v^$k"
            terms.add("(f^$k / $k!) = ${NodePrinter.format(coeff)}  →  ${NodePrinter.format(coeff)}·${pow.replace(v, "($v − ${NodePrinter.format(a)})")}")
        }
        return ok(SeriesResult(NodePrinter.print(n), "Taylor series (order $order)", steps + terms))
    }

    // ------------------------------------------------- sums & products

    fun summation(expr: String, varName: String, fromText: String, toText: String): CalcResult<SeriesResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val index = indexVariable(n, varName)
        val a = fromText.trim().toIntOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The lower limit must be a whole number",
            EngineErrorKeysCalculus.SERIES_LOWER_LIMIT_NOT_WHOLE)
        val b = toText.trim().toIntOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The upper limit must be a whole number",
            EngineErrorKeysCalculus.SERIES_UPPER_LIMIT_NOT_WHOLE)
        if (b < a) return errLocalized(ErrorKind.InvalidInput, "The upper limit must not be below the lower limit",
            EngineErrorKeysCalculus.SERIES_UPPER_BELOW_LOWER)
        // Int subtraction wraps for Int.MIN..Int.MAX, so compare as Long.
        if (b.toLong() - a.toLong() > MAX_SUM_TERMS) {
            return errLocalized(ErrorKind.InvalidInput, "The range is too large (max 100000 terms)",
            EngineErrorKeysCalculus.SUMMATION_RANGE_TOO_LARGE)
        }
        if (abs(a.toLong()) > MAX_INDEX_MAGNITUDE || abs(b.toLong()) > MAX_INDEX_MAGNITUDE) {
            return errLocalized(ErrorKind.InvalidInput, "The summation limits are too large",
            EngineErrorKeysCalculus.SUMMATION_LIMITS_TOO_LARGE)
        }
        var sum = 0.0
        for (k in a..b) {
            val term = Evaluator.eval(n, mapOf(index to k.toDouble())).valueOrNull()
                ?: return errLocalized(ErrorKind.Domain, "The term at $index = $k is undefined",
                    EngineErrorKeysCalculus.SUMMATION_TERM_UNDEFINED, index, k.toString())
            if (!term.isFinite()) {
                return errLocalized(ErrorKind.Overflow, "The term at $index = $k is not representable",
                    EngineErrorKeysCalculus.SUMMATION_TERM_NOT_REPRESENTABLE, index, k.toString())
            }
            sum += term
            if (!sum.isFinite()) return errLocalized(ErrorKind.Overflow, "The sum is not representable", EngineErrorKeysCalculus.SUMMATION_SUM_NOT_REPRESENTABLE)
        }
        val exact = n is Node.Num
        return ok(
            SeriesResult(
                NodePrinter.print(n), NodePrinter.format(sum),
                listOf(
                    "∑ from $a to $b of ${NodePrinter.print(n)}",
                    "Evaluated ${b - a + 1} terms → ${NodePrinter.format(sum)}",
                    if (exact) "The result is exact (constant term)." else "The result is a numerical accumulation.",
                ),
            ),
        )
    }

    fun product(expr: String, varName: String, fromText: String, toText: String): CalcResult<SeriesResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val index = indexVariable(n, varName)
        val a = fromText.trim().toIntOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The lower limit must be a whole number",
            EngineErrorKeysCalculus.SERIES_LOWER_LIMIT_NOT_WHOLE)
        val b = toText.trim().toIntOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The upper limit must be a whole number",
            EngineErrorKeysCalculus.SERIES_UPPER_LIMIT_NOT_WHOLE)
        if (b < a) return errLocalized(ErrorKind.InvalidInput, "The upper limit must not be below the lower limit",
            EngineErrorKeysCalculus.SERIES_UPPER_BELOW_LOWER)
        if (b.toLong() - a.toLong() > MAX_PRODUCT_TERMS) {
            return errLocalized(ErrorKind.InvalidInput, "The range is too large (max 5000 terms)",
            EngineErrorKeysCalculus.PRODUCT_RANGE_TOO_LARGE)
        }
        if (abs(a.toLong()) > MAX_INDEX_MAGNITUDE || abs(b.toLong()) > MAX_INDEX_MAGNITUDE) {
            return errLocalized(ErrorKind.InvalidInput, "The product limits are too large",
            EngineErrorKeysCalculus.PRODUCT_LIMITS_TOO_LARGE)
        }
        var p = 1.0
        for (k in a..b) {
            val factor = Evaluator.eval(n, mapOf(index to k.toDouble())).valueOrNull()
                ?: return errLocalized(ErrorKind.Domain, "The factor at $index = $k is undefined",
                    EngineErrorKeysCalculus.PRODUCT_FACTOR_UNDEFINED, index, k.toString())
            if (!factor.isFinite()) {
                return errLocalized(ErrorKind.Overflow, "The factor at $index = $k is not representable",
                    EngineErrorKeysCalculus.PRODUCT_FACTOR_NOT_REPRESENTABLE, index, k.toString())
            }
            p *= factor
            if (!p.isFinite()) return errLocalized(ErrorKind.Overflow, "The product is not representable", EngineErrorKeysCalculus.PRODUCT_NOT_REPRESENTABLE)
        }
        return ok(
            SeriesResult(
                NodePrinter.print(n), NodePrinter.format(p),
                listOf("∏ from $a to $b of ${NodePrinter.print(n)}", "Evaluated ${b - a + 1} factors → ${NodePrinter.format(p)}"),
            ),
        )
    }

    private fun parseOrErr(expr: String): CalcResult<Node> = CalculusParser.parse(expr)

    /**
     * The variable an iterated operation should run over.
     *
     * A summation of `0.5^k` has nothing to do with the `x` the user happens to
     * be differentiating in, so rather than making every caller add an index
     * field the engine picks the caller's choice when it appears in the
     * expression and otherwise the first variable that does.
     */
    fun indexVariable(node: Node, preferred: String): String {
        val vars = LinkedHashSet<String>()
        collectVariables(node, vars)
        val choice = preferred.trim().lowercase()
        return when {
            vars.isEmpty() -> choice
            choice in vars -> choice
            else -> vars.first()
        }
    }

    private fun collectVariables(n: Node, into: MutableSet<String>) {
        when (n) {
            is Node.Var -> into.add(n.name.lowercase())
            is Node.Neg -> collectVariables(n.a, into)
            is Node.Add -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Sub -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Mul -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Div -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Pow -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Fun -> n.args.forEach { collectVariables(it, into) }
            is Node.Num, is Node.Const -> Unit
        }
    }
}

data class LimitResult(val expression: String, val value: String, val method: String, val steps: List<String>)
data class SeriesResult(val expression: String, val verdict: String, val steps: List<String>)