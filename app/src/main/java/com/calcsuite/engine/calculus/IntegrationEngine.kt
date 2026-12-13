package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok
import kotlin.math.abs
import kotlin.math.ln

/**
 * Integration: exact antiderivatives where the pattern is recognised, and
 * high-accuracy adaptive Simpson otherwise. Every result states which path was
 * used, so nothing is presented as exact when it is numerical.
 */
object IntegrationEngine {

    fun definite(expr: String, varName: String, aText: String, bText: String): CalcResult<IntegrationResult> =
        definite(expr, varName, aText, bText, 24)

    /** Same as [definite], with an explicit refinement limit for callers that need one. */
    fun definite(expr: String, varName: String, aText: String, bText: String, maxDepth: Int): CalcResult<IntegrationResult> = guarded {
        val node = when (val p = CalculusParser.parse(expr)) {
            is CalcResult.Err -> return err(p.error.kind, p.error.message, p.error.l10n)
            is CalcResult.Ok -> p.value
        }
        val a = aText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "Lower limit must be a number", EngineErrorKeysCalculus.INTEGRAL_LOWER_NOT_NUMBER)
        val b = bText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "Upper limit must be a number", EngineErrorKeysCalculus.INTEGRAL_UPPER_NOT_NUMBER)
        // 07-F12: "NaN" parses as a double but is not a usable limit
        // (Infinity remains allowed and selects the improper path below).
        if (a.isNaN()) return errLocalized(ErrorKind.InvalidInput, "Lower limit must be a number", EngineErrorKeysCalculus.INTEGRAL_LOWER_NOT_NUMBER)
        if (b.isNaN()) return errLocalized(ErrorKind.InvalidInput, "Upper limit must be a number", EngineErrorKeysCalculus.INTEGRAL_UPPER_NOT_NUMBER)
        if (a == b) return ok(IntegrationResult(NodePrinter.print(node), "0", "Definite", true,
            listOf("The limits are equal, so the area under the curve is zero.")))

        val sign = if (b > a) 1.0 else -1.0
        val (lo, hi) = if (b > a) a to b else b to a
        val outcome = adaptiveSimpsonDetailed(node, varName.lowercase(), lo, hi, maxDepth)
        val value = outcome.value
        if (value == null) {
            // 06-5: improper limits and integrable endpoint/removable
            // singularities (where the endpoint itself is undefined) are
            // integrated by a double-exponential fallback. Interior
            // singularities keep the Domain error below.
            val fallback = doubleExponentialIntegral(node, varName.lowercase(), lo, hi)
            if (fallback == null) {
                return errLocalized(ErrorKind.Domain,
                    "The integrand has a singularity inside the interval, or is not defined there",
                    EngineErrorKeysCalculus.INTEGRAL_SINGULARITY)
            }
            val signedFallback = sign * fallback
            if (!signedFallback.isFinite()) {
                return errLocalized(ErrorKind.Overflow, "The integral is not representable",
                    EngineErrorKeysCalculus.INTEGRAL_NOT_REPRESENTABLE)
            }
            return ok(
                IntegrationResult(
                    expression = NodePrinter.print(node),
                    value = NodePrinter.format(signedFallback),
                    method = "Definite (double-exponential quadrature)",
                    exact = false,
                    steps = listOf(
                        "∫ from ${NodePrinter.format(a)} to ${NodePrinter.format(b)} of ${NodePrinter.print(node)} d$varName",
                        "The interval is transformed with a double-exponential substitution and integrated numerically; successive refinements agreed.",
                        "Result ≈ ${NodePrinter.format(signedFallback)}",
                    ),
                ),
            )
        }
        val caveat = !outcome.converged
        val signed = sign * value
        if (!signed.isFinite()) {
            return errLocalized(ErrorKind.Overflow, "The integral is not representable",
                EngineErrorKeysCalculus.INTEGRAL_NOT_REPRESENTABLE)
        }
        return ok(
            IntegrationResult(
                expression = NodePrinter.print(node),
                value = NodePrinter.format(signed),
                method = if (caveat) "Definite (adaptive Simpson — not fully converged)" else "Definite (adaptive Simpson)",
                exact = false,
                steps = listOf(
                    "∫ from ${NodePrinter.format(a)} to ${NodePrinter.format(b)} of ${NodePrinter.print(node)} d$varName",
                    "The interval is integrated numerically with adaptive Simpson refinement.",
                    if (caveat) {
                        "The refinement depth limit was reached before the error target was met; this value is an estimate only."
                    } else {
                        "The refinement met the error target."
                    },
                    "Result ≈ ${NodePrinter.format(signed)}",
                ),
            ),
        )
    }

    fun indefinite(expr: String, varName: String): CalcResult<IntegrationResult> = guarded {
        val node = when (val p = CalculusParser.parse(expr)) {
            is CalcResult.Err -> return err(p.error.kind, p.error.message, p.error.l10n)
            is CalcResult.Ok -> p.value
        }
        val v = varName.lowercase()
        when (val anti = antiderivative(node, v)) {
            null -> Unit
            else -> {
                val body = anti
                return ok(
                    IntegrationResult(
                        expression = NodePrinter.print(node),
                        value = "${NodePrinter.print(Simplifier.simplify(body))} + C",
                        method = "Indefinite (exact)",
                        exact = true,
                        steps = listOf(
                            "An antiderivative F satisfies F'($v) = ${NodePrinter.print(node)}.",
                            "Differentiate the result to check it.",
                            "∫ ${NodePrinter.print(node)} d$v = ${NodePrinter.print(Simplifier.simplify(body))} + C",
                        ),
                    ),
                )
            }
        }
        return ok(
            IntegrationResult(
                expression = NodePrinter.print(node),
                value = "No elementary antiderivative found by the available rules — use the definite integral",
                method = "Indefinite (not found)",
                exact = false,
                steps = listOf(
                    "${NodePrinter.print(node)} has no antiderivative that the available rules can construct.",
                    "Use Definite integral for a numerical value over an interval.",
                ),
            ),
        )
    }

    private const val vNamePlaceholder = "(variable)"

    // 06-6: never trust the Simpson error test at a shallow depth, where a
    // narrow feature can sit entirely between samples (sum == whole == 0).
    private const val MIN_CONVERGENCE_DEPTH = 10

    /**
     * Exact antiderivatives for the common patterns; null when not recognised
     * or when the proposed result fails a derivative round-trip check.
     */
    fun antiderivative(n: Node, v: String): Node? {
        val simplified = Simplifier.simplify(n)
        val candidate = antiderivativeUnchecked(simplified, v) ?: return null
        return candidate.takeIf { verifiedAntiderivative(simplified, it, v) }
    }

    private fun antiderivativeUnchecked(n: Node, v: String): Node? = when {
        // Alias calls folded to power/root nodes by the parser are also
        // accepted when a tree was built directly in code.
        n is Node.Fun && CalculusFunctions.rewrite(n) !== n ->
            antiderivativeUnchecked(CalculusFunctions.rewrite(n), v)
        n is Node.Num -> Node.Mul(Node.Num(n.value), Node.Var(v))
        n is Node.Var ->
            if (n.name.equals(v, ignoreCase = true)) {
                Node.Div(Node.Pow(Node.Var(v), Node.Num(2.0)), Node.Num(2.0))
            } else {
                // A different variable is a constant factor for this integral.
                Node.Mul(n, Node.Var(v))
            }
        // -f(x) -> -(∫f). Needed for negative coefficients, which the
        // parser keeps as an explicit Neg rather than folding into the Mul.
        n is Node.Neg -> antiderivativeUnchecked(n.a, v)?.let { Node.Neg(it) }
        n is Node.Mul && isOne(n.b) -> antiderivativeUnchecked(n.a, v)
        // 1 * f(x)
        n is Node.Mul && isOne(n.a) -> antiderivativeUnchecked(n.b, v)
        // Keep the compact polynomial forms used by the result printer, but
        // only when the power really is a power of the integration variable.
        n is Node.Mul && n.a is Node.Num && n.b is Node.Pow &&
            n.b.a is Node.Var && n.b.a.name.equals(v, ignoreCase = true) &&
            n.b.b is Node.Num && n.b.b.value != -1.0 && n.a.value != 0.0 ->
            Node.Div(
                Node.Pow(Node.Var(v), Node.Num(n.b.b.value + 1.0)),
                Node.Num((n.b.b.value + 1.0) / n.a.value),
            )
        n is Node.Mul && n.b is Node.Num && n.a is Node.Pow &&
            n.a.a is Node.Var && n.a.a.name.equals(v, ignoreCase = true) &&
            n.a.b is Node.Num && n.a.b.value != -1.0 && n.b.value != 0.0 ->
            Node.Div(
                Node.Pow(Node.Var(v), Node.Num(n.a.b.value + 1.0)),
                Node.Num((n.a.b.value + 1.0) / n.b.value),
            )
        // c * f(x) -> c * ∫f, for any other constant c (including y).
        n is Node.Mul && isConstant(n.a, v) ->
            antiderivativeUnchecked(n.b, v)?.let { Node.Mul(n.a, it) }
        n is Node.Mul && isConstant(n.b, v) ->
            antiderivativeUnchecked(n.a, v)?.let { Node.Mul(n.b, it) }
        // x^n (06-12: the exponent may be a Neg node, e.g. x^-2)
        n is Node.Pow && n.a is Node.Var && n.a.name.equals(v, ignoreCase = true) &&
            numericExponent(n.b) != null && numericExponent(n.b) != -1.0 -> {
            val p = numericExponent(n.b)!!
            Node.Div(
                Node.Pow(Node.Var(v), Node.Num(p + 1.0)),
                Node.Num(p + 1.0),
            )
        }
        // u^-1 -> ln|u| / u' (06-12: x^-1 was excluded by both power branches
        // even though 1/x integrated fine).
        n is Node.Pow && numericExponent(n.b) == -1.0 -> {
            val derivative = (DifferentiationEngine.differentiate(n.a, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                derivative != null -> constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                    Node.Div(logAbsolute(n.a), Node.Num(du))
                }
                else -> null
            }
        }
        // u^n -> u^(n+1) / ((n+1) u'), but only for a constant, non-zero
        // chain-rule factor. For example ∫(2x+1)^2 dx = (2x+1)^3/6.
        n is Node.Pow && numericExponent(n.b) != null && numericExponent(n.b) != -1.0 -> {
            val p = numericExponent(n.b)!!
            val derivative = (DifferentiationEngine.differentiate(n.a, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                derivative != null -> constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                    Node.Div(
                        Node.Pow(n.a, Node.Num(p + 1.0)),
                        Node.Mul(Node.Num(p + 1.0), Node.Num(du)),
                    )
                }
                else -> null
            }
        }
        // a^u -> a^u / (ln a · u') for a constant base a > 0, a ≠ 1 (06-12: 2^x).
        n is Node.Pow && numericExponent(n.b) == null -> {
            val baseValue = constantValue(n.a, v)
            val derivative = (DifferentiationEngine.differentiate(n.b, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                baseValue != null && baseValue > 0.0 && baseValue != 1.0 && derivative != null ->
                    constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                        Node.Div(n, Node.Num(ln(baseValue) * du))
                    }
                else -> null
            }
        }
        n is Node.Div -> when {
            // A denominator independent of x is just a constant factor.
            isConstant(n.b, v) ->
                antiderivativeUnchecked(n.a, v)?.let { Node.Div(it, n.b) }
            // 1/(c*x) has the familiar (1/c) ln|x| form. The absolute value
            // records that this antiderivative is local on either side of 0.
            n.a is Node.Num && n.a.value == 1.0 &&
                n.b is Node.Mul && n.b.a is Node.Num && n.b.b is Node.Var &&
                n.b.b.name.equals(v, ignoreCase = true) && n.b.a.value != 0.0 ->
                Node.Div(logAbsolute(Node.Var(v)), Node.Num(n.b.a.value))
            // c/u -> c ln|u| / u' when c is constant and u' is a non-zero
            // constant. This also covers 1/x and composite linear bases.
            isConstant(n.a, v) -> {
                // 06-12: 1/(1+u^2) and c/u^p patterns before ln|u|.
                atanIntegral(n.a, n.b, v)
                    ?: reciprocalPowIntegral(n.a, n.b, v)
                    ?: reciprocalProductIntegral(n.a, n.b, v) ?: run {
                    val derivative = (DifferentiationEngine.differentiate(n.b, v) as? CalcResult.Ok)?.value
                    constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                        Node.Div(Node.Mul(n.a, logAbsolute(n.b)), Node.Num(du))
                    }
                }
            }
            else -> null
        }
        // sin(u), cos(u), exp(u), with the same constant-chain-factor rule.
        n is Node.Fun && n.args.size == 1 && n.name in setOf("sin", "cos", "exp") -> {
            val arg = n.args[0]
            val outer = when (n.name) {
                "sin" -> Node.Mul(Node.Num(-1.0), Node.Fun("cos", listOf(arg)))
                "cos" -> Node.Fun("sin", listOf(arg))
                else -> Node.Fun("exp", listOf(arg))
            }
            val derivative = (DifferentiationEngine.differentiate(arg, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                derivative != null -> constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                    Node.Div(outer, Node.Num(du))
                }
                else -> null
            }
        }
        // ln(u) -> u·ln|u| − u, tan(u) -> −ln|cos(u)|, sqrt(u) as a power;
        // all with a constant non-zero chain factor (06-12).
        n is Node.Fun && n.args.size == 1 && n.name == "ln" -> {
            val arg = n.args[0]
            val outer = Node.Sub(Node.Mul(arg, logAbsolute(arg)), arg)
            val derivative = (DifferentiationEngine.differentiate(arg, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                derivative != null -> constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                    Node.Div(outer, Node.Num(du))
                }
                else -> null
            }
        }
        n is Node.Fun && n.args.size == 1 && n.name == "tan" -> {
            val arg = n.args[0]
            val outer = Node.Mul(Node.Num(-1.0), logAbsolute(Node.Fun("cos", listOf(arg))))
            val derivative = (DifferentiationEngine.differentiate(arg, v) as? CalcResult.Ok)?.value
            when {
                derivative != null && DifferentiationEngine.isZero(derivative) -> Node.Mul(n, Node.Var(v))
                derivative != null -> constantNumber(derivative, v)?.takeIf { it != 0.0 }?.let { du ->
                    Node.Div(outer, Node.Num(du))
                }
                else -> null
            }
        }
        n is Node.Fun && n.args.size == 1 && n.name == "sqrt" ->
            antiderivativeOfPower(n.args[0], 0.5, v, original = n)
        // cbrt(u) = u^(1/3) and root(u, k) = u^(1/k). They stay function nodes
        // (so odd roots of negative values keep their real result), but their
        // antiderivatives can reuse the power rule with a constant chain factor.
        n is Node.Fun && n.name == "cbrt" && n.args.size == 1 ->
            antiderivativeOfPower(n.args[0], 1.0 / 3.0, v, original = n, degree = 3.0)
        n is Node.Fun && n.name == "root" && n.args.size == 2 -> {
            val degree = numericExponent(n.args[1])
            if (degree != null && degree != 0.0 && degree.isFinite()) {
                antiderivativeOfPower(n.args[0], 1.0 / degree, v, original = n, degree = degree)
            } else {
                null
            }
        }
        // Any remaining expression independent of x is a constant factor.
        isConstant(n, v) -> Node.Mul(n, Node.Var(v))
        // sum and difference of terms we know individually. A difference
        // must be handled explicitly: x^3 - 0.25 is a perfectly good
        // polynomial, and without this branch it was reported as having no
        // elementary antiderivative.
        n is Node.Add -> {
            val left = antiderivativeUnchecked(n.a, v)
            val right = antiderivativeUnchecked(n.b, v)
            if (left != null && right != null) Node.Add(left, right) else null
        }
        n is Node.Sub -> {
            val left = antiderivativeUnchecked(n.a, v)
            val right = antiderivativeUnchecked(n.b, v)
            if (left != null && right != null) Node.Sub(left, right) else null
        }
        else -> null
    }

    private fun logAbsolute(n: Node): Node = Node.Fun("ln", listOf(Node.Fun("abs", listOf(n))))

    /**
     * ∫u^p du = u^(p+1) / ((p+1)·u'), for a constant non-zero chain factor.
     * 06-13: for an odd integer root degree the result stays in root form,
     * (k/(k+1))·u·root(u,k) / u', which is defined wherever the integrand
     * is (including negative u for odd k), unlike u^(1+1/k).
     */
    private fun antiderivativeOfPower(
        arg: Node, exponent: Double, v: String, original: Node? = null, degree: Double? = null,
    ): Node? {
        val derivative = (DifferentiationEngine.differentiate(arg, v) as? CalcResult.Ok)?.value
            ?: return null
        if (DifferentiationEngine.isZero(derivative)) {
            return original?.let { Node.Mul(it, Node.Var(v)) }
        }
        val du = constantNumber(derivative, v)?.takeIf { it != 0.0 } ?: return null
        if (exponent == -1.0) return Node.Div(logAbsolute(arg), Node.Num(du))
        if (original != null && degree != null && degree % 1.0 == 0.0 && degree % 2.0 != 0.0) {
            return Node.Div(
                Node.Mul(Node.Num(degree / (degree + 1.0)), Node.Mul(arg, original)),
                Node.Num(du),
            )
        }
        val divisor = (exponent + 1.0) * du
        if (!divisor.isFinite() || divisor == 0.0) return null
        return Node.Div(Node.Pow(arg, Node.Num(exponent + 1.0)), Node.Num(divisor))
    }

    /** ∫ c/(1+u²) dx = c·atan(u)/u' for a constant chain factor (06-12). */
    private fun atanIntegral(numerator: Node, denominator: Node, v: String): Node? {
        if (denominator !is Node.Add) return null
        val u: Node? = when {
            denominator.a is Node.Num && denominator.a.value == 1.0 && denominator.b is Node.Pow ->
                (denominator.b as Node.Pow).takeIf { numericExponent(it.b) == 2.0 }?.a
            denominator.b is Node.Num && denominator.b.value == 1.0 && denominator.a is Node.Pow ->
                (denominator.a as Node.Pow).takeIf { numericExponent(it.b) == 2.0 }?.a
            else -> null
        }
        if (u == null) return null
        val c = constantValue(numerator, v) ?: return null
        val derivative = (DifferentiationEngine.differentiate(u, v) as? CalcResult.Ok)?.value ?: return null
        if (DifferentiationEngine.isZero(derivative)) return Node.Mul(Node.Div(numerator, denominator), Node.Var(v))
        val du = constantNumber(derivative, v)?.takeIf { it != 0.0 } ?: return null
        return Node.Mul(Node.Num(c / du), Node.Fun("atan", listOf(u)))
    }

    /** ∫ c/u^p dx = c·u^(1−p) / ((1−p)·u') for a numeric p ≠ 1 (06-12). */
    private fun reciprocalPowIntegral(numerator: Node, denominator: Node, v: String): Node? {
        val pow = denominator as? Node.Pow ?: return null
        val p = numericExponent(pow.b) ?: return null
        if (p == 1.0) return null
        val derivative = (DifferentiationEngine.differentiate(pow.a, v) as? CalcResult.Ok)?.value ?: return null
        if (DifferentiationEngine.isZero(derivative)) return Node.Mul(Node.Div(numerator, denominator), Node.Var(v))
        val du = constantNumber(derivative, v)?.takeIf { it != 0.0 } ?: return null
        return Node.Div(Node.Mul(numerator, Node.Pow(pow.a, Node.Num(1.0 - p))), Node.Num((1.0 - p) * du))
    }

    private fun numericExponent(n: Node): Double? = when (n) {
        is Node.Num -> n.value
        is Node.Neg -> numericExponent(n.a)?.let { -it }
        else -> null
    }

    /** A subtree's finite constant value when it does not depend on [v]. */
    private fun constantValue(n: Node, v: String): Double? {
        if (!isConstant(n, v)) return null
        val variables = linkedSetOf<String>()
        collectVariables(n, variables)
        val environment = variables.associateWith { 1.0 }.toMutableMap()
        environment[v.lowercase()] = 0.0
        return Evaluator.eval(n, environment).valueOrNull()?.takeIf { it.isFinite() }
    }

    /**
     * Partial fractions for a constant divided by a product of distinct,
     * numeric linear factors, such as 1/(y(1−y)). Repeated or nonlinear
     * factors are left to the other rules rather than guessed at.
     */
    private fun reciprocalProductIntegral(numerator: Node, denominator: Node, v: String): Node? {
        if (denominator !is Node.Mul) return null
        val scale = constantNumber(numerator, v)?.takeIf { it.isFinite() } ?: return null
        val factors = flattenProduct(denominator)
        val linear = ArrayList<Triple<Node, Double, Double>>()
        var constantScale = scale
        for (factor in factors) {
            if (factor is Node.Num) {
                if (factor.value == 0.0) return null
                constantScale /= factor.value
                continue
            }
            val variables = linkedSetOf<String>()
            collectVariables(factor, variables)
            if (variables.any { !it.equals(v, ignoreCase = true) }) return null
            val derivative = (DifferentiationEngine.differentiate(factor, v) as? CalcResult.Ok)?.value
            val slope = constantNumber(derivative, v)?.takeIf { it != 0.0 } ?: return null
            val intercept = Evaluator.eval(factor, mapOf(v to 0.0)).valueOrNull() ?: return null
            linear.add(Triple(factor, slope, intercept))
        }
        if (linear.size < 2) return null
        val roots = linear.map { -it.third / it.second }
        if (roots.distinct().size != roots.size) return null

        var result: Node? = null
        for (i in linear.indices) {
            val root = roots[i]
            var product = 1.0
            for (j in linear.indices) {
                if (i == j) continue
                val value = Evaluator.eval(linear[j].first, mapOf(v to root)).valueOrNull() ?: return null
                product *= value
            }
            if (product == 0.0 || !product.isFinite()) return null
            val coefficient = constantScale / (linear[i].second * product)
            if (!coefficient.isFinite()) return null
            val term = Node.Mul(Node.Num(coefficient), logAbsolute(linear[i].first))
            result = if (result == null) term else Node.Add(result, term)
        }
        return result
    }

    private fun flattenProduct(n: Node): List<Node> = when (n) {
        is Node.Mul -> flattenProduct(n.a) + flattenProduct(n.b)
        else -> listOf(n)
    }

    private fun isOne(n: Node) = n is Node.Num && n.value == 1.0

    /** True when [n] does not depend on [v], i.e. its derivative is exactly zero. */
    private fun isConstant(n: Node, v: String): Boolean =
        DifferentiationEngine.isZero(
            (DifferentiationEngine.differentiate(n, v) as? CalcResult.Ok)?.value ?: Node.Num(1.0)
        )

    /** A derivative that simplifies to a finite numeric constant. */
    private fun constantNumber(n: Node?, v: String): Double? {
        if (n == null || !isConstant(n, v)) return null
        val value = (Simplifier.simplify(n) as? Node.Num)?.value ?: return null
        return value.takeIf { it.isFinite() }
    }

    /**
     * Symbolically differentiates a proposed antiderivative and compares it
     * with the integrand at several points. Other variables are held fixed.
     * Undefined samples are skipped, but at least one defined comparison is
     * required; this permits one-sided domains such as sqrt(x) and ln(x).
     */
    private fun verifiedAntiderivative(integrand: Node, candidate: Node, v: String): Boolean {
        val derivative = (DifferentiationEngine.differentiate(candidate, v) as? CalcResult.Ok)?.value
            ?: return false
        val variables = linkedSetOf<String>()
        collectVariables(integrand, variables)
        collectVariables(candidate, variables)
        var checked = 0
        for (x in listOf(-1.3, -0.4, 0.7, 1.6)) {
            val environment = mutableMapOf(v.lowercase() to x)
            for (name in variables) {
                if (!name.equals(v, ignoreCase = true)) environment[name.lowercase()] = 1.7
            }
            val expected = Evaluator.eval(integrand, environment).valueOrNull() ?: continue
            // 06-13: the integrand is defined here, so an undefined candidate
            // derivative is a failed verification, not a sample to skip.
            val actual = Evaluator.eval(derivative, environment).valueOrNull() ?: return false
            if (abs(actual - expected) > 1e-7 * maxOf(1.0, abs(expected))) return false
            checked++
        }
        return checked > 0
    }

    private fun collectVariables(n: Node, into: MutableSet<String>) {
        when (n) {
            is Node.Var -> into.add(n.name.lowercase())
            is Node.Num, is Node.Const -> Unit
            is Node.Neg -> collectVariables(n.a, into)
            is Node.Add -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Sub -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Mul -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Div -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Pow -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Fun -> n.args.forEach { collectVariables(it, into) }
        }
    }

    /** What an adaptive Simpson run produced, and whether it met the error target. */
    data class SimpsonOutcome(val value: Double?, val converged: Boolean)

    /** Adaptive Simpson integration, including whether refinement converged. */
    fun adaptiveSimpsonDetailed(node: Node, v: String, lo: Double, hi: Double, maxDepth: Int = 24): SimpsonOutcome =
        try {
            simpsonDetailed(node, v, lo, hi, maxDepth)
        } catch (e: StackOverflowError) {
            SimpsonOutcome(null, false)
        }

    private fun simpsonDetailed(node: Node, v: String, lo: Double, hi: Double, maxDepth: Int): SimpsonOutcome {
        val f = { x: Double -> Evaluator.eval(node, mapOf(v to x)).valueOrNull() }
        val fLo = f(lo) ?: return SimpsonOutcome(null, false)
        val fHi = f(hi) ?: return SimpsonOutcome(null, false)
        val fMid = f((lo + hi) / 2) ?: return SimpsonOutcome(null, false)
        val whole = simpson(fLo, fMid, fHi, hi - lo)
        val refined = refine(f, lo, hi, whole, 0, maxDepth)
        // 06-4: an unconverged estimate that is actually refining towards a
        // non-integrable singularity must be an error, not a finite number.
        // Dyadic sample points used to decide this by coincidence.
        if (refined.value != null && !refined.converged && hasDivergentSingularity(f, lo, hi)) {
            return SimpsonOutcome(null, false)
        }
        return SimpsonOutcome(refined.value, refined.converged)
    }

    /**
     * 06-4: decides whether an unconverged adaptive Simpson run is refining
     * towards a non-integrable singularity. The interval is scanned for the
     * largest |f|, then that peak is re-scanned in windows shrinking by a
     * factor of ten. A pole such as 1/(x - 0.3) grows by a factor of ten per
     * step (growth exponent 1); an integrable singularity such as
     * 1/sqrt(|x - 0.3|) grows by sqrt(10) (exponent 0.5), and a smooth peak
     * saturates (exponent 0). The median exponent over the last steps is
     * used so a single lucky/unlucky sample alignment cannot decide it.
     * Exponents at or above 0.95 are treated as divergent poles.
     */
    private fun hasDivergentSingularity(f: (Double) -> Double?, lo: Double, hi: Double): Boolean {
        fun scan(a: Double, b: Double, count: Int): Pair<Double, Double>? {
            var bestPeak = -1.0
            var bestX = a
            for (i in 0 until count) {
                val x = a + (b - a) * (i + 0.5) / count
                val y = f(x) ?: continue
                if (!y.isFinite()) continue
                val peak = abs(y)
                if (peak > bestPeak) {
                    bestPeak = peak
                    bestX = x
                }
            }
            return if (bestPeak < 0.0) null else bestX to bestPeak
        }

        val coarse = scan(lo, hi, 128) ?: return false
        var centre = coarse.first
        var width = (hi - lo) / 16.0
        val peaks = mutableListOf<Pair<Double, Double>>()
        for (step in 0 until 11) {
            if (width <= 0.0 || !width.isFinite()) break
            val a = maxOf(lo, centre - width / 2)
            val b = minOf(hi, centre + width / 2)
            val found = scan(a, b, 32) ?: break
            peaks.add((b - a) to found.second)
            centre = found.first
            width /= 10.0
        }
        val growthExponents = peaks.zipWithNext { previous, current ->
            if (previous.first > current.first && previous.second > 0.0 && current.second > 0.0) {
                ln(current.second / previous.second) / ln(previous.first / current.first)
            } else {
                Double.NaN
            }
        }.filter { it.isFinite() }.takeLast(6)
        if (growthExponents.isEmpty()) return false
        val median = growthExponents.sorted()[growthExponents.size / 2]
        return median >= 0.95
    }

    /**
     * 06-5: double-exponential (tanh-sinh) quadrature for improper limits
     * and integrable endpoint/removable singularities, where sampling the
     * endpoint itself fails or is meaningless. Returns null (keeping the
     * caller's Domain error) when the case is not eligible, when the
     * integrand is undefined over a whole region, when the transformed
     * end terms do not decay (a divergent endpoint pole or tail), or when
     * successive refinements do not agree.
     */
    private fun doubleExponentialIntegral(node: Node, v: String, lo: Double, hi: Double): Double? {
        if (lo.isNaN() || hi.isNaN()) return null
        val f = { x: Double -> Evaluator.eval(node, mapOf(v to x)).valueOrNull() }
        if (lo.isFinite() && hi.isFinite()) {
            if (f(lo) != null && f(hi) != null) return null
            val eps = (hi - lo) * 1e-7
            if (!eps.isFinite() || eps <= 0.0) return null
            if (f(lo + eps) == null || f(hi - eps) == null) return null
        } else {
            if (lo.isFinite() && f(lo + (1.0 + abs(lo)) * 1e-7) == null) return null
            if (hi.isFinite() && f(hi - (1.0 + abs(hi)) * 1e-7) == null) return null
        }
        var previous: Double? = null
        for (h in listOf(0.25, 0.125, 0.0625, 0.03125, 0.015625)) {
            // A coarse level can fail its tail check while finer ones pass
            // (the t-range grows as h shrinks), so do not abort on the first null.
            val level = deLevel(f, lo, hi, h) ?: continue
            val prev = previous
            // 1e-7 (not 1e-8): for an algebraic endpoint singularity like
            // x^-1/2 the tanh transform saturates in Double at |u| ~ 19,
            // truncating ~2e-8 of tail independent of h, so successive
            // levels legitimately differ by a few 1e-8.
            if (prev != null && abs(level - prev) <= 1e-7 * maxOf(1.0, abs(level))) return level
            previous = level
        }
        return null
    }

    private fun deLevel(f: (Double) -> Double?, lo: Double, hi: Double, h: Double): Double? {
        var sum = 0.0
        var maxAbsG = 0.0
        var interiorPoints = 0
        var skippedInterior = 0
        val gs = mutableListOf<Double>()
        val kMax = Math.ceil(4.5 / h).toInt()
        for (k in -kMax..kMax) {
            val t = k * h
            val u = (Math.PI / 2.0) * Math.sinh(t)
            val coshT = Math.cosh(t)
            var x = Double.NaN
            var dx = Double.NaN
            when {
                lo.isFinite() && hi.isFinite() -> {
                    val c = (lo + hi) / 2.0
                    val d = (hi - lo) / 2.0
                    x = c + d * Math.tanh(u)
                    dx = d * (Math.PI / 2.0) * coshT / (Math.cosh(u) * Math.cosh(u))
                }
                lo == Double.NEGATIVE_INFINITY && hi == Double.POSITIVE_INFINITY -> {
                    x = Math.sinh(u)
                    dx = Math.cosh(u) * (Math.PI / 2.0) * coshT
                }
                hi == Double.POSITIVE_INFINITY -> {
                    val e = Math.exp(u)
                    x = lo + e
                    dx = e * (Math.PI / 2.0) * coshT
                }
                else -> {
                    val e = Math.exp(u)
                    x = hi - e
                    dx = e * (Math.PI / 2.0) * coshT
                }
            }
            if (!x.isFinite() || !dx.isFinite()) continue
            val strictlyInside = x > lo && x < hi
            if (strictlyInside) interiorPoints++
            val fv = f(x)
            if (fv == null || !fv.isFinite()) {
                if (strictlyInside) skippedInterior++
                continue
            }
            val g = fv * dx
            if (!g.isFinite()) {
                if (strictlyInside) skippedInterior++
                continue
            }
            gs.add(g)
            sum += g
            val ag = abs(g)
            if (ag > maxAbsG) maxAbsG = ag
        }
        if (gs.isEmpty()) return null
        if (interiorPoints > 4 && skippedInterior.toDouble() > 0.02 * interiorPoints) return null
        if (maxAbsG > 0.0) {
            val tail = maxOf(abs(gs.first()), abs(gs.last()))
            if (tail > 1e-6 * maxAbsG) return null
        }
        return h * sum
    }

    /** Adaptive Simpson integration; returns null if the integrand is undefined. */
    fun adaptiveSimpson(node: Node, v: String, lo: Double, hi: Double, maxDepth: Int = 24): Double? =
        adaptiveSimpsonDetailed(node, v, lo, hi, maxDepth).value

    private data class RefineOutcome(val value: Double?, val converged: Boolean)

    private fun refine(f: (Double) -> Double?, lo: Double, hi: Double, whole: Double, depth: Int, maxDepth: Int): RefineOutcome {
        // Hitting the depth limit means the error target was not reached: the
        // coarse value is still returned, but marked as not converged.
        if (depth >= maxDepth) return RefineOutcome(whole, false)
        val mid = (lo + hi) / 2
        val fLo = f(lo) ?: return RefineOutcome(null, false)
        val fHi = f(hi) ?: return RefineOutcome(null, false)
        val lm = f((lo + mid) / 2); val mm = f(mid); val rm = f((mid + hi) / 2)
        // A singularity found only during refinement is a real failure: do not
        // present the coarse estimate from before refinement as the answer.
        if (lm == null || mm == null || rm == null) return RefineOutcome(null, false)
        val left = simpson(fLo, lm, mm, mid - lo)
        val right = simpson(mm, rm, fHi, hi - mid)
        val sum = left + right
        if (depth >= MIN_CONVERGENCE_DEPTH && abs(sum - whole) < 1e-13 * maxOf(1.0, abs(sum))) return RefineOutcome(sum, true)
        val l = refine(f, lo, mid, left, depth + 1, maxDepth)
        val lv = l.value ?: return RefineOutcome(null, false)
        val r = refine(f, mid, hi, right, depth + 1, maxDepth)
        val rv = r.value ?: return RefineOutcome(null, false)
        return RefineOutcome(lv + rv, l.converged && r.converged)
    }

    private fun simpson(a: Double, m: Double, b: Double, h: Double): Double = (h / 6) * (a + 4 * m + b)
}

data class IntegrationResult(
    val expression: String,
    val value: String,
    val method: String,
    val exact: Boolean,
    val steps: List<String>,
)