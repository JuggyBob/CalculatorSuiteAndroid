package com.calcsuite.engine.advanced

import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The complex analysis the tool carries out.
 *
 * Every operation is honest about what it is: the Cauchy–Riemann equations
 * are checked **numerically at one point**, which is a local check and not a
 * proof of analyticity; the residue is found by a limit, which is a numerical
 * estimate; and the residue theorem is applied only when the contour really
 * is a simple closed curve around the poles.
 */
object ComplexAnalysis {

    /** The highest pole order the numerical limit search will try. */
    private const val MAX_POLE_ORDER = 32

    /**
     * The value of a complex function at a point.
     */
    fun evaluate(function: Node, variable: String, at: ComplexNum): ComplexNum? =
        ComplexEvaluator.eval(function, mapOf(variable.lowercase() to at))

    /**
     * The numerical check of the Cauchy–Riemann equations at a point.
     *
     * The partial derivatives are taken by finite differences, and the two
     * sides of each equation are compared.
     */
    data class CauchyRiemannCheck(
        val u: Double,
        val v: Double,
        val ux: Double,
        val uy: Double,
        val vx: Double,
        val vy: Double,
        /** The size of the first mismatch, `|uₓ − v_y| + |u_y + vₓ|`. */
        val residual: Double,
        /** The step the finite differences used. */
        val step: Double,
        /**
         * The mismatch after Richardson extrapolation from the steps h
         * and h/10 (09-7). Extrapolation cancels the leading h-squared
         * truncation term of the central differences, which is what makes
         * the verdict usable at any scale of the function.
         */
        val extrapolatedResidual: Double = residual,
        /** The sum of the extrapolated partial magnitudes. */
        val extrapolatedScale: Double = abs(ux) + abs(uy) + abs(vx) + abs(vy),
    ) {
        /**
         * True when the two sides agree once truncation and cancellation
         * noise are allowed for (09-7).
         *
         * The tolerance is relative to the size of the partials
         * themselves, with a noise floor for the cancellation in values
         * of magnitude |f| divided by the step, instead of the old
         * absolute 1e-4: a tiny non-holomorphic function such as
         * 1e-6 times |z| squared has a residual of 4e-6 but a partial
         * scale of the same size, so it fails, while a holomorphic
         * function of any scale passes. The second clause covers
         * stationary points where the extrapolated partials themselves
         * are the truncation error (for example z-cubed at 0): there the
         * extrapolated residual collapses compared with the coarse one.
         */
        val holds: Boolean get() {
            val noise = if (step.isFinite() && step > 0.0) {
                1e-12 * hypot(u, v) / step
            } else {
                0.0
            }
            return extrapolatedResidual <= 1e-3 * extrapolatedScale + noise + 1e-12 ||
                extrapolatedResidual <= 0.02 * residual
        }
    }

    /**
     * The Cauchy–Riemann check at a point.
     *
     * The point has to be away from any branch cut and away from the
     * boundary of the domain, and the check is only local: it says nothing
     * about the function elsewhere.
     */
    fun cauchyRiemann(
        function: Node,
        variable: String,
        at: ComplexNum,
        step: Double = 1e-5,
    ): CauchyRiemannCheck? {
        // A zero, negative or non-finite step would divide by 2h below and
        // manufacture meaningless partials (09-7).
        if (!step.isFinite() || step <= 0.0) return null
        val h = step
        val u = { p: ComplexNum ->
            ComplexEvaluator.eval(function, mapOf(variable.lowercase() to p))?.re
        }
        val v = { p: ComplexNum ->
            ComplexEvaluator.eval(function, mapOf(variable.lowercase() to p))?.im
        }
        val u0 = u(at) ?: return null
        val v0 = v(at) ?: return null
        // Central differences at one step, as [ux, uy, vx, vy].
        fun partialsAt(stepSize: Double): DoubleArray? {
            val ux = ((u(ComplexNum(at.re + stepSize, at.im)) ?: return null) - (u(ComplexNum(at.re - stepSize, at.im)) ?: return null)) / (2 * stepSize)
            val uy = ((u(ComplexNum(at.re, at.im + stepSize)) ?: return null) - (u(ComplexNum(at.re, at.im - stepSize)) ?: return null)) / (2 * stepSize)
            val vx = ((v(ComplexNum(at.re + stepSize, at.im)) ?: return null) - (v(ComplexNum(at.re - stepSize, at.im)) ?: return null)) / (2 * stepSize)
            val vy = ((v(ComplexNum(at.re, at.im + stepSize)) ?: return null) - (v(ComplexNum(at.re, at.im - stepSize)) ?: return null)) / (2 * stepSize)
            return doubleArrayOf(ux, uy, vx, vy)
        }
        val coarse = partialsAt(h) ?: return null
        val fine = partialsAt(h / 10.0) ?: return null
        val ux = coarse[0]
        val uy = coarse[1]
        val vx = coarse[2]
        val vy = coarse[3]
        val residual = abs(ux - vy) + abs(uy + vx)
        // Richardson extrapolation cancels the h-squared truncation term:
        // extrapolated = (100 * value(h/10) - value(h)) / 99.
        fun extrapolated(index: Int) = (100.0 * fine[index] - coarse[index]) / 99.0
        val uxE = extrapolated(0)
        val uyE = extrapolated(1)
        val vxE = extrapolated(2)
        val vyE = extrapolated(3)
        val extrapolatedResidual = abs(uxE - vyE) + abs(uyE + vxE)
        val extrapolatedScale = abs(uxE) + abs(uyE) + abs(vxE) + abs(vyE)
        return CauchyRiemannCheck(
            u0, v0, ux, uy, vx, vy, residual, h, extrapolatedResidual, extrapolatedScale,
        )
    }

    /**
     * A contour, given parametrically: `z(t) = x(t) + i·y(t)`.
     */
    data class Contour(
        val x: Node,
        val y: Node,
        val from: Double,
        val to: Double,
        /** The description of the contour, for the explanation. */
        val description: String,
    ) {
        /** The point of the contour at the given parameter. */
        fun at(t: Double): ComplexNum? {
            val xv = ComplexEvaluator.eval(x, mapOf("t" to ComplexNum(t, 0.0)))?.re ?: return null
            val yv = ComplexEvaluator.eval(y, mapOf("t" to ComplexNum(t, 0.0)))?.re ?: return null
            return ComplexNum(xv, yv)
        }
    }

    /**
     * The integral of a complex function around a contour.
     *
     * The integral is `∮ f(z)·dz`, and `dz` is `z′(t)·dt`, so the integral
     * is computed with the ordinary rule on a real integrand that carries a
     * complex value.
     */
    fun contourIntegral(
        function: Node,
        variable: String,
        contour: Contour,
        samples: Int = 2000,
    ): ComplexNum? {
        // Simpson's rule needs an even number of steps; a smaller or odd count
        // cannot give a trustworthy value, so the integral is not attempted.
        if (samples < 2 || samples % 2 != 0) return null
        val z = { node: Node, environment: Map<String, ComplexNum> ->
            ComplexEvaluator.eval(node, environment)
        }
        val dx = DifferentiationEngine.differentiate(contour.x, "t").valueOrNull() ?: return null
        val dy = DifferentiationEngine.differentiate(contour.y, "t").valueOrNull() ?: return null
        val steps = samples
        val h = (contour.to - contour.from) / steps
        var total = ComplexNum(0.0, 0.0)
        for (i in 0..steps) {
            val t = contour.from + h * i
            val point = contour.at(t) ?: return null
            val value = z(function, mapOf(variable.lowercase() to point)) ?: return null
            val dxv = z(dx, mapOf("t" to ComplexNum(t, 0.0)))?.re ?: return null
            val dyv = z(dy, mapOf("t" to ComplexNum(t, 0.0)))?.re ?: return null
            // The Simpson weights.
            val weight = when (i) {
                0, steps -> 1.0
                else -> if (i % 2 == 1) 4.0 else 2.0
            }
            total = total + value * ComplexNum(dxv, dyv) * ComplexNum(weight * h / 3, 0.0)
        }
        return total
    }

    /**
     * The classification of a singularity of a function at a point.
     */
    enum class Singularity(val label: String) {
        REGULAR("Regular point"),
        REMOVABLE("Removable singularity"),
        SIMPLE_POLE("Simple pole"),
        POLE("Pole"),
        ESSENTIAL("Essential singularity"),
        UNKNOWN("Not classified"),
    }

    /**
     * The classification of the singularity of `f` at `z₀`, and the residue
     * there.
     *
     * The order of the pole is found by multiplying by `(z − z₀)` until the
     * limit is finite, and the residue is the limit of `(z − z₀)·f(z)` for a
     * simple pole, or of `(z − z₀)ᵏ·f(z)` for a pole of order `k`.
     */
    data class SingularityResult(
        val classification: Singularity,
        val residue: ComplexNum?,
        val order: Int,
        /** The steps that were taken to get there. */
        val steps: List<String>,
    )

    /**
     * The classification and the residue at a point.
     */
    fun singularity(
        function: Node,
        variable: String,
        at: ComplexNum,
    ): SingularityResult {
        val steps = mutableListOf<String>()
        val value = evaluate(function, variable, at)
        if (value != null && value.isFinite) {
            // Finite at the point is not the same as analytic there
            // (09-10): a branch point such as sqrt(z) at 0 or a point on
            // a branch cut such as ln(z) at -1 is finite but is not a
            // regular point. Only claim REGULAR when the local
            // Cauchy-Riemann check passes; otherwise report UNKNOWN
            // with no residue rather than a fabricated verdict.
            val check = cauchyRiemann(function, variable, at)
            if (check != null && check.holds) {
                steps.add("The function is defined and finite at the point, and the " +
                    "Cauchy-Riemann check in its neighbourhood passes, so it is a " +
                    "regular point (as far as this numerical check shows).")
                return SingularityResult(Singularity.REGULAR, ComplexNum(0.0, 0.0), 0, steps)
            }
            if (check == null) {
                steps.add("The function is defined and finite at the point, but its " +
                    "values in a neighbourhood could not be sampled reliably, so " +
                    "analyticity there was not established. It is not classified " +
                    "as regular, and no residue is reported.")
            } else {
                steps.add("The function is defined and finite at the point, but the " +
                    "Cauchy-Riemann check in its neighbourhood fails, so it is not " +
                    "analytic there - it may be a branch point, a point on a branch " +
                    "cut, or simply non-holomorphic. It is not classified as regular, " +
                    "and no residue is reported.")
            }
            return SingularityResult(Singularity.UNKNOWN, null, 0, steps)
        }
        if (value == null) {
            steps.add("The function has no value at the point, so the point is a singularity " +
                "of some kind. Whether it can be filled in, or is a pole, is decided by the " +
                "limit below.")
        } else {
            steps.add("The function is not finite at the point, so the point is a singularity.")
        }

        // Find the order of the pole.
        var order = 1
        var limit: ComplexNum? = null
        while (order <= MAX_POLE_ORDER) {
            limit = limitOfProduct(function, variable, at, order)
            if (limit != null && limit.isFinite) break
            order++
        }
        if (limit == null || !limit.isFinite) {
            if (hasEssentialSignature(function, variable, at)) {
                steps.add("No power up to $MAX_POLE_ORDER makes (z - z0)^k f(z) stay " +
                    "finite, yet on small circles f is enormously larger in some " +
                    "directions than in others, that spread grows as the circle " +
                    "shrinks, and f stays bounded in at least one sampled direction. " +
                    "That is the Casorati signature of an essential singularity " +
                    "(as far as this sampling shows), so it is classified as " +
                    "essential and no residue is reported.")
                return SingularityResult(Singularity.ESSENTIAL, null, 0, steps)
            }
            steps.add("No finite limit was found for any power up to $MAX_POLE_ORDER, so the " +
                "singularity could not be classified. It is not assumed to be essential.")
            return SingularityResult(Singularity.UNKNOWN, null, 0, steps)
        }
        if (limit.re.isNaN() || limit.im.isNaN()) {
            steps.add("The limit could not be evaluated, so the singularity could not be " +
                "classified.")
            return SingularityResult(Singularity.UNKNOWN, null, order, steps)
        }
        val classification = when {
            order == 1 && limit.modulus < 1e-9 -> Singularity.REMOVABLE
            order == 1 -> Singularity.SIMPLE_POLE
            else -> Singularity.POLE
        }
        steps.add(
            when (classification) {
                Singularity.REMOVABLE ->
                    "The limit of (z − z₀)·f(z) as z → z₀ is zero, so the " +
                        "singularity is removable."
                Singularity.SIMPLE_POLE ->
                    "The limit of (z − z₀)·f(z) as z → z₀ is finite and not zero, " +
                        "so the point is a simple pole, and that limit is the residue."
                else ->
                    "The limit of (z − z₀)^$order·f(z) as z → z₀ is finite, so the " +
                        "point is a pole of order $order."
            },
        )

        // The residue is the coefficient of (z − z₀)^(−1). For a simple pole
        // that is the limit above; for a higher-order pole it is picked out
        // from (z − z₀)^order·f(z) on a small circle.
        val residue = when {
            classification == Singularity.REMOVABLE -> ComplexNum(0.0, 0.0)
            classification == Singularity.SIMPLE_POLE -> limit
            order <= 6 -> higherOrderResidue(function, variable, at, order)
            else -> null
        }
        steps.add(
            when {
                residue != null -> "The residue is ${residue.cartesian()}."
                order > 6 -> "The residue of a pole above order six is not computed."
                // 09-12: sampling failed at every radius tried - say so
                // instead of reporting a fabricated residue of 0.
                else -> "The residue could not be computed: the function could " +
                    "not be sampled on the small circles around the pole."
            },
        )
        return SingularityResult(classification, residue, order, steps)
    }

    /**
     * The residue at a pole of order `k`.
     *
     * With `g(z) = (z − z₀)^k·f(z)`, which is analytic at the point, the
     * residue is the coefficient of `(z − z₀)^(k−1)` in `g`. Averaging `g`
     * around a small circle picks out exactly that coefficient: the other
     * Fourier modes cancel. This works for every order and never asks for the
     * value of `f` at the singularity itself.
     */
    private fun higherOrderResidue(
        function: Node,
        variable: String,
        at: ComplexNum,
        order: Int,
    ): ComplexNum? {
        val samples = 32
        // 09-12: a failed or non-finite sample used to fabricate a residue
        // of 0. Retry the extraction on neighbouring circles (another pole
        // may sit exactly on the first one); if every radius fails, return
        // null so the caller can say the residue was not computed.
        for (radius in listOf(1e-3, 5e-4, 2e-3)) {
            var scale = 1.0
            repeat(order - 1) { scale *= radius }
            var sum = ComplexNum(0.0, 0.0)
            var usable = true
            for (k in 0 until samples) {
                val angle = 2 * Math.PI * k / samples
                val offset = ComplexNum.euler(angle) * ComplexNum(radius, 0.0)
                val value = evaluate(function, variable, at + offset)
                if (value == null) {
                    usable = false
                    break
                }
                var product: ComplexNum = value
                repeat(order) { product = product * offset }
                if (!product.modulus.isFinite()) {
                    usable = false
                    break
                }
                sum = sum + product * ComplexNum.euler(-(order - 1) * angle)
            }
            if (usable) return sum / ComplexNum(samples * scale, 0.0)
        }
        return null
    }

    /**
     * Whether samples of f itself show the Casorati signature of an
     * essential isolated singularity (09-11).
     *
     * On circles of radius 1e-2 and 1e-3 around the point, f must be
     * defined at almost every sampled point, enormously larger in some
     * directions than in others at the smaller radius (spread above
     * 1e6), that maximum must grow by at least 1e3 as the radius shrinks,
     * and the smallest sampled magnitude must not grow with it - f stays
     * bounded in at least one direction, which is what separates an
     * essential singularity such as exp(1/z) from a pole above the search
     * cap (where every direction grows alike) and from a branch point
     * such as ln(z) at 0 (where the spread is about 1).
     */
    private fun hasEssentialSignature(
        function: Node,
        variable: String,
        at: ComplexNum,
    ): Boolean {
        fun stats(radius: Double): Triple<Int, Double, Double>? {
            var finite = 0
            var largest = 0.0
            var smallest = Double.POSITIVE_INFINITY
            for (k in 0 until 16) {
                val direction = ComplexNum.euler(2 * Math.PI * k / 16) * ComplexNum(radius, 0.0)
                val value = evaluate(function, variable, at + direction) ?: continue
                val size = value.modulus
                if (!size.isFinite()) continue
                finite++
                largest = maxOf(largest, size)
                smallest = minOf(smallest, size)
            }
            return if (finite == 0) null else Triple(finite, largest, smallest)
        }
        val large = stats(1e-2) ?: return false
        val small = stats(1e-3) ?: return false
        if (large.first < 12 || small.first < 4) return false
        val spreadRatio = if (small.third == 0.0) {
            if (small.second > 0.0) Double.POSITIVE_INFINITY else 0.0
        } else {
            small.second / small.third
        }
        val grows = small.second > 1e3 * large.second
        val boundedSomewhere = if (large.third == 0.0) {
            small.third == 0.0
        } else {
            small.third <= 10.0 * large.third
        }
        return spreadRatio > 1e6 && grows && boundedSomewhere
    }

    /**
     * The limit of `(z − z₀)^k·f(z)` as `z` approaches `z₀`.
     *
     * The product is sampled at 16 equally spaced points on a small circle
     * around the point, so every sector of approach is tested (09-8): if
     * any sample has no value or is not finite, no finite limit is accepted.
     * Every scale from 1e-2 down to 1e-6 is sampled before anything is
     * accepted (09-9) - stopping after two scales, as before, misclassifies
     * slowly converging products such as z·ln(z), whose circle average
     * keeps moving like h·log(h), and mixed-order poles such as
     * 1/z + 1e-4/z², whose second-order part only dominates below 1e-4.
     *
     * A power is accepted only when, at the two smallest scales, the
     * circle averages have settled to a relative tolerance (with a small
     * allowance scaled by the previous largest sample, for cancellation
     * noise when the limit is zero) and the largest sample magnitude is
     * not growing over the final decades. A largest sample that more
     * than doubles between consecutive scales means this power is below
     * the order of the singularity, so the search moves on. The value
     * returned is the smallest-scale circle average, a numerical
     * estimate, not a proof.
     */
    private fun limitOfProduct(
        function: Node,
        variable: String,
        at: ComplexNum,
        power: Int,
    ): ComplexNum? {
        val averages = mutableListOf<ComplexNum>()
        val largestSamples = mutableListOf<Double>()
        for (step in listOf(1e-2, 1e-3, 1e-4, 1e-5, 1e-6)) {
            // 16 equally spaced points on the full circle (09-8): the old
            // four-point cross approached only from the upper half-plane.
            val directions = (0 until 16).map { k ->
                ComplexNum.euler(2 * Math.PI * k / 16) * ComplexNum(step, 0.0)
            }
            var sum = ComplexNum(0.0, 0.0)
            var largest = 0.0
            var count = 0
            for (direction in directions) {
                val point = at + direction
                val value = evaluate(function, variable, point) ?: return null
                var product: ComplexNum = value
                repeat(power) { product = product * direction }
                val size = product.modulus
                if (!size.isFinite()) return null
                largest = maxOf(largest, size)
                sum = sum + product
                count++
            }
            if (count == 0) return null
            val average = sum / ComplexNum(count.toDouble(), 0.0)
            if (!average.modulus.isFinite()) return null
            val previousLargest = largestSamples.lastOrNull()
            if (previousLargest != null && largest > 2.0 * previousLargest) return null
            averages.add(average)
            largestSamples.add(largest)
        }
        if (averages.size < 2) return averages.lastOrNull()
        val last = averages.last()
        val previous = averages[averages.size - 2]
        val previousLargest = largestSamples[largestSamples.size - 2]
        val difference = (last - previous).modulus
        val scaleReference = maxOf(last.modulus, previous.modulus)
        val settled = difference <= 1e-6 * scaleReference + 1e-10 * previousLargest
        fun growthRatio(current: Double, earlier: Double): Double = when {
            earlier == 0.0 && current == 0.0 -> 1.0
            earlier == 0.0 -> Double.POSITIVE_INFINITY
            else -> current / earlier
        }
        val lastRatio = growthRatio(largestSamples.last(), largestSamples[largestSamples.size - 2])
        val previousRatio = if (largestSamples.size >= 3) {
            growthRatio(
                largestSamples[largestSamples.size - 2],
                largestSamples[largestSamples.size - 3],
            )
        } else {
            1.0
        }
        val growthQuiet = lastRatio <= 1.1 && previousRatio <= 1.1
        return if (settled && growthQuiet) last else null
    }

    /**
     * The value of the integral around a contour, from the residue theorem.
     *
     * The theorem says the integral is `2πi` times the sum of the residues
     * inside the contour, and it applies when the contour is a simple closed
     * curve that avoids the poles and is traversed once, counter-clockwise.
     */
    fun residueTheorem(residues: List<Pair<ComplexNum, ComplexNum>>): ComplexNum {
        var sum = ComplexNum(0.0, 0.0)
        for ((_, residue) in residues) sum = sum + residue
        return ComplexNum(0.0, 2 * Math.PI) * sum
    }

    /**
     * The value of a complex function on a grid, for the picture.
     */
    fun sample(
        function: Node,
        variable: String,
        from: Double,
        to: Double,
        count: Int,
    ): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        if (count < 2) return out
        val step = (to - from) / (count - 1)
        for (i in 0 until count) {
            val x = from + step * i
            val value = evaluate(function, variable, ComplexNum(x, 0.0)) ?: continue
            if (!value.re.isFinite() || !value.im.isFinite()) continue
            out.add(x to value.im)
        }
        return out
    }

    /** The expression, rendered. */
    fun render(function: Node): String = NodePrinter.print(function)
}
