package com.calcsuite.engine.advanced

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A complex number, `re + im·i`.
 *
 * The operations follow the standard conventions, and the branch choices are
 * the principal ones:
 *
 * - The **argument** is in `(−π, π]`, so `arg(−1) = π`.
 * - The **principal logarithm** has an imaginary part in `(−π, π]`, which is
 *   the usual branch of the complex logarithm.
 * - The **principal square root** and the `n`-th roots come from the
 *   principal logarithm, so the principal root of a negative real number is
 *   the one with a non-negative imaginary part.
 *
 * Where a function has more than one value, the tool offers all of them
 * rather than hiding the choice.
 */
data class ComplexNum(val re: Double, val im: Double = 0.0) {

    // ------------------------------------------------------------ arithmetic

    operator fun plus(o: ComplexNum) = ComplexNum(re + o.re, im + o.im)
    operator fun minus(o: ComplexNum) = ComplexNum(re - o.re, im - o.im)
    operator fun times(o: ComplexNum) = ComplexNum(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun unaryMinus() = ComplexNum(-re, -im)

    operator fun div(o: ComplexNum): ComplexNum {
        if (o.isZero) return ComplexNum(Double.NaN, Double.NaN)
        if (!isFinite || !o.isFinite) return ComplexNum(Double.NaN, Double.NaN)
        // Smith's scaled division avoids forming |o|², which overflows for
        // operands such as 1e200 and underflows for very small divisors.
        val scale = maxOf(abs(o.re), abs(o.im))
        val divisorRe = o.re / scale
        val divisorIm = o.im / scale
        return if (abs(divisorRe) >= abs(divisorIm)) {
            val ratio = divisorIm / divisorRe
            val denominator = divisorRe + divisorIm * ratio
            ComplexNum(
                (re / scale + (im / scale) * ratio) / denominator,
                ((im / scale) - (re / scale) * ratio) / denominator,
            )
        } else {
            val ratio = divisorRe / divisorIm
            val denominator = divisorIm + divisorRe * ratio
            ComplexNum(
                ((im / scale) + (re / scale) * ratio) / denominator,
                ((im / scale) * ratio - (re / scale)) / denominator,
            )
        }
    }

    /** The modulus, `|z|`. */
    val modulus: Double get() = hypot(re, im)

    /** The conjugate, `z̄`. */
    val conjugate: ComplexNum get() = ComplexNum(re, -im)

    /**
     * The principal argument, in `(−π, π]`.
     */
    val argument: Double get() = atan2(im, re).let { if (it <= -Math.PI) Math.PI else it }

    /** True when the imaginary part is zero to working precision. */
    val isReal: Boolean get() = abs(im) < 1e-12

    /** True when both parts are finite, so the number can be shown as an answer. */
    val isFinite: Boolean get() = re.isFinite() && im.isFinite()

    /** True when the number is exactly zero. */
    val isZero: Boolean get() = re == 0.0 && im == 0.0

    // --------------------------------------------------------- transcendental

    /** The complex exponential, `e^z`. */
    fun exp(): ComplexNum {
        val factor = exp(re)
        return ComplexNum(factor * cos(im), factor * sin(im))
    }

    /**
     * The principal logarithm, `ln|z| + i·arg(z)`.
     *
     * The imaginary part is in `(−π, π]`, so the logarithm is single-valued
     * only on the slit plane.
     */
    fun ln(): ComplexNum {
        if (isZero) return ComplexNum(Double.NEGATIVE_INFINITY, 0.0)
        return ComplexNum(ln(modulus), argument)
    }

    /** The principal logarithm base ten. */
    fun log10(): ComplexNum = ln() / ComplexNum(ln(10.0), 0.0)

    /**
     * The principal power, `z^w = e^(w·ln z)`.
     *
     * For a whole-number power the exact repeated multiplication is used, so
     * the answer does not drift the way the exponential form does.
     */
    fun pow(w: ComplexNum): ComplexNum {
        if (w.im == 0.0 && w.re == Math.rint(w.re)) {
            require(w.re >= Int.MIN_VALUE.toDouble() && w.re <= Int.MAX_VALUE.toDouble()) {
                "The integer exponent is outside the supported range."
            }
            val exponent = w.re.toInt()
            require(isValidPowerExponent(exponent)) {
                "Integer exponents must be between -$MAX_POWER_EXPONENT and $MAX_POWER_EXPONENT."
            }
            return pow(exponent)
        }
        if (isZero) {
            // 09-2: 0^w is 0 only when Re(w) > 0. For Re(w) < 0 it blows
            // up, and for Re(w) = 0 with Im(w) != 0 the phase has no limit.
            // Both are undefined (NaN), so callers filter them out instead
            // of presenting a fabricated 0.
            return if (w.re > 0.0) ComplexNum(0.0, 0.0) else ComplexNum(Double.NaN, Double.NaN)
        }
        return (ln() * w).exp()
    }

    /** An integer power, by repeated multiplication. */
    fun pow(n: Int): ComplexNum {
        require(isValidPowerExponent(n)) {
            "Integer exponents must be between -$MAX_POWER_EXPONENT and $MAX_POWER_EXPONENT."
        }
        if (n == 0) return ComplexNum(1.0, 0.0)
        if (n < 0) return ComplexNum(1.0, 0.0) / pow(-n)
        var acc = ComplexNum(1.0, 0.0)
        var base = this
        var k = n
        while (k > 0) {
            if (k and 1 == 1) acc = acc * base
            base = base * base
            k = k shr 1
        }
        return acc
    }

    /**
     * The principal square root, the one with a non-negative real part.
     */
    fun sqrt(): ComplexNum {
        if (isZero) return ComplexNum(0.0, 0.0)
        if (!isFinite) return ComplexNum(Double.NaN, Double.NaN)
        // Scale first so even hypot(re, im) cannot overflow. The square root
        // of the scaled number is finite, and sqrt(scale) restores its size.
        val scale = maxOf(abs(re), abs(im))
        val scaledRe = re / scale
        val scaledIm = im / scale
        val scaledModulus = hypot(scaledRe, scaledIm)
        val rootScale = sqrt(scale)
        return if (scaledRe >= 0.0) {
            val a = sqrt((scaledModulus + scaledRe) / 2.0)
            val b = if (a == 0.0) 0.0 else scaledIm / (2.0 * a)
            ComplexNum(a * rootScale, b * rootScale)
        } else {
            val a = sqrt((scaledModulus + scaledRe) / 2.0)
            val bMagnitude = sqrt((scaledModulus - scaledRe) / 2.0)
            // The sign of the imaginary part follows scaledIm; scaledIm = -0.0
            // is not < 0.0, so a negative real keeps its +i root (arg = pi).
            val b = if (scaledIm < 0.0) -bMagnitude else bMagnitude
            ComplexNum(a * rootScale, b * rootScale)
        }
    }

    /**
     * All the `n`-th roots, evenly spaced on the circle of radius
     * `|z|^(1/n)`. Root materialisation is bounded by [MAX_ROOTS].
     */
    fun roots(n: Int): List<ComplexNum> {
        require(isValidRootCount(n)) {
            "The root count must be between 1 and $MAX_ROOTS."
        }
        val radius = modulus.pow(1.0 / n)
        val start = argument / n
        return (0 until n).map { k ->
            val angle = start + 2 * Math.PI * k / n
            ComplexNum(radius * cos(angle), radius * sin(angle))
        }
    }

    // --------------------------------------------------------- trigonometry

    fun sin(): ComplexNum {
        // sin(a+bi) = sin a cosh b + i cos a sinh b
        val s = sin(re) * cosh(im)
        val c = cos(re) * sinh(im)
        return ComplexNum(s, c)
    }

    fun cos(): ComplexNum {
        // cos(a+bi) = cos a cosh b - i sin a sinh b
        val c = cos(re) * cosh(im)
        val s = sin(re) * sinh(im)
        return ComplexNum(c, -s)
    }

    fun tan(): ComplexNum = sin() / cos()

    fun sinh(): ComplexNum {
        val s = sinh(re) * cos(im)
        val c = cosh(re) * sin(im)
        return ComplexNum(s, c)
    }

    fun cosh(): ComplexNum {
        val c = cosh(re) * cos(im)
        val s = sinh(re) * sin(im)
        return ComplexNum(c, s)
    }

    fun tanh(): ComplexNum = sinh() / cosh()

    // -------------------------------------------------------------- display

    /** The Cartesian form, `a + bi`. */
    fun cartesian(): String {
        if (isZero) return "0"
        // 09-3: only an exactly-zero imaginary part is dropped. A tiny one
        // is shown (formatReal writes it in scientific notation) instead of
        // being silently swallowed by the 1e-12 isReal threshold.
        if (im == 0.0) return formatReal(re)
        val imaginary = "${formatReal(abs(im))}i"
        if (re == 0.0) return if (im < 0) "−$imaginary" else imaginary
        return "${formatReal(re)} ${if (im < 0) "−" else "+"} $imaginary"
    }

    /** The polar form, `r·e^(iθ)` with the angle in degrees or radians. */
    fun polar(degrees: Boolean = true): String {
        val r = modulus
        val theta = argument
        val angle = if (degrees) theta * 180 / Math.PI else theta
        val unit = if (degrees) "°" else " rad"
        return "${formatReal(r)}·e^(i·${formatReal(angle)}$unit)"
    }

    /** The rectangular form with the angle in radians. */
    fun polarRectangular(): String {
        val r = modulus
        val theta = argument
        return "${formatReal(r)}·(cos ${formatReal(theta)} + i·sin ${formatReal(theta)})"
    }

    override fun toString(): String = cartesian()

    companion object {
        /** Maximum number of complex roots materialised for display. */
        const val MAX_ROOTS = 64

        /** Maximum magnitude of an integer power accepted by the calculator. */
        const val MAX_POWER_EXPONENT = 1024

        fun isValidRootCount(n: Int): Boolean = n in 1..MAX_ROOTS

        fun isValidPowerExponent(n: Int): Boolean = n in -MAX_POWER_EXPONENT..MAX_POWER_EXPONENT

        /** The number zero. */
        val ZERO = ComplexNum(0.0, 0.0)
        val ONE = ComplexNum(1.0, 0.0)
        val I = ComplexNum(0.0, 1.0)

        /** Builds a number from a real part and an imaginary part. */
        fun of(re: Double, im: Double = 0.0) = ComplexNum(re, im)

        /** Euler's formula, `e^(iθ) = cos θ + i·sin θ`. */
        fun euler(theta: Double) = ComplexNum(cos(theta), sin(theta))
    }
}

/** The hyperbolic cosine. */
private fun cosh(x: Double): Double = (exp(x) + exp(-x)) / 2

/** The hyperbolic sine. */
private fun sinh(x: Double): Double = (exp(x) - exp(-x)) / 2

/** A real number written the way the rest of the app writes them. */
fun formatReal(value: Double): String {
    if (value.isNaN()) return "undefined"
    if (value.isInfinite()) return if (value > 0) "∞" else "−∞"
    if (value == Math.floor(value) && abs(value) < 1e15) return value.toLong().toString()
    // 09-3: a nonzero value below the 6-decimal display resolution would
    // otherwise print as "0" or "-0"; write it in scientific notation.
    if (value != 0.0 && abs(value) < 5e-7) {
        val scientific = String.format(java.util.Locale.ROOT, "%.6e", value)
        val mantissa = scientific.substringBefore('e').trimEnd('0').trimEnd('.')
        val exponent = scientific.substringAfter('e').toInt()
        return "${if (mantissa.isEmpty() || mantissa == "-") "0" else mantissa}e$exponent"
    }
    var text = String.format(java.util.Locale.ROOT, "%.6f", value)
    text = text.trimEnd('0').trimEnd('.')
    return if (text.isEmpty() || text == "-") "0" else text
}
