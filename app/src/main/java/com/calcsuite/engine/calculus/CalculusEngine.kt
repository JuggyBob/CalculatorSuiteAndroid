package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok
import kotlin.math.abs
import kotlin.math.ln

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
        // 07-F12: "NaN" parses as a Double but is not a usable point (Infinity
        // remains allowed and selects the at-infinity path below).
        if (point.isNaN()) return errLocalized(ErrorKind.InvalidInput, "The limit point must be a finite number or Infinity",
            EngineErrorKeysCalculus.LIMIT_POINT_NOT_NUMBER)
        val n = (node as CalcResult.Ok).value
        val v = varName.lowercase()

        // Try direct substitution first. 06-1: a finite f(point) alone does
        // not prove continuity (floor/ceil/sign are defined at their jumps),
        // so direct substitution is only used when nearby values approach
        // f(point) from every requested side. Otherwise fall through to the
        // numeric one-sided estimates below.
        val direct = Evaluator.eval(n, mapOf(v to point)).valueOrNull()
        if (direct != null && !direct.isInfinite() && !direct.isNaN() &&
            (point.isInfinite() || directSubstitutionAgrees(n, v, point, direct, fromRight, fromLeft))
        ) {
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
                    if (direct != null && direct.isFinite()) {
                        "Direct substitution gives f(point), but nearby values do not approach it " +
                            "from the requested side(s), so the limit is taken from multiple nearby scales $sidePhrase."
                    } else {
                        "Direct substitution is undefined, so the limit is taken from multiple " +
                            "nearby scales $sidePhrase."
                    },
                    "lim($v → ${NodePrinter.format(point)}) = " + if (value.isNaN()) "does not exist" else NodePrinter.format(value),
                ),
            ),
        )
    }

    /**
     * 06-1: true when f(point) is the limit from every requested side.
     * Neither side requested keeps the old behaviour (no direct claim).
     */
    private fun directSubstitutionAgrees(
        node: Node, v: String, point: Double, direct: Double, right: Boolean, left: Boolean,
    ): Boolean {
        if (!right && !left) return false
        if (right && !approachesDirect(node, v, point, direct, 1.0)) return false
        if (left && !approachesDirect(node, v, point, direct, -1.0)) return false
        return true
    }

    private fun approachesDirect(
        node: Node, v: String, point: Double, direct: Double, direction: Double,
    ): Boolean {
        val scale = maxOf(1.0, abs(point))
        val offsets = listOf(1e-2, 1e-4, 1e-6, 1e-8).map { it * scale }
        val values = offsets.map { h ->
            Evaluator.eval(node, mapOf(v to point + direction * h)).valueOrNull()
        }.filterNotNull().filter { it.isFinite() }
        if (values.size < 2) return false
        val distances = values.map { abs(it - direct) }
        val tolerance = 1e-6 * maxOf(1.0, abs(direct))
        if (distances.last() <= tolerance) return true
        val estimate = oneSidedLimit(node, v, point, direction)
        if (estimate != null && estimate.isFinite() &&
            abs(estimate - direct) <= 1e-5 * maxOf(1.0, abs(direct))
        ) return true
        // Distances that shrink geometrically towards zero (for example
        // sqrt(abs(x)) at 0, whose last sampled distance is still 1e-4) also
        // agree with direct substitution: extrapolate the residual distance
        // from the last two drops. A jump such as ceil(x) from the right
        // leaves a residual distance of 1, so it is rejected here.
        val decreasing = distances.zipWithNext { a, b -> b < a }.all { it }
        if (!decreasing || distances.size < 3) return false
        val drops = distances.zipWithNext { a, b -> a - b }
        val lastDrop = drops.last()
        val previousDrop = drops[drops.size - 2]
        if (lastDrop <= 0.0 || previousDrop <= 0.0) return false
        val ratio = lastDrop / previousDrop
        if (ratio <= 0.0 || ratio >= 1.0) return false
        val residual = distances.last() - lastDrop * ratio / (1.0 - ratio)
        return abs(residual) <= tolerance
    }

    private fun sampleAtInfinity(node: Node, v: String, sign: Double, magnitudes: List<Double>): List<Double> =
        magnitudes.map { x -> Evaluator.eval(node, mapOf(v to sign * x)).valueOrNull() ?: Double.NaN }

    private fun infiniteLimit(node: Node, v: String, point: Double): LimitResult {
        // Use two separated scales. Large samples distinguish asymptotes from
        // growth; moderate samples still show exponential growth after the
        // large evaluations overflow.
        val sign = if (point > 0) 1.0 else -1.0
        // 06-2: sample much further out (1e4..1e40, a factor of 100 apart) so
        // slowly converging bounded functions such as 1/ln(x) have visibly
        // decaying increments before a verdict is reached.
        val largeMagnitudes = (4..40 step 2).map { Math.pow(10.0, it.toDouble()) }
        val large = sampleAtInfinity(node, v, sign, largeMagnitudes)
        val moderateMagnitudes = listOf(1.0, 2.0, 4.0, 8.0, 16.0)
        val moderate = sampleAtInfinity(node, v, sign, moderateMagnitudes)
        val estimate = classifyInfinitySamples(large, largeMagnitudes.map { ln(it) })
            ?: classifyInfinitySamples(moderate, moderateMagnitudes.map { ln(it) })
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
     * Classifies a sequence sampled at growing magnitudes (equal steps in
     * log-magnitude). A stable sequence has a finite asymptote; a monotone
     * sequence whose increments do not die away is unbounded; a
     * non-converging bounded sequence oscillates.
     *
     * 06-2: slow convergence must not be read as divergence. Monotone
     * samples whose increments decay systematically (1/ln(x) -> 0,
     * 1 - x^-0.1 -> 1) are a finite asymptote, estimated by extrapolation,
     * while ln(x) (constant increments per decade) still diverges. A
     * shrinking oscillation envelope around a stable mean (2 + sin(x)/x)
     * converges to that mean; an undecaying oscillation (sin(x)) does not.
     */
    private fun classifyInfinitySamples(samples: List<Double>, logMagnitudes: List<Double>): Double? {
        val pairs = samples.zip(logMagnitudes).filter { it.first.isFinite() }
        if (pairs.size < 2) return null
        val values = pairs.map { it.first }
        val logs = pairs.map { it.second }
        val first = values.first()
        val last = values.last()
        val scale = maxOf(1.0, values.maxOf { abs(it) })
        if (values.maxOf { it } - values.minOf { it } <= 1e-9 * scale) return last

        // A shrinking envelope approaching zero is convergence to zero, not
        // negative divergence (important for e^(-x) and 1/x).
        val magnitudes = values.map { abs(it) }
        val shrinkingToZero = magnitudes.zipWithNext { a, b -> b <= a }.all { it } &&
            abs(last) <= 1e-6 * maxOf(1.0, abs(first))
        if (shrinkingToZero) return 0.0

        // Decaying oscillation: the tail has settled around a stable mean
        // even though early samples still wobble around it.
        val tail = values.takeLast(maxOf(3, values.size / 2))
        val tailMean = tail.average()
        val tailRange = tail.maxOf { it } - tail.minOf { it }
        val range = values.maxOf { it } - values.minOf { it }
        if (tailRange <= 1e-7 * maxOf(1.0, abs(tailMean)) && tailRange <= range * 0.01) {
            return tailMean
        }

        val increments = values.zipWithNext { a, b -> b - a }
        val nonDecreasing = increments.all { it >= 0.0 }
        val nonIncreasing = increments.all { it <= 0.0 }
        if (nonDecreasing || nonIncreasing) {
            val directionSign = if (nonDecreasing) 1.0 else -1.0
            val incrementMagnitudes = increments.map { abs(it) }
            // Plateaued at double precision (for example atan(x) at 1e40).
            if (incrementMagnitudes.last() <= 1e-12 * maxOf(1.0, abs(last))) return last
            val firstMoving = incrementMagnitudes.firstOrNull { it > 0.0 } ?: return last
            val decay = incrementMagnitudes.last() / firstMoving
            // Increments that have not decayed across the sampled decades
            // (ln(x), x, sqrt(x), e^x on the moderate scale) are unbounded.
            if (decay > 0.5) return directionSign * Double.POSITIVE_INFINITY
            return finiteAsymptoteEstimate(values, logs, increments, incrementMagnitudes, decay)
        }
        return Double.NaN
    }

    /**
     * Extrapolated finite asymptote for monotone samples with decaying
     * increments. Power decay in x (1 - x^-0.1) has a constant increment
     * ratio, so the tail is geometric; log decay (1/ln(x)) has increment
     * ratios rising towards 1, so increments are modelled as a power of
     * log-magnitude and integrated. Implausible fits fall back to the last
     * sample.
     */
    private fun finiteAsymptoteEstimate(
        values: List<Double>,
        logs: List<Double>,
        increments: List<Double>,
        incrementMagnitudes: List<Double>,
        decay: Double,
    ): Double {
        val last = values.last()
        val lastIncrement = increments.last()
        val ratios = incrementMagnitudes.zipWithNext { a, b -> if (a > 0.0) b / a else Double.NaN }
            .filter { it.isFinite() }
        val lastRatio = ratios.lastOrNull()
        val firstRatio = ratios.firstOrNull()
        val overallRatio = if (incrementMagnitudes.size > 1 && decay > 0.0) {
            Math.pow(decay, 1.0 / (incrementMagnitudes.size - 1))
        } else {
            Double.NaN
        }
        val geometricRatio = when {
            lastRatio != null && lastRatio >= 0.0 && lastRatio < 1.0 -> lastRatio
            overallRatio.isFinite() && overallRatio >= 0.0 && overallRatio < 1.0 -> overallRatio
            else -> 0.0
        }
        var estimate = last + lastIncrement * geometricRatio / (1.0 - geometricRatio)
        if (lastRatio != null && firstRatio != null && lastRatio > firstRatio + 0.05 && logs.size >= 2) {
            val tLast = logs.last()
            val tPrevious = logs[logs.size - 2]
            val step = tLast - tPrevious
            if (tPrevious > 0.0 && tLast > tPrevious && step > 0.0 && lastRatio > 0.0 && lastRatio < 1.0) {
                val exponent = ln(1.0 / lastRatio) / ln(tLast / tPrevious)
                if (exponent > 1.0) {
                    val powerLaw = last + lastIncrement * tLast / (step * (exponent - 1.0))
                    if (powerLaw.isFinite()) estimate = powerLaw
                }
            }
        }
        val range = values.maxOf { it } - values.minOf { it }
        val tail = estimate - last
        val plausible = estimate.isFinite() && tail * lastIncrement >= 0.0 &&
            abs(tail) <= 20.0 * (range + abs(lastIncrement))
        return if (plausible) estimate else last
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
        val samples = offsets.mapNotNull { h ->
            Evaluator.eval(node, mapOf(v to point + direction * h)).valueOrNull()
                ?.takeIf { it.isFinite() }?.let { h to it }
        }
        if (samples.size < 2) return null
        val values = samples.map { it.second }

        val last = values.last()
        // 06-3: convergence is tested before divergence. The offsets shrink
        // by 100 each step, so a removable singularity approaches its limit
        // at the same rate: (x²−1)/(x−1) at 1 gives 2.01, 2.0001, … The
        // *increments* shrink even though the early values differ by more
        // than any fixed absolute tolerance.
        val increments = values.zipWithNext { a, b -> abs(b - a) }
        if (increments.size >= 2 && increments.last() <= 1e-6 * maxOf(1.0, abs(last)) &&
            increments.last() <= increments.first() * 0.01
        ) return last

        val magnitudes = values.map { abs(it) }
        val shrinking = magnitudes.zipWithNext { a, b -> b <= a }.all { it } &&
            magnitudes.last() <= 1e-7 * maxOf(1.0, magnitudes.first())
        if (shrinking) return 0.0

        // Slow convergence (1/ln(1/|x|) -> 0) and large finite limits whose
        // samples are still moving ((1 − cos(10⁶x))/x² -> 5·10¹¹) are
        // recognised here, before the growing check can misread them.
        extrapolatedLimit(samples)?.let { return it }

        val growing = magnitudes.zipWithNext { a, b -> b >= a * 0.95 }.all { it } &&
            magnitudes.last() > magnitudes.first() * 4.0
        if (growing) {
            return if (values.last() > 0) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
        }

        // Defined samples that neither converge nor diverge monotonically are
        // oscillatory (for example sin(1/x)); do not publish the last sample.
        return Double.NaN
    }

    /**
     * 06-3: extrapolated limit for monotone samples whose increments are
     * shrinking. Two models are fitted to the last three samples (offsets
     * shrink by a factor of 100 each step): a power law L + C·h^p and a log
     * law L + b/t + c/t² with t = −ln h (the shape of 1/ln(1/h)-type slow
     * convergence, for which the power law badly underestimates the tail).
     * The model that best predicts the earliest sample wins. If neither
     * validates but the last increment has collapsed relative to the
     * previous one (the tail is asymptotic even though the first sample is
     * not, e.g. (1 − cos(10⁶x))/x²), the power-law tail is used. Returns
     * null when the samples do not approach monotonically.
     */
    private fun extrapolatedLimit(samples: List<Pair<Double, Double>>): Double? {
        if (samples.size != 4) return null
        val values = samples.map { it.second }
        val signed = values.zipWithNext { a, b -> b - a }
        val incMag = signed.map { abs(it) }
        val monotone = signed.all { it > 0.0 } || signed.all { it < 0.0 }
        if (!monotone || incMag.size < 2 || incMag.last() >= incMag[incMag.size - 2]) return null
        val lastThree = samples.takeLast(3)
        val firstSample = samples[0]

        // Power law through the last three samples.
        var powerLimit: Double? = null
        var powerError = Double.POSITIVE_INFINITY
        run {
            val dFirst = lastThree[1].second - lastThree[0].second
            val dLast = lastThree[2].second - lastThree[1].second
            val ratio = if (dFirst != 0.0) dLast / dFirst else Double.NaN
            if (ratio.isFinite() && ratio > 0.0 && ratio < 1.0) {
                val p = -ln(ratio) / ln(100.0)
                val limitEst = lastThree[2].second + dLast * ratio / (1.0 - ratio)
                val c = (lastThree[2].second - limitEst) / Math.pow(lastThree[2].first, p)
                val predicted = limitEst + c * Math.pow(firstSample.first, p)
                powerLimit = limitEst
                powerError = abs(predicted - firstSample.second) / maxOf(1.0, abs(firstSample.second))
            }
        }

        // Log law L + b/t + c/t² through the last three samples.
        var logLimit: Double? = null
        var logError = Double.POSITIVE_INFINITY
        if (lastThree.all { it.first > 0.0 && it.first < 1.0 } && firstSample.first > 0.0 && firstSample.first < 1.0) {
            val us = lastThree.map { 1.0 / (-ln(it.first)) }
            val matrix = Array(3) { i -> doubleArrayOf(1.0, us[i], us[i] * us[i]) }
            val rhs = doubleArrayOf(lastThree[0].second, lastThree[1].second, lastThree[2].second)
            val sol = solveLinearSystem(matrix, rhs)
            if (sol != null) {
                val u0 = 1.0 / (-ln(firstSample.first))
                val predicted = sol[0] + sol[1] * u0 + sol[2] * u0 * u0
                logLimit = sol[0]
                logError = abs(predicted - firstSample.second) / maxOf(1.0, abs(firstSample.second))
            }
        }

        val range = values.maxOf { it } - values.minOf { it }
        fun plausible(limit: Double?): Boolean = limit != null && limit.isFinite() &&
            abs(limit - values.last()) <= 10.0 * (range + incMag.last()) +
                1e-12 * maxOf(1.0, abs(values.last()))
        val bestLimit = if (powerError <= logError) powerLimit else logLimit
        val bestError = minOf(powerError, logError)
        if (bestError <= 0.05 && plausible(bestLimit)) return bestLimit
        if (powerLimit != null && incMag.last() <= 0.25 * incMag[incMag.size - 2] &&
            incMag.last() <= 0.1 * maxOf(1.0, abs(values.last())) && plausible(powerLimit)
        ) return powerLimit
        return null
    }

    /** Small dense linear solve (Gaussian elimination with partial pivoting). */
    private fun solveLinearSystem(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val n = rhs.size
        val aug = Array(n) { i ->
            val row = DoubleArray(n + 1)
            for (j in 0 until n) row[j] = matrix[i][j]
            row[n] = rhs[i]
            row
        }
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(aug[r][col]) > abs(aug[pivot][col])) pivot = r
            if (abs(aug[pivot][col]) < 1e-300) return null
            val tmp = aug[col]; aug[col] = aug[pivot]; aug[pivot] = tmp
            for (r in 0 until n) {
                if (r == col) continue
                val factor = aug[r][col] / aug[col][col]
                if (factor == 0.0) continue
                for (c in col until n + 1) aug[r][c] -= factor * aug[col][c]
            }
        }
        return DoubleArray(n) { i -> aug[i][n] / aug[i][i] }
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
        // 06-10 / 07-F7: the cap is a term count, so the capped range holds
        // exactly MAX_SAMPLE_TERMS terms (lastTerm - firstTerm + 1).
        val rangeTooLong = firstTerm <= Long.MAX_VALUE - MAX_SAMPLE_TERMS &&
            lastTerm >= firstTerm + MAX_SAMPLE_TERMS
        val cappedLast = if (rangeTooLong) firstTerm + MAX_SAMPLE_TERMS - 1 else lastTerm

        // Geometric: r^k  ->  converges when |r| < 1. The exponent must be the
        // index being summed over, otherwise x^2 is not a geometric series.
        // 06-11: the base need only be constant (1/2, −0.5, …), not a literal
        // number node, and a leading negation folds into the ratio.
        val geometricBase = geometricConstantBase(n, v)
        if (geometricBase != null) {
            // geometricSeries reports divergence, convergence or an overflow
            // in the same result type as every other series.
            return geometricSeries(v, firstTerm, lastTerm, geometricBase)
        }
        // k^p is a p-series: it converges only when p < −1. Two sampled terms
        // get smaller for the harmonic series too, so the size heuristic below
        // must not be allowed to call that series convergent.
        if (n is Node.Pow && n.a is Node.Var) {
            val p = numericExponent(n.b)
            if (p != null) {
                return pSeriesResult(n, v, firstTerm, lastTerm, p)
            }
        }
        // 07-F7: c/k^p spellings (1/k, 2/k^2, 1/(2k)) are p-series too, so the
        // verdict does not depend on how the same series is written.
        if (n is Node.Div) {
            val denomExponent = denominatorPowExponent(n.b, v)
            val numerator = constantValue(n.a)
            if (denomExponent != null && numerator != null && numerator != 0.0) {
                return pSeriesResult(n, v, firstTerm, lastTerm, -denomExponent)
            }
        }
        // Divergent helper: n^k or k^n grows.
        // 06-9: sample the nth term at several large indices. A sample that
        // is undefined or overflows yields an honest "could not be
        // determined", never a convergence claim; convergence is only
        // claimed when the sampled terms themselves are heading to 0, and
        // divergence when they stay bounded away from 0 (or grow).
        if (n is Node.Pow) {
            val indices = listOf(0L, 50L, 500L, 5000L).map { offset ->
                if (offset == 0L || firstTerm > Long.MAX_VALUE - offset) {
                    if (offset == 0L) firstTerm else Long.MAX_VALUE
                } else {
                    firstTerm + offset
                }
            }.distinct()
            val sampled = mutableListOf<Pair<Long, Double>>()
            var complete = true
            for (index in indices) {
                val term = Evaluator.eval(n, mapOf(v to index.toDouble())).valueOrNull()
                if (term == null || !term.isFinite()) {
                    complete = false
                } else {
                    sampled.add(index to term)
                }
            }
            val termsText = sampled.joinToString(", ") { "${it.first} → ${NodePrinter.format(it.second)}" }
            if (!complete || sampled.isEmpty()) {
                return ok(
                    SeriesResult(
                        NodePrinter.print(n), "Convergence could not be determined numerically",
                        listOf(
                            "Terms: $termsText",
                            "A sampled term was undefined or overflowed, so no convergence verdict is claimed.",
                        ),
                    ),
                )
            }
            val magnitudes = sampled.map { abs(it.second) }
            val firstMagnitude = magnitudes.first()
            val lastMagnitude = magnitudes.last()
            val previousMagnitude = if (magnitudes.size >= 2) magnitudes[magnitudes.size - 2] else lastMagnitude
            val verdict = when {
                lastMagnitude > firstMagnitude -> "Diverges (terms do not approach zero)"
                lastMagnitude > 1e-6 && lastMagnitude >= 0.1 * firstMagnitude &&
                    lastMagnitude >= 0.5 * previousMagnitude -> "Diverges (terms do not approach zero)"
                lastMagnitude <= 1e-6 * maxOf(1.0, firstMagnitude) &&
                    lastMagnitude <= previousMagnitude -> "Converges numerically"
                else -> "Convergence could not be determined numerically"
            }
            return ok(
                SeriesResult(
                    NodePrinter.print(n), verdict,
                    listOf(
                        "Terms: $termsText",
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
        val steps = mutableListOf(
            // 06-10 / 07-F7: label the range actually summed when capped.
            "∑ from ${firstTerm} to ${cappedLast} of ${NodePrinter.print(n)}",
            if (terms != null) "Partial sum = ${NodePrinter.format(terms)}" else "The terms could not be evaluated",
        )
        if (rangeTooLong) {
            steps.add("The requested range to ${lastTerm} was capped at index ${cappedLast}, so the partial sum above is not the sum to ${lastTerm}.")
        }
        steps.add("Convergence of the infinite series was not determined.")
        return ok(SeriesResult(NodePrinter.print(n), verdict, steps))
    }

    /**
     * 07-F15: a p-series verdict must not hide an undefined first term
     * (e.g. k^-2 at k = 0).
     */
    private fun pSeriesResult(n: Node, v: String, firstTerm: Long, lastTerm: Long, p: Double): CalcResult<SeriesResult> {
        Evaluator.eval(n, mapOf(v to firstTerm.toDouble())).valueOrNull()
            ?: return errLocalized(ErrorKind.Domain, "The term at $v = $firstTerm is undefined",
                EngineErrorKeysCalculus.SUMMATION_TERM_UNDEFINED, v, firstTerm.toString())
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

    /**
     * 06-11: the ratio of a geometric series whose base is any constant
     * subtree (1/2, −0.5, sqrt(2), …), or null. A leading negation of the
     * whole power (−2^k parses as Neg(Pow(2, k))) folds into the ratio.
     */
    private fun geometricConstantBase(n: Node, v: String): Double? {
        val (pow, sign) = when (n) {
            is Node.Pow -> n to 1.0
            is Node.Neg if n.a is Node.Pow -> (n.a as Node.Pow) to -1.0
            else -> return null
        }
        val exponentVar = pow.b as? Node.Var ?: return null
        if (exponentVar.name.lowercase() != v) return null
        val base = constantValue(pow.a) ?: return null
        return sign * base
    }

    /** The constant value of a subtree with no variables, or null. */
    private fun constantValue(n: Node): Double? =
        Evaluator.eval(n, emptyMap()).valueOrNull()?.takeIf { it.isFinite() }

    /**
     * 07-F7: the exponent q when a denominator is (a constant times) k^q,
     * or null. k itself is q = 1.
     */
    private fun denominatorPowExponent(denom: Node, v: String): Double? = when (denom) {
        is Node.Var -> if (denom.name.lowercase() == v) 1.0 else null
        is Node.Pow ->
            if (denom.a is Node.Var && denom.a.name.lowercase() == v) numericExponent(denom.b) else null
        is Node.Mul -> when {
            constantValue(denom.a) != null -> denominatorPowExponent(denom.b, v)
            constantValue(denom.b) != null -> denominatorPowExponent(denom.a, v)
            else -> null
        }
        else -> null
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
        // 07-F12: "NaN"/"Infinity" parse as doubles but are not usable centres.
        if (!a.isFinite()) return errLocalized(ErrorKind.InvalidInput, "The centre must be a finite number",
            EngineErrorKeysCalculus.TAYLOR_CENTRE_NOT_NUMBER)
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
            // 07-F8 / 06-20: an undefined derivative at the centre means the
            // requested expansion does not exist; fail instead of returning
            // an Ok labelled with the full requested order.
            if (fk == null) return errLocalized(ErrorKind.Domain,
                "The $k-th derivative is undefined at $v = ${NodePrinter.format(a)}",
                EngineErrorKeysCalculus.TAYLOR_DIFFERENTIATION_FAILED)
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
        // 07-F13: the cap counts terms (b - a + 1), not the span.
        if (b.toLong() - a.toLong() + 1 > MAX_SUM_TERMS) {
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
        // 07-F13: the cap counts factors (b - a + 1), not the span.
        if (b.toLong() - a.toLong() + 1 > MAX_PRODUCT_TERMS) {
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