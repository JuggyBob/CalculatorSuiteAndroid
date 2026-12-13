package com.calcsuite.engine.algebra.inequality

import com.calcsuite.core.Poly
import com.calcsuite.core.Rat

/**
 * A rational function of one variable: `num(x) / den(x)` with exact rational
 * coefficients.
 *
 * The numerator and denominator are kept exactly as they were built, with **no
 * cancelling**. That is deliberate: in `(x^2 - 4) / (x - 2)` the factor `x - 2`
 * appears in both, and cancelling it would silently put `2` back into the
 * domain even though the original expression is undefined there. Keeping both
 * polynomials means the zeros of the denominator stay excluded. [domain]
 * carries any additional excluded points introduced by operations such as a
 * negative power, without changing the represented value.
 */
class RatFun(val num: Poly, val den: Poly, val domain: Poly = Poly.ONE) {

    companion object {
        val ONE = RatFun(Poly.ONE, Poly.ONE)
    }

    /** The product of two rational functions, including both original domains. */
    operator fun times(other: RatFun): RatFun =
        RatFun(num * other.num, den * other.den, domain * other.domain)

    /** The value at [x], or null when the expression is undefined there. */
    fun evaluate(x: Rat): Rat? {
        if (den.evaluate(x).isZero() || domain.evaluate(x).isZero()) return null
        return num.evaluate(x) / den.evaluate(x)
    }

    /** The sign of the function at [x]; 0 when it is zero, null when undefined. */
    fun signAt(x: Rat): Int? {
        val d = den.evaluate(x)
        if (d.isZero() || domain.evaluate(x).isZero()) return null
        // The sign of a quotient is the sign of its numerator times the sign of
        // its denominator.
        return num.evaluate(x).signum() * d.signum()
    }

    /** True when the function has a pole or another excluded point at [x]. */
    fun isPoleAt(x: Rat): Boolean = den.evaluate(x).isZero() || domain.evaluate(x).isZero()

    override fun toString(): String = "$num / $den"
}

/**
 * Converts an expression into a rational function of [variable], or returns
 * null when that is not possible.
 *
 * Returns null for anything the solver would have to approximate: a logarithm,
 * a square root of a non-constant, a sine. Those forms still get solved, but
 * through the numeric path, and the difference is reported to the user.
 */
fun IExpr.toRationalFunction(variable: String): RatFun? {
    fun constant(v: Rat) = RatFun(Poly.constant(v), Poly.ONE)
    return when (this) {
        is IExpr.Num -> constant(value)
        is IExpr.Var ->
            if (name == variable) RatFun(Poly.monomial(1), Poly.ONE) else null
        is IExpr.Neg -> a.toRationalFunction(variable)?.let { RatFun(it.num * Rat.of(-1L), it.den, it.domain) }
        is IExpr.Add -> {
            val a = a.toRationalFunction(variable) ?: return null
            val b = b.toRationalFunction(variable) ?: return null
            RatFun(a.num * b.den + b.num * a.den, a.den * b.den, a.domain * b.domain)
        }
        is IExpr.Sub -> {
            val a = a.toRationalFunction(variable) ?: return null
            val b = b.toRationalFunction(variable) ?: return null
            RatFun(a.num * b.den - b.num * a.den, a.den * b.den, a.domain * b.domain)
        }
        is IExpr.Mul -> {
            val a = a.toRationalFunction(variable) ?: return null
            val b = b.toRationalFunction(variable) ?: return null
            RatFun(a.num * b.num, a.den * b.den, a.domain * b.domain)
        }
        is IExpr.Div -> {
            val a = a.toRationalFunction(variable) ?: return null
            val b = b.toRationalFunction(variable) ?: return null
            if (b.num.isZero()) return null   // division by zero
            RatFun(a.num * b.den, a.den * b.num, a.domain * b.domain)
        }
        is IExpr.Pow -> {
            val exponent = (b as? IExpr.Num)?.value?.toBigIntegerOrNull() ?: return null
            // coerceAtMost used to silently turn x^65 into x^64 and give a
            // confidently wrong answer. Let the numeric path handle big powers.
            if (exponent.abs() > java.math.BigInteger.valueOf(64)) return null
            // Convert the base once. Re-converting it on every repetition
            // made nested powers (((x^64)^64)^64) recompute their inner
            // conversions exponentially often (04-14).
            val baseRat = a.toRationalFunction(variable) ?: return null
            if (exponent.signum() == 0) {
                // 04-9: expr^0 is 1 only where expr is defined. Carry the
                // base's excluded points in the domain (its denominator and
                // domain factors) instead of returning a domain-free ONE,
                // so poles such as the 2 in (1/(x-2))^0 stay excluded. A
                // non-rational base already returned null above, i.e. the
                // numeric path, whose evaluator keeps NaN bases NaN.
                return RatFun(Poly.ONE, Poly.ONE, baseRat.den * baseRat.domain)
            }
            // Cap the *total* degree of the accumulated power, not just the
            // single-node exponent: with per-node caps alone, nested powers
            // still materialise x^262144 (04-14). Past the cap, bail to the
            // numeric path exactly as for a single exponent above 64.
            fun withinCap(candidate: RatFun): Boolean =
                candidate.num.degree <= 64 && candidate.den.degree <= 64
            if (exponent.signum() >= 0) {
                var acc = constant(Rat.ONE)
                repeat(exponent.toInt()) {
                    acc = acc * baseRat
                    if (!withinCap(acc)) return null
                }
                acc
            } else {
                val positive = exponent.negate().toInt()
                var acc = constant(Rat.ONE)
                repeat(positive) {
                    acc = acc * baseRat
                    if (!withinCap(acc)) return null
                }
                if (acc.num.isZero()) return null
                // The reciprocal has the positive power's denominator as its
                // numerator, but the base's excluded points must remain excluded.
                // Those points lived in acc.den, which is no longer the divisor.
                RatFun(acc.den, acc.num, acc.den * acc.domain)
            }
        }
        is IExpr.Call -> null
    }
}

/** The variables that appear in an expression, in the order they were seen. */
fun IExpr.variables(into: MutableList<String> = mutableListOf()): List<String> {
    when (this) {
        is IExpr.Num -> Unit
        is IExpr.Var -> if (name !in into) into.add(name)
        is IExpr.Neg -> a.variables(into)
        is IExpr.Add -> { a.variables(into); b.variables(into) }
        is IExpr.Sub -> { a.variables(into); b.variables(into) }
        is IExpr.Mul -> { a.variables(into); b.variables(into) }
        is IExpr.Div -> { a.variables(into); b.variables(into) }
        is IExpr.Pow -> { a.variables(into); b.variables(into) }
        is IExpr.Call -> args.forEach { it.variables(into) }
    }
    return into
}

/** Every function name that appears in an expression. */
fun IExpr.functions(into: MutableSet<String> = mutableSetOf()): Set<String> {
    when (this) {
        is IExpr.Num, is IExpr.Var -> Unit
        is IExpr.Neg -> a.functions(into)
        is IExpr.Add -> { a.functions(into); b.functions(into) }
        is IExpr.Sub -> { a.functions(into); b.functions(into) }
        is IExpr.Mul -> { a.functions(into); b.functions(into) }
        is IExpr.Div -> { a.functions(into); b.functions(into) }
        is IExpr.Pow -> { a.functions(into); b.functions(into) }
        is IExpr.Call -> { into.add(name); args.forEach { it.functions(into) } }
    }
    return into
}
