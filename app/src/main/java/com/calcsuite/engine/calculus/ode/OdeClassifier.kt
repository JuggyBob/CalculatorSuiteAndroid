package com.calcsuite.engine.calculus.ode

import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.Simplifier
import kotlin.math.abs

/**
 * Works out what kind of equation was entered, so the solver can pick a method
 * and the explanation can say why.
 */
object OdeClassifier {

    fun classify(ode: ParsedOde): OdeClassification {
        val order = ode.order
        val dependent = ode.dependent
        val independent = ode.independent

        // The right-hand side of the standard form is what the classification
        // looks at: y⁽ⁿ⁾ = …
        val solvedFor = ode.normalisedRhs
        val rhsMentionsY = OdeParser.containsVariable(ode.rhs, dependent)

        val separable = findSeparableForm(ode)
        val isFirstOrderLinear = order == 1 &&
            ode.coefficient(0) != null &&
            !rhsMentionsY &&
            !OdeParser.containsDerivative(ode.rhs)

        // The characteristic equation describes the homogeneous part, so the
        // forcing term must not bring y back in.
        // 08-7: the y coefficient (k = 0) counts too; skipping it called
        // y'' + x*y = 1 constant-coefficient.
        val hasConstantCoefficients = (0..order).all { k ->
            // A missing coefficient is zero, which is a constant.
            val c = ode.coefficient(k) ?: return@all true
            OdeParser.numericValue(c) != null
        } && !rhsMentionsY && !OdeParser.containsDerivative(ode.rhs)

        val isHomogeneous = OdeParser.isZero(ode.rhs)

        val isExact = detectExact(ode)
        val isHomogeneousFirstOrder = order == 1 && detectHomogeneousFirstOrder(ode)

        val summary = buildString {
            append("This is a ")
            append(
                when (order) {
                    1 -> "first-order"
                    2 -> "second-order"
                    3 -> "third-order"
                    else -> "$order-th order"
                },
            )
            append(" differential equation")
            if (isFirstOrderLinear) append(", linear in y")
            if (isHomogeneous) append(", with no forcing term")
            append(".")
            if (order >= 1 && !isFirstOrderLinear && rhsMentionsY) {
                append(" y appears on the right-hand side, so the equation is not linear in y.")
            }
        }

        return OdeClassification(
            order = order,
            isLinear = isFirstOrderLinear || (order >= 1 && !rhsMentionsY),
            isHomogeneous = isHomogeneous,
            isHomogeneousFirstOrder = isHomogeneousFirstOrder,
            isExact = isExact,
            separable = separable,
            isFirstOrderLinear = isFirstOrderLinear,
            hasConstantCoefficients = hasConstantCoefficients,
            summary = summary,
        )
    }

    /**
     * Looks for a factorisation of the right-hand side into a part that depends
     * on x alone and a part that depends on y alone.
     *
     * The test is structural: the right-hand side is split into its
     * multiplicative factors, and every factor has to depend on x or on y, but
     * not on both. A sum such as `x + y` therefore fails, which is right — it
     * cannot be separated.
     */
    fun findSeparableForm(ode: ParsedOde): SeparableForm? {
        val dependent = ode.dependent
        val independent = ode.independent
        // The test is on y' = …, which is the normalised right-hand side. The
        // raw right-hand side of `y' + y = x` is just `x`, which would look
        // separable when it is not.
        val rhs = ode.normalisedRhs
        if (OdeParser.isZero(rhs)) return null

        val factors = OdeParser.flattenProduct(rhs)
        val xFactors = mutableListOf<Node>()
        val yFactors = mutableListOf<Node>()
        for (factor in factors) {
            val hasY = OdeParser.containsVariable(factor, dependent)
            val hasX = OdeParser.containsVariable(factor, independent)
            when {
                hasY && hasX -> return null      // a factor that mixes them
                hasY -> yFactors.add(factor)
                else -> xFactors.add(factor)    // x-only, or a constant
            }
        }
        if (xFactors.isEmpty() && yFactors.isEmpty()) return null
        return SeparableForm(
            a = product(xFactors),
            b = product(yFactors),
        )
    }

    private fun product(factors: List<Node>): Node {
        var acc: Node? = null
        for (factor in factors) {
            // A leading one is left out, so 1·2·y reads as 2·y.
            if (acc == null && factor is Node.Num && factor.value == 1.0) continue
            acc = if (acc == null) factor else Node.Mul(acc, factor)
        }
        return acc ?: Node.Num(1.0)
    }

    /**
     * Detects the exact form M(x,y) + N(x,y)·y′ = 0.
     *
     * The engine's standard form is a1·y′ + a0·y = F(x,y), with the `y` factor
     * of the a0 term kept explicitly. Moving everything to one side therefore
     * gives M = a0·y − F and N = a1 (an absent a0 means zero). The equation is
     * exact when the mixed partials agree, ∂M/∂y = ∂N/∂x. The parser keeps the
     * derivative coefficient free of y, so N depends on x alone, while F may
     * still depend on y and give M its y dependence.
     */
    fun detectExact(ode: ParsedOde): Boolean {
        if (ode.order != 1) return false
        val a0 = ode.coefficient(0) ?: Node.Num(0.0)
        val a1 = ode.coefficient(1) ?: return false
        val m = OdeParser.subtractTerms(Node.Mul(a0, Node.Var(ode.dependent)), ode.rhs)
        val n = a1
        val dmDy = partial(m, ode.dependent)
        val dnDx = partial(n, ode.independent)
        if (dmDy == null || dnDx == null) return false
        return treesEqual(dmDy, dnDx)
    }

    /**
     * Detects the homogeneous first-order form y′ = F(y/x).
     *
     * The right-hand side has to be a function of the ratio alone.
     */
    fun detectHomogeneousFirstOrder(ode: ParsedOde): Boolean {
        if (ode.order != 1) return false
        // 08-5: in the normal form dy/dx = ... there is no y term on the
        // left, so an absent a0 means a0 = 0 rather than "not applicable".
        // A present but non-constant a0 (or a non-constant a1) still rules
        // this method out, which numericValue returning null captures.
        val a0 = ode.coefficient(0)
        val a0Value = if (a0 == null) 0.0 else OdeParser.numericValue(a0) ?: return false
        if (a0Value != 0.0) return false
        val a1 = ode.coefficient(1) ?: return false
        val a1Value = OdeParser.numericValue(a1) ?: return false
        if (a1Value == 0.0) return false
        // The equation in the form y' = ... is what has to be a function of
        // the ratio alone, so look at the normalised right-hand side. This
        // also keeps a non-unit a1 from distorting the test.
        val rhs = ode.normalisedRhs
        // The ratio is the only combination of x and y the right-hand side may
        // use, so it must mention y and x together and nothing else.
        val variables = OdeParser.variables(rhs)
        val plain = variables.filter { !it.startsWith(OdeParser.DERIVATIVE_PREFIX) }
        if (plain.size != 2) return false
        if (!plain.contains(ode.dependent.lowercase())) return false
        if (!plain.contains(ode.independent.lowercase())) return false
        // Both must appear only as a ratio: check that the tree is built from
        // y/x subterms (08-5), not merely that x and y both occur somewhere.
        return mentionsOnlyRatio(rhs, ode.independent, ode.dependent)
    }

    /**
     * True when the tree is a function of the ratio y/x alone: every
     * occurrence of x or y sits inside a y/x (or x/y) subterm, or in a
     * matching pair of powers such as y^k/x^k. A bare x or y anywhere
     * outside such a subterm makes the whole tree not a function of the
     * ratio, so e.g. x + y is rejected.
     */
    private fun mentionsOnlyRatio(node: Node, x: String, y: String): Boolean {
        fun isVar(candidate: Node, name: String): Boolean =
            candidate is Node.Var && candidate.name.equals(name, ignoreCase = true)
        fun isRatio(candidate: Node): Boolean = candidate is Node.Div &&
            ((isVar(candidate.a, y) && isVar(candidate.b, x)) ||
                (isVar(candidate.a, x) && isVar(candidate.b, y)))
        fun isSamePowerRatio(candidate: Node): Boolean {
            if (candidate !is Node.Div) return false
            val numerator = candidate.a as? Node.Pow ?: return false
            val denominator = candidate.b as? Node.Pow ?: return false
            val exponent = (numerator.b as? Node.Num)?.value ?: return false
            if (exponent != (denominator.b as? Node.Num)?.value) return false
            return (isVar(numerator.a, y) && isVar(denominator.a, x)) ||
                (isVar(numerator.a, x) && isVar(denominator.a, y))
        }
        return when (node) {
            is Node.Num, is Node.Const -> true
            is Node.Var -> false
            is Node.Neg -> mentionsOnlyRatio(node.a, x, y)
            is Node.Add -> mentionsOnlyRatio(node.a, x, y) && mentionsOnlyRatio(node.b, x, y)
            is Node.Sub -> mentionsOnlyRatio(node.a, x, y) && mentionsOnlyRatio(node.b, x, y)
            is Node.Mul -> mentionsOnlyRatio(node.a, x, y) && mentionsOnlyRatio(node.b, x, y)
            is Node.Div -> isRatio(node) || isSamePowerRatio(node) ||
                (mentionsOnlyRatio(node.a, x, y) && mentionsOnlyRatio(node.b, x, y))
            is Node.Pow -> mentionsOnlyRatio(node.a, x, y) && mentionsOnlyRatio(node.b, x, y)
            is Node.Fun -> node.args.all { mentionsOnlyRatio(it, x, y) }
        }
    }

    /** The partial derivative of a tree with respect to a variable. */
    fun partial(node: Node, variable: String): Node? =
        DifferentiationEngine.differentiate(node, variable).valueOrNull()

    /** True when two trees are the same up to simplification. */
    fun treesEqual(a: Node, b: Node): Boolean {
        if (NodePrinter.print(Simplifier.simplify(a)) == NodePrinter.print(Simplifier.simplify(b))) {
            return true
        }
        // Compare numerically at a few points, which catches the cases where the
        // printed forms differ but the functions do not (2x and x + x). Comparing
        // derivatives alone would also call 2x + 1 and 2x + 3 equal, so the
        // sample check is required here.
        return numericallyEqual(a, b)
    }

    private fun numericallyEqual(a: Node, b: Node): Boolean {
        // 08-6: sample every variable the trees actually mention (the old
        // sampler bound only a literal "x", so partials in y never evaluated
        // and the loop fell through to a vacuous true), and require at
        // least one successful comparison before calling the trees equal.
        val names = (OdeParser.variables(a) + OdeParser.variables(b))
            .filterNot { it.startsWith(OdeParser.DERIVATIVE_PREFIX) }
            .sorted()
        val samples = listOf(
            0.37 to 1.3,
            1.0 to 2.0,
            2.0 to -0.7,
            -1.25 to 0.9,
            0.5 to -1.7,
        )
        var compared = 0
        for ((first, second) in samples) {
            val env = if (names.isEmpty()) {
                emptyMap()
            } else {
                names.mapIndexed { index, name ->
                    name to if (index % 2 == 0) first else second
                }.toMap()
            }
            val va = com.calcsuite.engine.calculus.Evaluator.eval(a, env).valueOrNull()
            val vb = com.calcsuite.engine.calculus.Evaluator.eval(b, env).valueOrNull()
            if (va == null || vb == null) continue
            compared++
            if (abs(va - vb) > 1e-9 * maxOf(1.0, abs(va))) return false
        }
        return compared > 0
    }
}
