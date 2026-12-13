package com.calcsuite.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * A real root of a polynomial.
 *
 * [exact] holds the root when it is a rational number, [display] is how the
 * root should be written, and [isExact] says whether the value is a proven
 * exact answer or a numerical approximation.
 */
data class CriticalRoot(
    val value: Double,
    val exact: Rat?,
    val display: String,
    val isExact: Boolean,
)

/**
 * Finds the real roots of a polynomial.
 *
 * The strategy is exact where the mathematics allows it:
 *
 * 1. A factor of `x` gives the root zero.
 * 2. The rational-root theorem finds every rational root; each one is divided
 *    out exactly, which often leaves a polynomial of low degree.
 * 3. A remaining quadratic is solved with the quadratic formula — exactly when
 *    the discriminant is a perfect square, otherwise in radical form.
 * 4. Anything left over has no rational root, so its roots are found
 *    numerically. That path uses a **Sturm sequence** to count the roots in an
 *    interval, which guarantees no root is missed, and the square-free part of
 *    the polynomial so that every root is simple and bisection is valid.
 *    Those roots are always labelled as approximations.
 */
object PolynomialRoots {

    /**
     * All distinct real roots of [p], sorted ascending.
     *
     * The zero polynomial has every real number as a root; that is reported as
     * an empty list here and handled by the caller.
     */
    fun realRoots(p: Poly): List<CriticalRoot> {
        if (p.isZero()) return emptyList()
        val found = mutableListOf<CriticalRoot>()

        // A factor of x means zero is a root. Every factor is removed, so the
        // root is reported once however many times it occurs.
        var work = p
        if (!work.isZero() && work.constantTerm().isZero()) {
            found.add(CriticalRoot(0.0, Rat.ZERO, "0", true))
            while (!work.isZero() && work.constantTerm().isZero()) {
                work = work.divmod(Poly.monomial(1)).first
            }
        }
        if (work.isZero() || work.isConstant()) return found.sortedBy { it.value }

        // Rational roots, divided out one at a time. Every occurrence of a
        // root is divided out before it is reported, so a repeated root is
        // reported once (slice 01 finding 4).
        while (work.degree >= 1) {
            // A linear remainder has its exact rational root directly. The
            // divisor scan in rationalRootOf would miss it whenever a scaled
            // denominator exceeds MAX_DIVISOR_SCAN (e.g. x - 1e-10 after the
            // zero factor of x^2 - 1e-10x is removed), demoting an exact root
            // to a numerical approximation and losing tiny intervals.
            val candidate = if (work.degree == 1) {
                -work.coefficient(0) / work.coefficient(1)
            } else {
                rationalRootOf(work)
            }
            if (candidate == null) break
            found.add(CriticalRoot(candidate.toDouble(), candidate, candidate.display(), true))
            // Divide out the factor (x - r). For r = 0 that factor is just x.
            val factor = if (candidate.isZero()) {
                Poly.monomial(1)
            } else {
                Poly.monomial(1) - Poly.constant(candidate)
            }
            while (work.degree >= 1) {
                val (quotient, remainder) = work.divmod(factor)
                if (!remainder.isZero()) break
                work = quotient
            }
        }
        if (work.isZero() || work.isConstant()) return found.sortedBy { it.value }

        // A remaining quadratic is solved exactly, or in radical form.
        if (work.degree == 2) {
            found.addAll(quadraticRoots(work))
            return found.sortedBy { it.value }
        }

        // Anything else is genuinely numeric.
        found.addAll(numericalRoots(work).map { CriticalRoot(it, null, "≈" + formatNumber(it), false) })
        return found.sortedBy { it.value }
    }

    // ------------------------------------------------------- rational roots

    /**
     * One rational root of [p], or null when it has none.
     *
     * Uses the rational-root theorem: a root `p/q` in lowest terms must have
     * `p` dividing the constant term and `q` dividing the leading
     * coefficient. The candidates are tested exactly, so a hit is proven.
     */
    private fun rationalRootOf(p: Poly): Rat? {
        if (p.isConstant()) return null
        val integer = integerScaled(p) ?: return null
        val constantTerm = integer.first()
        val leading = integer.last()
        if (constantTerm.signum() == 0) return Rat.ZERO
        val numerators = divisorsOf(constantTerm.abs())
        val denominators = divisorsOf(leading.abs())
        for (n in numerators) {
            for (d in denominators) {
                for (sign in intArrayOf(1, -1)) {
                    // Defensive: never build a Rat with a zero denominator,
                    // even if a future divisor source misbehaves.
                    val candidate = Rat.ofOrNull(if (sign < 0) n.negate() else n, d) ?: continue
                    if (p.evaluate(candidate).isZero()) return candidate
                }
            }
        }
        return null
    }

    /** Scales a polynomial with rational coefficients to integer coefficients. */
    private fun integerScaled(p: Poly): List<BigInteger>? {
        var lcm = BigInteger.ONE
        for (c in p.coeffs) {
            lcm = lcm.divide(lcm.gcd(c.den)).multiply(c.den)
        }
        val out = ArrayList<BigInteger>(p.coeffs.size)
        for (c in p.coeffs) {
            val scaled = c.num.multiply(lcm.divide(c.den))
            out.add(if (scaled.signum() == 0) BigInteger.ZERO else scaled)
        }
        // Strip a common factor so the divisor lists stay small.
        var g = BigInteger.ZERO
        for (v in out) g = g.gcd(v)
        if (g > BigInteger.ONE) for (i in out.indices) out[i] = out[i].divide(g)
        return out
    }

    /** Above this magnitude the divisor scan is deliberately skipped. */
    private val MAX_DIVISOR_SCAN = BigInteger.valueOf(1_000_000L)

    /**
     * Divisors of [value], as exact BigIntegers.
     *
     * Beyond [MAX_DIVISOR_SCAN] only the trivial divisor `1` is offered: the
     * rational-root search is a performance optimisation, so skipping huge
     * candidates is fine. Crucially, no `toLong()` truncation can produce a
     * zero (or negative) denominator and make `Rat.of` throw.
     */
    private fun divisorsOf(value: BigInteger): List<BigInteger> {
        if (value.signum() == 0) return listOf(BigInteger.ONE)
        val n = value.abs()
        if (n > MAX_DIVISOR_SCAN) return listOf(BigInteger.ONE)
        val out = sortedSetOf<Long>()
        val limit = n.toLong() // safe: n ≤ 1,000,000 here
        var d = 1L
        while (d * d <= limit) {
            if (n.mod(BigInteger.valueOf(d)).signum() == 0) {
                out.add(d)
                out.add(n.divide(BigInteger.valueOf(d)).toLong())
            }
            d++
        }
        return out.map { BigInteger.valueOf(it) }
    }

    // ------------------------------------------------------ quadratic roots

    /** The two roots of a quadratic, exactly when the discriminant is a square. */
    fun quadraticRoots(p: Poly): List<CriticalRoot> {
        if (p.degree != 2) return emptyList()
        val a = p.coefficient(2)
        val b = p.coefficient(1)
        val c = p.coefficient(0)
        val discriminant = b * b - Rat.of(4L) * a * c
        if (discriminant.signum() < 0) return emptyList()
        val square = discriminant.perfectSquareRoot()
        if (square != null) {
            val twoA = Rat.of(2L) * a
            val minus = (-b - square) / twoA
            // A zero discriminant is a single (repeated) root, reported once
            // (slice 01 finding 4).
            if (square.isZero()) {
                return listOf(CriticalRoot(minus.toDouble(), minus, minus.display(), true))
            }
            val plus = (-b + square) / twoA
            return listOf(
                CriticalRoot(minus.toDouble(), minus, minus.display(), true),
                CriticalRoot(plus.toDouble(), plus, plus.display(), true),
            ).sortedBy { it.value }
        }
        // Not a perfect square: the roots are irrational, so they are given in
        // radical form and their value is computed numerically.
        val twoA = Rat.of(2L) * a
        val spreadSquared = discriminant / (Rat.of(4L) * a * a)
        // The radical is an unsigned distance from the centre.
        val spread = spreadSquared.squareRootAsDouble()
        val radical = if (spreadSquared.isInteger()) {
            spreadSquared.toString()
        } else {
            "(${spreadSquared.toString()})"
        }
        val centre = (-b) / twoA
        // Each root gets its own text, so a number line can label them apart.
        val minusText = if (centre.isZero()) {
            "−√$radical"
        } else {
            "${centre.display()} − √$radical"
        }
        val plusText = if (centre.isZero()) {
            "√$radical"
        } else {
            "${centre.display()} + √$radical"
        }
        // A radical is an exact answer, not a numerical approximation. The
        // values come from stableQuadraticValues (Vieta), not centre-spread:
        // for x^2 - 10^12 x + 1 the subtraction cancels to ~0 instead of the
        // true small root 10^-12 (slice 01 finding 9).
        val (minusValue, plusValue) = stableQuadraticValues(centre, spread, c / a)
        return listOf(
            CriticalRoot(minusValue, null, minusText, true),
            CriticalRoot(plusValue, null, plusText, true),
        ).sortedBy { it.value }
    }

    // ---------------------------------------------------- numerical roots

    /**
     * The distinct real roots of a polynomial with no rational root, found
     * numerically.
     *
     * The polynomial is first made square-free so that every root is simple:
     * then a Sturm sequence counts the roots in an interval, which isolates
     * each one, and bisection finishes the job. A Sturm count of zero in an
     * interval is a proof that no root was missed.
     */
    fun numericalRoots(p: Poly, tolerance: Double = 1e-10): List<Double> {
        if (p.degree < 3) return quadraticNumeric(p)
        val squareFree = squareFreePart(p)
        if (squareFree.degree < 1) return emptyList()
        val sequence = sturmSequence(squareFree)
        val bound = cauchyBound(squareFree)
        val roots = mutableListOf<Double>()
        isolate(sequence, -bound, bound, tolerance, roots)
        return roots.sorted()
    }

    private fun quadraticNumeric(p: Poly): List<Double> {
        if (p.degree == 1) {
            val a = p.coefficient(1)
            if (a.isZero()) return emptyList()
            return listOf((-p.coefficient(0) / a).toDouble())
        }
        if (p.degree != 2) return emptyList()
        val a = p.coefficient(2)
        val b = p.coefficient(1)
        val c = p.coefficient(0)
        val discriminant = b * b - Rat.of(4L) * a * c
        if (discriminant.signum() < 0) return emptyList()
        // Stable form (slice 01 finding 9): well-conditioned large root
        // first, small root via the product c/a. Converting the exact
        // discriminant to Double up front also overflowed for huge
        // discriminants; squareRootAsDouble scales instead.
        val centre = (-b) / (Rat.of(2L) * a)
        val spreadSquared = discriminant / (Rat.of(4L) * a * a)
        val spread = spreadSquared.squareRootAsDouble()
        val (minus, plus) = stableQuadraticValues(centre, spread, c / a)
        return listOf(minus, plus).sorted()
    }

    /** The greatest common divisor of two polynomials over the rationals. */
    fun gcd(a: Poly, b: Poly): Poly {
        var x = a
        var y = b
        while (!y.isZero()) {
            val remainder = x.divmod(y).second
            x = y
            y = remainder
        }
        return if (x.isZero()) Poly.ONE else x.primitive()
    }

    /** The part of [p] whose roots are all simple; it has the same distinct roots. */
    fun squareFreePart(p: Poly): Poly {
        if (p.degree < 2) return p
        val g = gcd(p, p.derivative())
        if (g.degree < 1) return p
        val (quotient, remainder) = p.divmod(g)
        return if (remainder.isZero()) quotient else p
    }

    /** The Sturm sequence of [p]. */
    fun sturmSequence(p: Poly): List<Poly> {
        val sequence = mutableListOf(p)
        if (p.degree < 1) return sequence
        sequence.add(p.derivative())
        while (true) {
            val a = sequence[sequence.size - 2]
            val b = sequence[sequence.size - 1]
            if (b.isZero()) break
            val remainder = a.divmod(b).second
            if (remainder.isZero()) break
            sequence.add(remainder * Rat.of(-1L))
        }
        return sequence
    }

    /** The number of sign changes in the Sturm sequence at [x]. */
    fun variationsAt(sequence: List<Poly>, x: Rat): Int {
        var changes = 0
        var previous = 0
        for (poly in sequence) {
            val sign = poly.evaluate(x).signum()
            if (sign == 0) continue
            if (previous != 0 && sign != previous) changes++
            previous = sign
        }
        return changes
    }

    /** How many distinct real roots lie in `(a, b]`. */
    fun countRootsIn(sequence: List<Poly>, a: Double, b: Double): Int {
        // Exact endpoints (via BigDecimal.valueOf), not a 1e-6 grid: rounding
        // an endpoint could move a root lying near a subdivision midpoint
        // into the wrong child interval. Exact endpoints are also what make
        // a clamped Double.MAX_VALUE Cauchy bound (finding 2) usable.
        val ra = exactRat(a)
        val rb = exactRat(b)
        return (variationsAt(sequence, ra) - variationsAt(sequence, rb)).coerceAtLeast(0)
    }

    /** The finite value as an exact rational, or zero when it is not finite. */
    private fun exactRat(value: Double): Rat {
        if (!value.isFinite()) return Rat.ZERO
        val bd = BigDecimal.valueOf(value)
        return if (bd.scale() >= 0) {
            Rat.of(bd.unscaledValue(), BigInteger.TEN.pow(bd.scale()))
        } else {
            Rat.of(bd.unscaledValue().multiply(BigInteger.TEN.pow(-bd.scale())), BigInteger.ONE)
        }
    }

    private fun midpoint(a: Double, b: Double): Double =
        if ((a < 0.0) != (b < 0.0)) a / 2 + b / 2 else a + (b - a) / 2

    /** Maximum number of bisection levels before finishing the interval. */
    private const val MAX_ISOLATE_DEPTH = 256

    private fun isolate(
        sequence: List<Poly>,
        lo: Double,
        hi: Double,
        tolerance: Double,
        out: MutableList<Double>,
    ) {
        // Explicit stack instead of recursion: a single-root interval in a
        // huge Cauchy range needs ~1000 halvings to reach adjacent doubles,
        // which must not become stack depth. The depth cap is now only a
        // finishing shortcut for single-root intervals (slice 01 finding 5
        // previously fired it for count > 1 too, losing all but one root
        // when two roots lay closer than the tolerance): intervals holding
        // several roots keep splitting until each holds one root, or until
        // no representable midpoint remains between its endpoints.
        val pending = mutableListOf(Triple(lo, hi, 0))
        while (pending.isNotEmpty()) {
            val (intervalLo, intervalHi, depth) = pending.removeAt(pending.lastIndex)
            val count = countRootsIn(sequence, intervalLo, intervalHi)
            if (count <= 0) continue
            val mid = midpoint(intervalLo, intervalHi)
            val canSplit = mid != intervalLo && mid != intervalHi
            val finishedSingle = count == 1 &&
                (intervalHi - intervalLo <= tolerance || depth >= MAX_ISOLATE_DEPTH || intervalHi - intervalLo < 1e-6)
            if (!canSplit || finishedSingle) {
                out.add(bisect(sequence, intervalLo, intervalHi))
                continue
            }
            pending.add(Triple(intervalLo, mid, depth + 1))
            pending.add(Triple(mid, intervalHi, depth + 1))
        }
    }

    /**
     * The two roots centre-spread and centre+spread, computed stably: the
     * large-magnitude root by adding same-sign quantities, the small one
     * from the product of the roots ([product] = c/a) divided by the large
     * root (Vieta). Centre-spread alone loses the small root entirely when
     * centre >> spread (slice 01 finding 9).
     */
    private fun stableQuadraticValues(centre: Rat, spread: Double, product: Rat): Pair<Double, Double> {
        val centreValue = centre.toDouble()
        if (centre.isZero() || spread == 0.0) {
            return (centreValue - spread) to (centreValue + spread)
        }
        val large = if (centre.signum() > 0) centreValue + spread else centreValue - spread
        val small = if (large.isFinite() && large != 0.0) {
            val mc = MathContext(34, RoundingMode.HALF_UP)
            product.toBigDecimal(mc).divide(BigDecimal.valueOf(large), mc).toDouble()
        } else {
            product.toDouble() / large
        }
        return if (centre.signum() > 0) small to large else large to small
    }

    /** Finds the root inside `(lo, hi]` by bisection on the square-free part. */
    private fun bisect(sequence: List<Poly>, lo: Double, hi: Double): Double {
        val poly = sequence.first()
        var a = lo
        var b = hi
        // Signs are evaluated exactly at the endpoint, converted with
        // BigDecimal.valueOf: a Double evaluation over/underflows (to
        // Infinity/NaN) for the extreme-magnitude coefficients that a
        // clamped Cauchy bound (finding 2) can now produce, and a product
        // sign test underflows to zero for tiny values. The iteration cap
        // 2200 exceeds the number of halvings needed to separate any two
        // distinct finite doubles; in practice the width or stagnation stop
        // below ends the loop far sooner.
        var faSign = poly.evaluate(exactRat(a)).signum()
        repeat(MAX_BISECT_ITERATIONS) {
            val mid = midpoint(a, b)
            if (mid == a || mid == b) return mid
            // Relative stop (slice 01 finding 7): the old absolute 1e-15
            // width left a root near 1e-12 with ~5e-4 relative error.
            val widthStop = maxOf(1e-18, kotlin.math.abs(mid) * 1e-15)
            if (b - a <= widthStop) return mid
            val fmSign = poly.evaluate(exactRat(mid)).signum()
            if (fmSign == 0) return mid
            if (faSign != 0 && (faSign < 0) != (fmSign < 0)) {
                b = mid
            } else {
                a = mid
                faSign = fmSign
            }
        }
        return midpoint(a, b)
    }

    private const val MAX_BISECT_ITERATIONS = 2200

    /** A bound beyond which the polynomial has no real roots (Cauchy's bound). */
    private fun cauchyBound(p: Poly): Double {
        if (p.isConstant()) return 1.0
        val leading = p.coefficient(p.degree)
        if (leading.isZero()) return Double.MAX_VALUE
        // Ratios are formed exactly, in the rationals: converting either
        // coefficient to Double first overflows to Infinity (or underflows
        // the leading coefficient to 0.0) for extreme magnitudes, which
        // used to fall back to 1.0 and silently discard every root outside
        // [-1, 1] (slice 01 finding 2). The exact bound is converted once,
        // at the end, and clamped to Double.MAX_VALUE instead of resetting
        // to a bound smaller than the true one.
        var max = Rat.ZERO
        for (i in 0 until p.degree) {
            val ratio = p.coefficient(i).abs() / leading.abs()
            if (ratio > max) max = ratio
        }
        val bound = (Rat.ONE + max).toBigDecimal(MathContext(34, RoundingMode.HALF_UP)).toDouble()
        return if (bound.isFinite()) bound else Double.MAX_VALUE
    }
}
