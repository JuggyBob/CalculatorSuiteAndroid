package com.calcsuite.engine.advanced

import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fourier analysis: real Fourier series for an expression, and the discrete
 * transform for a list of samples.
 *
 * The two are kept apart deliberately. A Fourier series is built from the
 * coefficients of a function over one period; the discrete transform
 * describes a finite list of samples, and the samples do not determine the
 * function between them.
 */
object FourierEngine {

    /**
     * The largest number of harmonics accepted by [series].
     *
     * Each harmonic needs two numerical integrals, so an unbounded count can
     * run for a very long time. 256 still resolves a great deal of detail and
     * keeps the work under a few hundred thousand integrand evaluations per
     * coefficient (the panel count is capped separately in [integrate]).
     */
    const val MAX_HARMONICS = 256

    /**
     * The largest list of samples accepted by the discrete transforms.
     *
     * The direct transform is quadratic, so 4096 samples are about 16 million
     * operations at worst — a little slow but bounded. The fast transform is
     * much cheaper and has the same cap for a uniform limit.
     */
    const val MAX_SAMPLES = 4096

    /** The coefficients of a real Fourier series. */
    data class Series(
        /** The constant term `a₀`, so the series starts with `a₀/2`. */
        val a0: Double,
        /** The cosine coefficients, `a₁ … aₙ`. */
        val cosine: List<Double>,
        /** The sine coefficients, `b₁ … bₙ`. */
        val sine: List<Double>,
        /** The period the coefficients were computed over. */
        val period: Double,
        /** The interval the coefficients were computed over. */
        val from: Double,
        val to: Double,
        /** The number of harmonics. */
        val harmonics: Int,
        /** True when the coefficients were found by numerical integration. */
        val numerical: Boolean,
    ) {
        /** The value of the truncated series at `x`. */
        fun evaluate(x: Double): Double {
            var sum = a0 / 2
            // 09-3: cosine/sine may differ in length; a missing coefficient is 0,
            // never an index error, and trailing sine terms still contribute.
            for (n in 0 until maxOf(cosine.size, sine.size)) {
                val w = 2 * PI * (n + 1) * x / period
                sum += cosine.getOrElse(n) { 0.0 } * cos(w) + sine.getOrElse(n) { 0.0 } * sin(w)
            }
            return sum
        }

        /** The series written out. */
        fun render(variable: String = "x"): String {
            val parts = mutableListOf<String>()
            // 09-3: skip terms below the display resolution rather than
            // printing them (they used to appear as "-0·sin(…)").
            if (abs(a0 / 2) > 5e-7) parts.add(formatReal(a0 / 2))
            for (n in 0 until maxOf(cosine.size, sine.size)) {
                val k = n + 1
                val w = "2π·$k·$variable ÷ $period"
                val cosN = cosine.getOrElse(n) { 0.0 }
                val sinN = sine.getOrElse(n) { 0.0 }
                if (abs(cosN) > 5e-7) {
                    parts.add("${formatReal(cosN)}·cos($w)")
                }
                if (abs(sinN) > 5e-7) {
                    parts.add("${formatReal(sinN)}·sin($w)")
                }
            }
            return if (parts.isEmpty()) "0" else parts.joinToString(" + ")
        }
    }

    /**
     * The coefficients of the real Fourier series of a function.
     *
     * The coefficients are found by integrating over one period:
     *
     * ```
     * aₙ = (2/T)∫ f(x)·cos(2πnx/T) dx
     * bₙ = (2/T)∫ f(x)·sin(2πnx/T) dx
     * ```
     *
     * The integrals are numerical, so the coefficients are numerical
     * estimates; the result says so.
     */
    fun series(
        function: Node,
        variable: String,
        period: Double,
        harmonics: Int,
        from: Double = 0.0,
    ): Series? {
        if (!period.isFinite() || !from.isFinite()) return null
        if (period <= 0.0 || harmonics < 0 || harmonics > MAX_HARMONICS) return null
        val to = from + period
        if (!to.isFinite()) return null
        // 09-15: the evaluator looks variables up lower-cased, so an
        // upper-case variable name must be normalised here - with the raw
        // spelling every evaluation missed and the whole series was null.
        val v = variable.lowercase()
        val n = harmonics
        // Enough panels to resolve the highest harmonic that is kept.
        val panels = (64 * maxOf(1, n)).coerceAtMost(20000)

        // The constant term is the average of the function over the period,
        // and it is wanted even when no harmonics are kept. It gets the
        // same panel budget as the harmonics (09-14): a hard-coded 64
        // panels aliases a high-frequency summand such as cos(64x) into a
        // spurious constant term.
        val mean = integrateConverged(function, v, from, to, panels) ?: return null
        if (!mean.isFinite()) return null
        val a0 = 2.0 * mean / period
        if (!a0.isFinite()) return null

        val cosines = mutableListOf<Double>()
        val sines = mutableListOf<Double>()
        for (k in 1..n) {
            val w = 2 * PI * k / period
            val cosTerm = Node.Fun("cos", listOf(Node.Mul(Node.Num(w), Node.Var(v))))
            val sinTerm = Node.Fun("sin", listOf(Node.Mul(Node.Num(w), Node.Var(v))))
            val cosIntegral = integrateConverged(Node.Mul(function, cosTerm), v, from, to, panels) ?: return null
            val sinIntegral = integrateConverged(Node.Mul(function, sinTerm), v, from, to, panels) ?: return null
            if (!cosIntegral.isFinite() || !sinIntegral.isFinite()) return null
            val cosine = 2.0 * cosIntegral / period
            val sine = 2.0 * sinIntegral / period
            if (!cosine.isFinite() || !sine.isFinite()) return null
            cosines.add(cosine)
            sines.add(sine)
        }
        return Series(
            a0 = a0,
            cosine = cosines,
            sine = sines,
            period = period,
            from = from,
            to = to,
            harmonics = n,
            numerical = true,
        )
    }

    /**
     * The numerical value of `∫ f(x) dx` from `lo` to `hi`.
     *
     * A fixed composite Simpson rule is used rather than the adaptive one,
     * because the integrand here is the function times a basis function, and
     * that product oscillates quickly for the higher harmonics. The adaptive
     * rule does not notice such an oscillation and can return a wrong
     * coefficient; a fixed rule with enough panels resolves it.
     */
    private fun integrate(
        function: Node,
        variable: String,
        lo: Double,
        hi: Double,
        panels: Int,
    ): Pair<Double, Double>? {
        val count = panels.coerceIn(64, 20000)
        if (count % 2 == 1) return null
        val h = (hi - lo) / count
        if (!h.isFinite()) return null
        var total = 0.0
        var largestValue = 0.0
        for (i in 0..count) {
            val x = lo + h * i
            val value = Evaluator.eval(function, mapOf(variable.lowercase() to x)).valueOrNull() ?: return null
            if (!value.isFinite()) return null
            if (abs(value) > largestValue) largestValue = abs(value)
            val weight = when {
                i == 0 || i == count -> 1.0
                i % 2 == 1 -> 4.0
                else -> 2.0
            }
            val contribution = weight * value
            if (!contribution.isFinite()) return null
            total += contribution
            // A finite but huge integrand can overflow the running sum long
            // before any single value is non-finite. Stop there rather than
            // letting an infinity reach the coefficients as a valid answer.
            if (!total.isFinite()) return null
        }
        val result = total * h / 3
        // The second component scales the integral by the largest sampled
        // integrand magnitude, for the convergence tolerance below.
        return if (result.isFinite()) result to largestValue * (hi - lo) else null
    }

    /**
     * The integral of [function] from `lo` to `hi`, refined by panel
     * doubling until successive resolutions agree (09-14).
     *
     * The starting panel count resolves the highest harmonic kept, but
     * the function itself may oscillate faster than that (or the constant
     * term may alias, as cos(64x) does at 64 panels). Comparing the
     * integral at two resolutions - and doubling while they disagree by
     * more than a relative tolerance scaled by the largest sampled
     * integrand - catches that aliasing instead of reporting it as a
     * coefficient. The finest computed value is returned when the panel
     * cap is reached without settling.
     */
    private fun integrateConverged(
        function: Node,
        variable: String,
        lo: Double,
        hi: Double,
        startPanels: Int,
    ): Double? {
        var panels = startPanels.coerceIn(64, 20000)
        if (panels % 2 == 1) panels++
        var coarse = integrate(function, variable, lo, hi, panels) ?: return null
        while (panels < 20000) {
            val nextPanels = minOf(20000, panels * 2)
            val fine = integrate(function, variable, lo, hi, nextPanels) ?: return null
            val scale = maxOf(fine.second, coarse.second)
            val tolerance = if (scale.isFinite()) {
                1e-9 * scale
            } else {
                1e-9 * maxOf(abs(fine.first), abs(coarse.first))
            }
            if (abs(fine.first - coarse.first) <= tolerance) return fine.first
            coarse = fine
            panels = nextPanels
        }
        return coarse.first
    }

    /**
     * The root-mean-square error between a function and its truncated series,
     * measured over one period.
     *
     * The value is infinite when no usable comparison can be made: a series
     * whose approximation is not finite has no measurable error, and reporting
     * zero for it would be misleading.
     */
    fun rmsError(function: Node, variable: String, series: Series, samples: Int = 200): Double =
        rmsErrorOrNull(function, variable, series, samples) ?: Double.POSITIVE_INFINITY

    /**
     * The root-mean-square error, or null when the approximation cannot be
     * compared with the function at any sampled point.
     */
    fun rmsErrorOrNull(
        function: Node,
        variable: String,
        series: Series,
        samples: Int = 200,
    ): Double? {
        if (samples < 1 || !series.period.isFinite() || series.period <= 0.0) return null
        var sum = 0.0
        var count = 0
        val step = series.period / samples
        for (i in 0 until samples) {
            val x = series.from + step * (i + 0.5)
            val exact = Evaluator.eval(function, mapOf(variable.lowercase() to x)).valueOrNull() ?: continue
            val approximate = series.evaluate(x)
            if (!exact.isFinite() || !approximate.isFinite()) continue
            val squared = (exact - approximate).let { it * it }
            if (!squared.isFinite()) continue
            sum += squared
            if (!sum.isFinite()) return null
            count++
        }
        if (count == 0) return null
        return sqrt(sum / count)
    }

    // ------------------------------------------------------ sampled data

    /** One bin of the discrete transform. */
    data class FrequencyBin(
        /** The index of the bin. */
        val index: Int,
        /** The signed frequency in cycles per unit; upper-half bins are negative. */
        val frequency: Double,
        /**
         * The single-sided amplitude at this bin (09-13): |X_k|/n at DC and
         * at Nyquist for even n, and 2|X_k|/n at every other bin, so a
         * sinusoid of amplitude A reports A at its frequency. The
         * upper-half (negative-frequency) bins mirror their positive
         * counterparts.
         */
        val amplitude: Double,
        /** The phase of the transform at this bin, in radians. */
        val phase: Double,
    )

    /** The result of a discrete transform. */
    data class Transform(
        /** The number of samples. */
        val sampleCount: Int,
        /** The length of the sampled interval. */
        val interval: Double,
        /** The bins of the transform. */
        val bins: List<FrequencyBin>,
        /** The transformed values, one per bin. */
        val values: List<ComplexNum>,
    ) {
        /** The resolution of the transform, in cycles per unit of `x`. */
        val frequencyResolution: Double get() = if (interval > 0) 1.0 / interval else 0.0
    }

    /**
     * The discrete Fourier transform of a list of samples.
     *
     * The transform is `Xₖ = Σ yⱼ·e^(−2πi jk/n)`. When the number of
     * samples is a power of two the fast algorithm is used, and the result is
     * the same to working precision.
     */
    fun transform(samples: DoubleArray, interval: Double = 1.0): Transform {
        if (samples.size < 2) {
            throw IllegalArgumentException("a transform needs at least two samples")
        }
        return transformOrNull(samples, interval) ?: throw IllegalArgumentException(
            "the transform needs finite samples, a positive finite interval and at most " +
                "$MAX_SAMPLES of them",
        )
    }

    /**
     * The discrete transform, or null when the input cannot be used.
     *
     * This is the shape callers should use for user data: an over-long list,
     * a non-finite sample or an interval that is not finite and positive is reported as null rather
     * than as an exception. [transform] keeps the throwing shape for callers
     * that already expect a value.
     */
    fun transformOrNull(samples: DoubleArray, interval: Double = 1.0): Transform? {
        val n = samples.size
        if (n < 2 || n > MAX_SAMPLES) return null
        if (!interval.isFinite() || interval <= 0.0 || samples.any { !it.isFinite() }) return null
        val values = if ((n and (n - 1)) == 0) fftUnchecked(samples) else dftUnchecked(samples)
        val bins = (0 until n).map { k ->
            val rawMagnitude = values[k].modulus
            val phase = values[k].argument
            // Single-sided amplitude (09-13): DC and Nyquist carry the whole
            // energy in one bin; every other bin shares it with its mirror.
            val amplitude = if (k == 0 || (n % 2 == 0 && k == n / 2)) {
                rawMagnitude / n
            } else {
                2.0 * rawMagnitude / n
            }
            // The upper half of the DFT represents negative frequencies.
            val signedIndex = if (k > n / 2) k - n else k
            FrequencyBin(
                index = k,
                frequency = signedIndex.toDouble() / interval,
                amplitude = amplitude,
                phase = phase,
            )
        }
        return Transform(n, interval, bins, values)
    }

    /** The direct discrete Fourier transform, `O(n²)`. */
    fun dft(samples: DoubleArray): List<ComplexNum> =
        dftOrNull(samples) ?: throw IllegalArgumentException(
            "the transform needs finite samples and at most $MAX_SAMPLES of them",
        )

    /** The direct transform, or null for an over-long or non-finite input. */
    fun dftOrNull(samples: DoubleArray): List<ComplexNum>? {
        if (samples.size > MAX_SAMPLES || samples.any { !it.isFinite() }) return null
        return dftUnchecked(samples)
    }

    private fun dftUnchecked(samples: DoubleArray): List<ComplexNum> {
        val n = samples.size
        val out = ArrayList<ComplexNum>(n)
        for (k in 0 until n) {
            var re = 0.0
            var im = 0.0
            for (j in 0 until n) {
                val angle = -2 * PI * j * k / n
                re += samples[j] * cos(angle)
                im += samples[j] * sin(angle)
            }
            out.add(ComplexNum(re, im))
        }
        return out
    }

    /**
     * The fast Fourier transform, the radix-2 Cooley–Tukey algorithm.
     *
     * The number of samples has to be a power of two.
     */
    fun fft(samples: DoubleArray): List<ComplexNum> =
        fftOrNull(samples) ?: throw IllegalArgumentException(
            "the fast transform needs a power of two samples",
        )

    /** The fast transform, or null when the input cannot be used. */
    fun fftOrNull(samples: DoubleArray): List<ComplexNum>? {
        val n = samples.size
        if (n < 1 || n > MAX_SAMPLES || (n and (n - 1)) != 0) return null
        if (samples.any { !it.isFinite() }) return null
        return fftUnchecked(samples)
    }

    private fun fftUnchecked(samples: DoubleArray): List<ComplexNum> {
        val n = samples.size
        val values = ArrayList<ComplexNum>(n)
        for (j in 0 until n) {
            values.add(ComplexNum(samples[j], 0.0))
        }
        // Bit-reversal permutation.
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val t = values[i]; values[i] = values[j]; values[j] = t
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2 * PI / length
            val step = ComplexNum(cos(angle), sin(angle))
            var start = 0
            while (start < n) {
                var w = ComplexNum(1.0, 0.0)
                for (k in 0 until length / 2) {
                    val u = values[start + k]
                    val v = values[start + k + length / 2] * w
                    values[start + k] = u + v
                    values[start + k + length / 2] = u - v
                    w = w * step
                }
                start += length
            }
            length = length shl 1
        }
        return values
    }

    /**
     * The inverse discrete Fourier transform, which turns the bins back into
     * samples.
     */
    fun inverseTransform(values: List<ComplexNum>): DoubleArray =
        inverseTransformOrNull(values) ?: throw IllegalArgumentException(
            "the inverse transform needs finite values, at most $MAX_SAMPLES " +
                "of them, and the conjugate symmetry of a real signal's spectrum",
        )

    /**
     * The inverse transform, or null for an over-long, non-finite or
     * non-Hermitian input (09-16): a DoubleArray can only hold the inverse
     * of a real signal's spectrum, so a spectrum whose mirror bins are not
     * conjugates - or whose DC/Nyquist bins are not real, within a relative
     * tolerance - is refused instead of silently dropping its imaginary
     * energy.
     */
    fun inverseTransformOrNull(values: List<ComplexNum>): DoubleArray? {
        if (values.size > MAX_SAMPLES) return null
        if (values.any { !it.re.isFinite() || !it.im.isFinite() }) return null
        if (!hasHermitianSymmetry(values)) return null
        return inverseUnchecked(values)
    }

    /** Whether mirror bins are conjugates, to 1e-9 of the largest component. */
    private fun hasHermitianSymmetry(values: List<ComplexNum>): Boolean {
        val n = values.size
        if (n == 0) return true
        var scale = 1.0
        for (value in values) {
            scale = maxOf(scale, abs(value.re), abs(value.im))
        }
        val tolerance = 1e-9 * scale
        for (k in 0 until n) {
            val mirror = values[(n - k) % n]
            if ((mirror - values[k].conjugate).modulus > tolerance) return false
        }
        return true
    }

    private fun inverseUnchecked(values: List<ComplexNum>): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        for (j in 0 until n) {
            var sum = 0.0
            for (k in 0 until n) {
                val angle = 2 * PI * j * k / n
                val v = values[k]
                sum += v.re * cos(angle) - v.im * sin(angle)
            }
            out[j] = sum / n
        }
        return out
    }

    /**
     * The values a truncated series takes at a list of points, so the graph
     * can draw the two curves together.
     */
    fun sample(series: Series, from: Double, to: Double, count: Int): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        if (count < 2) return out
        val step = (to - from) / (count - 1)
        for (i in 0 until count) {
            val x = from + step * i
            out.add(x to series.evaluate(x))
        }
        return out
    }

    /**
     * The values a function takes at a list of points.
     */
    fun sampleFunction(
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
            val y = Evaluator.eval(function, mapOf(variable.lowercase() to x)).valueOrNull() ?: continue
            if (!y.isFinite()) continue
            out.add(x to y)
        }
        return out
    }

    /** The expression for the truncated series, for the explanation. */
    fun renderFunction(function: Node): String = NodePrinter.print(function)
}
