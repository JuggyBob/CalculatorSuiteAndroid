package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.map
import com.calcsuite.core.ok
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Symbolic differentiation (chain rule applied to the tree) plus numerical
 * differentiation for partials and for expressions we do not differentiate
 * symbolically.
 */
object DifferentiationEngine {

    fun derivative(expr: String, varName: String = "x"): CalcResult<DerivativeResult> = guarded {
        val parsed = CalculusParser.parse(expr)
        if (parsed is CalcResult.Err) return err(parsed.error.kind, parsed.error.message, parsed.error.l10n)
        val node = (parsed as CalcResult.Ok).value
        val d = when (val r = differentiate(node, varName.lowercase())) {
            is CalcResult.Err -> return err(r.error.kind, r.error.message, r.error.l10n)
            is CalcResult.Ok -> r.value
        }
        val simplified = Simplifier.simplify(d)
        return ok(
            DerivativeResult(
                expression = NodePrinter.print(node),
                derivative = NodePrinter.print(simplified),
                steps = derivativeSteps(node, varName.lowercase()),
                numericAt = null,
            ),
        )
    }

    /**
     * Symbolic derivative of [n] with respect to [v].
     *
     * The result is simplified. That matters for more than tidiness: applying
     * the quotient rule to a constant such as `(5/2^1)/10` produces a
     * denominator of `(2^1)^2`, and repeating that leaves a removable
     * singularity that evaluates as undefined even though the derivative is
     * exactly zero. Simplifying collapses those to `0` before they can be
     * mistaken for a genuinely undefined derivative.
     */
    fun differentiate(n: Node, v: String): CalcResult<Node> = guarded {
        differentiateRaw(n, v).map { Simplifier.simplify(it) }
    }

    private fun differentiateRaw(n: Node, v: String): CalcResult<Node> {
        return when (n) {
            is Node.Num -> ok(Node.Num(0.0))
            is Node.Const -> ok(Node.Num(0.0))
            is Node.Var -> ok(if (n.name.lowercase() == v) Node.Num(1.0) else Node.Num(0.0))
            is Node.Neg -> {
                val d = differentiateRaw(n.a, v)
                if (d is CalcResult.Err) d else ok(Node.Neg((d as CalcResult.Ok).value))
            }
            is Node.Add -> combine(n.a, n.b, v) { x, y -> Node.Add(x, y) }
            is Node.Sub -> combine(n.a, n.b, v) { x, y -> Node.Sub(x, y) }
            is Node.Mul -> {
                val da = differentiateRaw(n.a, v)
                val db = differentiateRaw(n.b, v)
                if (da is CalcResult.Err) da
                else if (db is CalcResult.Err) db
                else {
                    val (xa, xb) = (da as CalcResult.Ok).value to (db as CalcResult.Ok).value
                    ok(Node.Add(Node.Mul(xa, n.b), Node.Mul(n.a, xb)))
                }
            }
            is Node.Div -> {
                val da = differentiateRaw(n.a, v)
                val db = differentiateRaw(n.b, v)
                if (da is CalcResult.Err) da
                else if (db is CalcResult.Err) db
                else {
                    val (xa, xb) = (da as CalcResult.Ok).value to (db as CalcResult.Ok).value
                    val num = Node.Sub(Node.Mul(xa, n.b), Node.Mul(n.a, xb))
                    ok(Node.Div(num, Node.Pow(n.b, Node.Num(2.0))))
                }
            }
            is Node.Pow -> powerDerivative(n, v)
            is Node.Fun -> {
                val rewritten = CalculusFunctions.rewrite(n)
                if (rewritten !== n) differentiateRaw(rewritten, v) else functionDerivative(n, v)
            }
        }
    }

    private inline fun combine(a: Node, b: Node, v: String, f: (Node, Node) -> Node): CalcResult<Node> {
        val da = differentiateRaw(a, v)
        if (da is CalcResult.Err) return da
        val db = differentiateRaw(b, v)
        if (db is CalcResult.Err) return db
        return ok(f((da as CalcResult.Ok).value, (db as CalcResult.Ok).value))
    }

    private fun powerDerivative(n: Node.Pow, v: String): CalcResult<Node> {
        val a = n.a
        val b = n.b
        val da = differentiateRaw(a, v)
        if (da is CalcResult.Err) return da
        val db = differentiateRaw(b, v)
        if (db is CalcResult.Err) return db
        val daV = (da as CalcResult.Ok).value
        val dbV = (db as CalcResult.Ok).value
        if (isZero(dbV)) {
            val powerTerm = Node.Mul(b, Node.Pow(a, Node.Sub(b, Node.Num(1.0))))
            return ok(Node.Mul(powerTerm, daV))
        }
        if (isZero(daV)) {
            val logTerm = Node.Mul(n, Node.Fun("ln", listOf(a)))
            return ok(Node.Mul(logTerm, dbV))
        }
        val term1 = Node.Mul(dbV, Node.Fun("ln", listOf(a)))
        val term2 = Node.Mul(Node.Mul(b, daV), Node.Div(Node.Num(1.0), a))
        return ok(Node.Mul(n, Node.Add(term1, term2)))
    }

    private fun functionDerivative(n: Node.Fun, v: String): CalcResult<Node> {
        // 06-17: trees built in code bypass the parser's arity check; refuse
        // here too instead of silently differentiating the first argument.
        // The zero-argument case falls through to the localized
        // DERIVATIVE_NEEDS_ARGUMENT error below.
        if (n.args.isNotEmpty()) {
            CalculusFunctions.arityProblem(n.name, n.args.size)?.let { problem ->
                return err(ErrorKind.InvalidInput, problem)
            }
        }
        // 06-7: two-argument atan/atan2 and log depend on BOTH arguments
        // (NodeEvaluator: atan(Y,X) = atan2(Y,X), log(A,B) = ln A / ln B).
        // Differentiating only the first argument silently gave wrong
        // derivatives whenever the second argument varied with v.
        if ((n.name == "atan" || n.name == "atan2") && n.args.size == 2) {
            val y = n.args[0]
            val x = n.args[1]
            val dy = differentiateRaw(y, v)
            if (dy is CalcResult.Err) return dy
            val dx = differentiateRaw(x, v)
            if (dx is CalcResult.Err) return dx
            val dyValue = (dy as CalcResult.Ok).value
            val dxValue = (dx as CalcResult.Ok).value
            // atan2(Y,X): (Y'X - X'Y) / (X^2 + Y^2)
            val numerator = Node.Sub(Node.Mul(dyValue, x), Node.Mul(dxValue, y))
            val denominator = Node.Add(Node.Pow(x, Node.Num(2.0)), Node.Pow(y, Node.Num(2.0)))
            return ok(Node.Div(numerator, denominator))
        }
        if (n.name == "log" && n.args.size == 2) {
            val a = n.args[0]
            val b = n.args[1]
            val da = differentiateRaw(a, v)
            if (da is CalcResult.Err) return da
            val db = differentiateRaw(b, v)
            if (db is CalcResult.Err) return db
            val daValue = (da as CalcResult.Ok).value
            val dbValue = (db as CalcResult.Ok).value
            // log(A,B) = ln A / ln B, so by the quotient rule:
            // A'/(A ln B) - log(A,B) * B'/(B ln B).
            val lnB = Node.Fun("ln", listOf(b))
            val first = Node.Div(daValue, Node.Mul(a, lnB))
            val second = Node.Mul(n, Node.Div(dbValue, Node.Mul(b, lnB)))
            return ok(Node.Sub(first, second))
        }
        val arg = n.args.firstOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "${n.name} needs an argument",
                EngineErrorKeysCalculus.DERIVATIVE_NEEDS_ARGUMENT, n.name)
        val inner = differentiateRaw(arg, v)
        if (inner is CalcResult.Err) return inner
        val dInner = (inner as CalcResult.Ok).value

        // Outer derivative * inner derivative
        val outer: Node? = when (n.name) {
            "sin" -> Node.Fun("cos", listOf(arg))
            "cos" -> Node.Mul(Node.Num(-1.0), Node.Fun("sin", listOf(arg)))
            "tan" -> Node.Add(Node.Num(1.0), Node.Pow(Node.Fun("tan", listOf(arg)), Node.Num(2.0)))
            // 06-16 / 07-F14: reciprocal-trig derivatives (sec/csc/cot) and the
            // inverse hyperbolic derivatives, previously refused outright.
            "csc" -> Node.Mul(Node.Num(-1.0), Node.Mul(Node.Fun("csc", listOf(arg)), Node.Fun("cot", listOf(arg))))
            "sec" -> Node.Mul(Node.Fun("sec", listOf(arg)), Node.Fun("tan", listOf(arg)))
            "cot" -> Node.Neg(Node.Add(Node.Num(1.0), Node.Pow(Node.Fun("cot", listOf(arg)), Node.Num(2.0))))
            "asinh" -> Node.Div(Node.Num(1.0), Node.Fun("sqrt", listOf(Node.Add(Node.Pow(arg, Node.Num(2.0)), Node.Num(1.0)))))
            "acosh" -> Node.Div(Node.Num(1.0), Node.Fun("sqrt", listOf(Node.Sub(Node.Pow(arg, Node.Num(2.0)), Node.Num(1.0)))))
            "atanh" -> Node.Div(Node.Num(1.0), Node.Sub(Node.Num(1.0), Node.Pow(arg, Node.Num(2.0))))
            "asin" -> Node.Div(Node.Num(1.0), Node.Fun("sqrt", listOf(Node.Sub(Node.Num(1.0), Node.Pow(arg, Node.Num(2.0))))))
            "acos" -> Node.Mul(Node.Num(-1.0), Node.Div(Node.Num(1.0), Node.Fun("sqrt", listOf(Node.Sub(Node.Num(1.0), Node.Pow(arg, Node.Num(2.0)))))))
            "atan" -> Node.Div(Node.Num(1.0), Node.Add(Node.Num(1.0), Node.Pow(arg, Node.Num(2.0))))
            "sinh" -> Node.Fun("cosh", listOf(arg))
            "cosh" -> Node.Fun("sinh", listOf(arg))
            "tanh" -> Node.Sub(Node.Num(1.0), Node.Pow(Node.Fun("tanh", listOf(arg)), Node.Num(2.0)))
            // ln(u) -> u'/u, but ln of a known constant simplifies to a number.
            "ln" -> if (arg is Node.Const && Constants.value(arg.name) != null) {
                Node.Num(0.0)
            } else {
                Node.Div(Node.Num(1.0), arg)
            }
            "log" -> Node.Div(Node.Num(1.0), Node.Mul(arg, Node.Fun("ln", listOf(Node.Num(10.0)))))
            "log2" -> Node.Div(Node.Num(1.0), Node.Mul(arg, Node.Fun("ln", listOf(Node.Num(2.0)))))
            "exp" -> Node.Fun("exp", listOf(arg))
            "sqrt" -> Node.Div(Node.Num(0.5), Node.Fun("sqrt", listOf(arg)))
            "cbrt" -> Node.Div(Node.Num(1.0 / 3.0), Node.Pow(Node.Fun("cbrt", listOf(arg)), Node.Num(2.0)))
            // root(u, k) = u^(1/k), so d/du = u^(1/k − 1)/k. Only a numeric,
            // non-zero degree can be differentiated symbolically; a variable
            // degree keeps the existing "no symbolic derivative" error.
            // 06-8 / 07-F9: for an integer degree the derivative stays in root
            // form, 1/(k·root(u,k)^(k−1)), so odd roots of negative values
            // (where root() is real-valued) do not route through a fractional
            // power of a negative base, which the evaluator rejects.
            "root" -> {
                val degreeNode = n.args.getOrNull(1)
                val degree = when (degreeNode) {
                    is Node.Num -> degreeNode.value
                    is Node.Neg -> (degreeNode.a as? Node.Num)?.value?.let { -it }
                    else -> null
                }
                if (degree != null && degreeNode != null && degree != 0.0 && degree.isFinite()) {
                    if (degree % 1.0 == 0.0) {
                        Node.Div(
                            Node.Num(1.0),
                            Node.Mul(
                                Node.Num(degree),
                                Node.Pow(
                                    Node.Fun("root", listOf(arg, degreeNode)),
                                    Node.Num(degree - 1.0),
                                ),
                            ),
                        )
                    } else {
                        Node.Mul(
                            Node.Num(1.0 / degree),
                            Node.Pow(arg, Node.Num(1.0 / degree - 1.0)),
                        )
                    }
                } else {
                    null
                }
            }
            // |u|/u equals sign(u) away from zero, but unlike sign(0)=0 it
            // remains undefined at the cusp. Evaluating d|u| there therefore
            // reports a domain error instead of inventing a derivative.
            "abs" -> Node.Div(Node.Fun("abs", listOf(arg)), arg)
            else -> null
        }
        if (outer == null) {
            // A NaN node used to travel silently through the engine and print as
            // "undefined". Say so at the point where the derivative is refused.
            return errLocalized(
                ErrorKind.Domain,
                "No symbolic derivative is available for ${n.name}",
                EngineErrorKeysCalculus.DERIVATIVE_NO_SYMBOLIC,
                n.name,
            )
        }
        return ok(Node.Mul(outer, dInner))
    }

    fun isZero(n: Node): Boolean = when (n) {
        is Node.Num -> n.value == 0.0
        is Node.Add -> isZero(n.a) && isZero(n.b)
        is Node.Sub -> isZero(n.a) && isZero(n.b)
        is Node.Mul -> isZero(n.a) || isZero(n.b)
        is Node.Div -> isZero(n.a)
        else -> false
    }

    /** Human-readable differentiation steps (product/quotient/chain rule). */
    private fun derivativeSteps(n: Node, v: String): List<String> {
        val resultText = (DifferentiationEngine.differentiate(n, v) as? CalcResult.Ok)
            ?.let { NodePrinter.print(Simplifier.simplify(it.value)) } ?: "—"
        return when (n) {
            is Node.Add, is Node.Sub -> listOf(
                "Sum/difference rule: differentiate each term separately.",
                "d/d$v ${NodePrinter.print(n)} = $resultText",
            )
            is Node.Mul -> listOf(
                "Product rule: (uv)' = u'v + uv'.",
                "d/d$v ${NodePrinter.print(n)} = $resultText",
            )
            is Node.Div -> listOf(
                "Quotient rule: (u/v)' = (u'v − uv') / v².",
                "d/d$v ${NodePrinter.print(n)} = $resultText",
            )
            is Node.Pow -> listOf(
                "Power/chain rule: d/d$v a^b = a^b · (b'·ln a + b·a'/a).",
                "Result: $resultText",
            )
            is Node.Fun -> listOf(
                "Chain rule: d/d$v f(g) = f'(g)·g'.",
                "Result: $resultText",
            )
            else -> listOf("Derivative of a constant is 0.")
        }
    }

    /**
     * Numeric partial derivative via central differences (used for functions
     * we do not want to differentiate symbolically, and for mixed variables).
     */
    fun numericalDerivative(
        node: Node,
        varName: String,
        at: Double,
        h: Double = 1e-6,
    ): CalcResult<Double> = guarded {
        // 06-18: a fixed absolute step returns 0 at large points (at 1e12
        // the double spacing is ~1.2e-4, so at +/- 1e-6 == at). Scale the
        // step with |at| and enlarge it until at +/- step are distinct.
        var step = maxOf(abs(h), abs(at) * 1e-6)
        if (!step.isFinite() || step == 0.0) step = 1e-6
        var attempts = 0
        while (attempts < 60 && ((at + step) == at || (at - step) == at ||
                !(at + step).isFinite() || !(at - step).isFinite())) {
            step *= 10.0
            attempts++
        }
        val plus = Evaluator.eval(node, mapOf(varName.lowercase() to at + step)).valueOrNull()
        val minus = Evaluator.eval(node, mapOf(varName.lowercase() to at - step)).valueOrNull()
        if (plus == null || minus == null) {
            return errLocalized(ErrorKind.Domain,
                "The function is not defined near $varName = ${NodePrinter.format(at)}",
                EngineErrorKeysCalculus.DERIVATIVE_NOT_DEFINED_NEAR, varName, NodePrinter.format(at))
        }
        // 06-18: at a kink the central difference averages the one-sided
        // slopes (abs(x) at 0 gave 0). When the function value at the point
        // itself is available, refuse instead of inventing a derivative.
        // A removable point (value undefined) keeps the central estimate.
        val centre = Evaluator.eval(node, mapOf(varName.lowercase() to at)).valueOrNull()
        if (centre != null) {
            val leftSlope = (centre - minus) / step
            val rightSlope = (plus - centre) / step
            val slopeScale = maxOf(1.0, abs(leftSlope), abs(rightSlope))
            if (abs(rightSlope - leftSlope) > 1e-3 * slopeScale) {
                return err(ErrorKind.Domain,
                    "The function has a kink at $varName = ${NodePrinter.format(at)} (the one-sided slopes disagree), so it has no derivative there")
            }
        }
        val derivative = (plus - minus) / (2 * step)
        if (!derivative.isFinite()) {
            return errLocalized(ErrorKind.Overflow, "The numerical derivative is not representable",
                EngineErrorKeysCalculus.DERIVATIVE_NUMERICAL_NOT_REPRESENTABLE)
        }
        return ok(derivative)
    }
}

data class DerivativeResult(
    val expression: String,
    val derivative: String,
    val steps: List<String>,
    val numericAt: Double?,
)

/** Light algebraic simplification: constant folding and zero/one elimination. */
object Simplifier {
    fun simplify(n: Node): Node = when (n) {
        is Node.Add -> {
            val a = simplify(n.a); val b = simplify(n.b)
            when {
                a is Node.Num && b is Node.Num -> Node.Num(a.value + b.value)
                isZero(a) -> b
                isZero(b) -> a
                else -> Node.Add(a, b)
            }
        }
        is Node.Sub -> {
            val a = simplify(n.a); val b = simplify(n.b)
            when {
                a is Node.Num && b is Node.Num -> Node.Num(a.value - b.value)
                isZero(b) -> a
                isZero(a) -> Node.Neg(b)
                else -> Node.Sub(a, b)
            }
        }
        is Node.Mul -> {
            val a = simplify(n.a); val b = simplify(n.b)
            when {
                a is Node.Num && b is Node.Num -> Node.Num(a.value * b.value)
                // 06-19: 0 * (possibly undefined factor) must not collapse to 0,
                // which would extend the domain (0 * (1/x) at x = 0).
                (isZero(a) && isDefinedEverywhere(b)) || (isZero(b) && isDefinedEverywhere(a)) -> Node.Num(0.0)
                isOne(a) -> b
                isOne(b) -> a
                // Reassociate nested constants: 3*(2*x) -> 6*x (repeated
                // differentiation otherwise leaves 3\u00B72x unreadable).
                a is Node.Num && b is Node.Mul -> {
                    val ba = b.a
                    if (ba is Node.Num) simplify(Node.Mul(Node.Num(a.value * ba.value), b.b)) else Node.Mul(a, b)
                }
                // Pull a leading negative coefficient out front so results read
                // as −1 ÷ sqrt(1 − x²) rather than -1(1 ÷ sqrt(1 − x²)).
                a is Node.Num && a.value < 0.0 ->
                    if (-a.value == 1.0) Node.Neg(b) else Node.Neg(Node.Mul(Node.Num(-a.value), b))
                else -> Node.Mul(a, b)
            }
        }
        is Node.Div -> {
            val a = simplify(n.a); val b = simplify(n.b)
            when {
                a is Node.Num && b is Node.Num && b.value != 0.0 -> Node.Num(a.value / b.value)
                // 06-19: 0/0 and 0/x must stay undefined at their singular points;
                // collapse only over a known-nonzero constant denominator.
                isZero(a) && isKnownNonzeroConstant(b) -> Node.Num(0.0)
                isOne(b) -> a
                else -> Node.Div(a, b)
            }
        }
        is Node.Neg -> {
            val a = simplify(n.a)
            when (a) {
                is Node.Num -> Node.Num(-a.value)
                is Node.Neg -> a.a
                else -> Node.Neg(a)
            }
        }
        is Node.Pow -> {
            val a = simplify(n.a); val b = simplify(n.b)
            when {
                isZero(b) -> Node.Num(1.0)
                isOne(b) -> a
                isOne(a) -> Node.Num(1.0)
                // 06-19: 0^-1 is a division by zero, not 0; collapse only for a
                // known positive constant exponent.
                isZero(a) && (constantValue(b)?.let { it > 0.0 } == true) -> Node.Num(0.0)
                // x^1 -> x, x^0 handled above
                b is Node.Num && b.value == 1.0 -> a
                // x^(n-1) / x^(n+1): fold the arithmetic back into a number
                b is Node.Sub && b.b is Node.Num -> {
                    val exp = (b.a as? Node.Num)?.value?.minus((b.b as Node.Num).value)
                    when {
                        exp == null -> Node.Pow(a, b)
                        exp == 0.0 -> Node.Num(1.0)
                        exp == 1.0 -> a
                        else -> Node.Pow(a, Node.Num(exp))
                    }
                }
                b is Node.Add && b.b is Node.Num -> {
                    val exp = (b.a as? Node.Num)?.value?.plus((b.b as Node.Num).value)
                    when {
                        exp == null -> Node.Pow(a, b)
                        exp == 0.0 -> Node.Num(1.0)
                        exp == 1.0 -> a
                        else -> Node.Pow(a, Node.Num(exp))
                    }
                }
                else -> Node.Pow(a, b)
            }
        }
        is Node.Fun -> {
            // Simplify the arguments first: exp(0·x) must fold to 1 just as
            // exp(0) does, or an ODE basis prints exp(0)·cos(x).
            val args = n.args.map { simplify(it) }
            // Fold log(e) -> 1 so e^x differentiates to e^x, not e^x·ln(e).
            val folded = when {
                // ln(e) = 1, ln(π) = 1.1447… — fold to the numeric value so a
                // derivative such as d/dx e^x comes out as e^x, not e^x·ln(e).
                n.name == "ln" && args.size == 1 && args[0] is Node.Const ->
                    Constants.value((args[0] as Node.Const).name)?.let { Node.Num(kotlin.math.ln(it)) }
                n.name == "exp" && args.size == 1 && (args[0] as? Node.Num)?.value == 0.0 -> Node.Num(1.0)
                else -> null
            }
            folded ?: Node.Fun(n.name, args)
        }
        else -> n
    }

    fun isZero(n: Node): Boolean = n is Node.Num && n.value == 0.0
    fun isOne(n: Node): Boolean = n is Node.Num && n.value == 1.0

    // 06-19 helpers. A subtree with a value under an empty environment is a
    // known constant; anything mentioning a variable evaluates to null here.
    private fun constantValue(n: Node): Double? =
        Evaluator.eval(n, emptyMap()).valueOrNull()?.takeIf { it.isFinite() }

    private fun isKnownNonzeroConstant(n: Node): Boolean =
        constantValue(n)?.let { it != 0.0 } ?: false

    /**
     * True when [n] is defined for every finite variable assignment (so a
     * factor of 0 times it really is 0 everywhere). Conservative: a Div needs
     * a known-nonzero constant denominator, a Pow a known non-negative
     * integer exponent, and a Fun must be one whose domain is all finite
     * reals. Anything else may be singular and blocks the 0-collapse.
     */
    private fun isDefinedEverywhere(n: Node): Boolean = when (n) {
        is Node.Num, is Node.Var, is Node.Const -> true
        is Node.Neg -> isDefinedEverywhere(n.a)
        is Node.Add -> isDefinedEverywhere(n.a) && isDefinedEverywhere(n.b)
        is Node.Sub -> isDefinedEverywhere(n.a) && isDefinedEverywhere(n.b)
        is Node.Mul -> isDefinedEverywhere(n.a) && isDefinedEverywhere(n.b)
        is Node.Div -> isDefinedEverywhere(n.a) && isKnownNonzeroConstant(n.b)
        is Node.Pow -> {
            val exponent = constantValue(n.b)
            isDefinedEverywhere(n.a) && exponent != null && exponent >= 0.0 && exponent % 1.0 == 0.0
        }
        is Node.Fun -> n.name in TOTAL_FUNCTIONS &&
            CalculusFunctions.arityProblem(n.name, n.args.size) == null &&
            n.args.all { isDefinedEverywhere(it) }
    }

    private val TOTAL_FUNCTIONS = setOf(
        "sin", "cos", "atan", "sinh", "cosh", "tanh", "asinh", "exp",
        "cbrt", "abs", "sign", "floor", "ceil",
    )
}