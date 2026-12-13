package com.calcsuite.engine.advanced

import com.calcsuite.engine.calculus.CalculusFunctions
import com.calcsuite.engine.calculus.Constants
import com.calcsuite.engine.calculus.Node
import kotlin.math.abs

/**
 * Evaluates an expression tree over the complex numbers.
 *
 * The arithmetic and the functions of the real engine are the same ones;
 * what changes is that every value carries an imaginary part, and the
 * functions that are multi-valued are taken on their principal branch.
 */
object ComplexEvaluator {

    /**
     * The deepest expression tree that will be evaluated.
     *
     * The text parser is hardened separately, but a tree can also be built in
     * code. A very deep chain would exhaust the stack before producing an
     * answer; 200 levels is far more than any expression written by hand.
     */
    private const val MAX_DEPTH = 200

    /**
     * The value of a tree at a point.
     *
     * Returns null when the value is not defined there, when the tree is too
     * deep, or when the result is not finite.
     */
    fun eval(node: Node, environment: Map<String, ComplexNum>): ComplexNum? =
        eval(node, environment, 0)

    private fun eval(
        node: Node,
        environment: Map<String, ComplexNum>,
        depth: Int,
    ): ComplexNum? {
        if (depth > MAX_DEPTH) return null
        val value = when (node) {
            is Node.Num -> ComplexNum(node.value, 0.0)
            // The parser keeps the spelling the user typed, so π/τ/φ need to
            // resolve through the same constant table as pi/tau/phi (and `p`,
            // which the parser normalises to "pi" before it gets here).
            is Node.Const -> Constants.value(node.name)?.let { ComplexNum(it, 0.0) }
            is Node.Var -> environment[node.name.lowercase()]
            is Node.Neg -> eval(node.a, environment, depth + 1)?.let { -it }
            is Node.Add -> {
                val a = eval(node.a, environment, depth + 1) ?: return null
                val b = eval(node.b, environment, depth + 1) ?: return null
                a + b
            }
            is Node.Sub -> {
                val a = eval(node.a, environment, depth + 1) ?: return null
                val b = eval(node.b, environment, depth + 1) ?: return null
                a - b
            }
            is Node.Mul -> {
                val a = eval(node.a, environment, depth + 1) ?: return null
                val b = eval(node.b, environment, depth + 1) ?: return null
                a * b
            }
            is Node.Div -> {
                val a = eval(node.a, environment, depth + 1) ?: return null
                val b = eval(node.b, environment, depth + 1) ?: return null
                // 09-5: the scaled division handles tiny and huge finite
                // divisors; only an exact zero divisor is undefined here
                // (non-finite results are filtered by the caller below).
                if (b.isZero) null else a / b
            }
            is Node.Pow -> {
                val a = eval(node.a, environment, depth + 1) ?: return null
                val b = eval(node.b, environment, depth + 1) ?: return null
                if (b.im == 0.0 && b.re == Math.rint(b.re)) {
                    if (b.re < Int.MIN_VALUE.toDouble() || b.re > Int.MAX_VALUE.toDouble()) return null
                    val exponent = b.re.toInt()
                    if (!ComplexNum.isValidPowerExponent(exponent)) return null
                    a.pow(exponent)
                } else {
                    a.pow(b)
                }
            }
            is Node.Fun -> {
                // sqr/square/cube/pow are powers and nroot is root; normalise
                // before dispatch so code-built trees behave like parsed ones.
                val normalised = CalculusFunctions.rewrite(node)
                if (normalised !== node) {
                    eval(normalised, environment, depth + 1)
                } else {
                    val args = node.args.map { eval(it, environment, depth + 1) ?: return null }
                    apply(node.name, args)
                }
            }
        }
        // exp of a large number, ln(0), an overflowing power or a division by
        // zero can all produce NaN or infinity. None of them is an answer.
        return value?.takeIf { it.isFinite }
    }

    /** The value of a function of the complex numbers. */
    fun apply(name: String, args: List<ComplexNum>): ComplexNum? = when (name) {
        "sin" -> args.firstOrNull()?.sin()
        "cos" -> args.firstOrNull()?.cos()
        "tan" -> args.firstOrNull()?.tan()
        "sec" -> args.firstOrNull()?.let { ComplexNum(1.0, 0.0) / it.cos() }
        "csc" -> args.firstOrNull()?.let { ComplexNum(1.0, 0.0) / it.sin() }
        "cot" -> args.firstOrNull()?.let { it.cos() / it.sin() }
        "sinh" -> args.firstOrNull()?.sinh()
        "cosh" -> args.firstOrNull()?.cosh()
        "tanh" -> args.firstOrNull()?.tanh()
        "exp" -> args.firstOrNull()?.exp()
        "ln" -> args.firstOrNull()?.ln()
        "log" -> when (args.size) {
            2 -> {
                val base = args[1]
                val baseLog = base.ln()
                // 09-5: a tiny positive base is a perfectly good base; only
                // 0 (log undefined) and 1 (log = 0) are rejected.
                if (base.isZero || baseLog.isZero) null else args[0].ln() / baseLog
            }
            else -> args.firstOrNull()?.log10()
        }
        "log2" -> args.firstOrNull()?.ln()?.let { it / ComplexNum(Math.log(2.0), 0.0) }
        "sqrt" -> args.firstOrNull()?.sqrt()
        "cbrt" -> args.firstOrNull()?.let { z ->
            // The principal cube root is the one whose argument is the
            // smallest in absolute value, so it lies between −π/3 and π/3.
            z.roots(3).minByOrNull { abs(it.argument) }
        }
        "root", "nroot" -> args.firstOrNull()?.let { z ->
            args.getOrNull(1)?.let { k ->
                when {
                    k.im == 0.0 && k.re == Math.rint(k.re) &&
                        k.re in 1.0..ComplexNum.MAX_ROOTS.toDouble() ->
                        z.roots(k.re.toInt()).minByOrNull { abs(it.argument) }
                    k.im == 0.0 && k.re != 0.0 -> z.pow(ComplexNum(1.0 / k.re, 0.0))
                    else -> null
                }
            }
        }
        // Defensive support for callers that use apply() directly; parsed
        // calls arrive as Node.Pow after CalculusFunctions.rewrite.
        "sqr", "square" -> args.firstOrNull()?.let { it * it }
        "cube" -> args.firstOrNull()?.let { it * it * it }
        "pow" -> args.firstOrNull()?.let { z -> args.getOrNull(1)?.let { z.pow(it) } }
        "abs" -> args.firstOrNull()?.let { ComplexNum(it.modulus, 0.0) }
        "sign" -> args.firstOrNull()?.let {
            if (it.isZero) ComplexNum(0.0, 0.0) else it / ComplexNum(it.modulus, 0.0)
        }
        "atan" -> args.firstOrNull()?.let { z ->
            // The principal value of the arctangent, from the logarithm.
            val i = ComplexNum(0.0, 1.0)
            val onePlus = ComplexNum(1.0, 0.0) + i * z
            val oneMinus = ComplexNum(1.0, 0.0) - i * z
            (onePlus.ln() - oneMinus.ln()) / (i * ComplexNum(2.0, 0.0))
        }
        "asin" -> args.firstOrNull()?.let { z ->
            // The principal value, asin(z) = −i·ln(iz + √(1 − z²)).
            val i = ComplexNum(0.0, 1.0)
            val root = (ComplexNum(1.0, 0.0) - z * z).sqrt()
            (i * z + root).ln() * ComplexNum(0.0, -1.0)
        }
        "acos" -> args.firstOrNull()?.let { z ->
            // The principal value, acos(z) = π/2 − asin(z).
            val i = ComplexNum(0.0, 1.0)
            val root = (ComplexNum(1.0, 0.0) - z * z).sqrt()
            val asin = (i * z + root).ln() * ComplexNum(0.0, -1.0)
            ComplexNum(Math.PI / 2, 0.0) - asin
        }
        "asinh" -> args.firstOrNull()?.let { z ->
            // Principal value: asinh(z) = ln(z + √(z² + 1)).
            (z + (z * z + ComplexNum(1.0, 0.0)).sqrt()).ln()
        }
        "acosh" -> args.firstOrNull()?.let { z ->
            // Principal value: acosh(z) = ln(z + √(z − 1)·√(z + 1)). The
            // product form is used rather than √(z² − 1) so the branch
            // agrees on both sides of the cut and never forms z².
            val root = (z - ComplexNum(1.0, 0.0)).sqrt() * (z + ComplexNum(1.0, 0.0)).sqrt()
            (z + root).ln()
        }
        "atanh" -> args.firstOrNull()?.let { z ->
            // Principal value: atanh(z) = ½·(ln(1 + z) − ln(1 − z)).
            val half = ComplexNum(0.5, 0.0)
            half * ((ComplexNum(1.0, 0.0) + z).ln() - (ComplexNum(1.0, 0.0) - z).ln())
        }
        // 09-6: ℂ has no natural order, so min/max use lexicographic
        // (real, imaginary) ordering and return the winning argument
        // unchanged - never a copy with its imaginary part discarded.
        "min" -> args.minWithOrNull(compareBy<ComplexNum> { it.re }.thenBy { it.im })
        "max" -> args.maxWithOrNull(compareBy<ComplexNum> { it.re }.thenBy { it.im })
        else -> null
    }
}
