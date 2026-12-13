package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok
import kotlin.math.abs

/**
 * Equation solving (roots, extrema) and first-order differential equations.
 */
object EquationEngine {

    /**
     * Finds roots of f(x) = 0 on [from, to] by scanning for sign changes and
     * refining each bracket with bisection (guaranteed convergence).
     */
    fun solveRoots(expr: String, fromText: String, toText: String, samples: Int = 2000): CalcResult<RootResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val from = fromText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The interval start must be a number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_START_NOT_NUMBER)
        val to = toText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The interval end must be a number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_END_NOT_NUMBER)
        // 07-F12: NaN/Infinity bounds parse as doubles but cannot be scanned.
        if (!from.isFinite()) return errLocalized(ErrorKind.InvalidInput, "The interval start must be a finite number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_START_NOT_NUMBER)
        if (!to.isFinite()) return errLocalized(ErrorKind.InvalidInput, "The interval end must be a finite number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_END_NOT_NUMBER)
        if (from >= to) return errLocalized(ErrorKind.InvalidInput, "The interval must be increasing",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_NOT_INCREASING)
        // 07-F11: evaluate in the expression's own variable, not always "x".
        val v = soleVariable(n) ?: return err(ErrorKind.InvalidInput,
            "Roots need an expression in a single variable")

        val f = { x: Double -> Evaluator.eval(n, mapOf(v to x)).valueOrNull() }
        val stepSize = (to - from) / samples
        val xs = DoubleArray(samples + 1) { from + it * stepSize }
        val ys = Array(samples + 1) { f(xs[it]) }
        val roots = mutableListOf<Double>()
        // 07-F3: a run of exact-zero samples is an identically-zero segment,
        // not one root per sample. Report it by its endpoints (plus a step).
        val zeroSegments = mutableListOf<Pair<Double, Double>>()
        var runStart = -1
        for (i in 0..samples) {
            val isZero = ys[i] == 0.0
            if (isZero && runStart < 0) runStart = i
            if (!isZero || i == samples) {
                if (runStart >= 0) {
                    val runEnd = if (isZero) i else i - 1
                    if (runEnd > runStart) {
                        zeroSegments.add(xs[runStart] to xs[runEnd])
                        roots.add(xs[runStart])
                        roots.add(xs[runEnd])
                    } else {
                        roots.add(xs[runStart])
                    }
                    runStart = -1
                }
            }
        }
        // Sign-change brackets between nonzero defined samples (07-F1: the
        // refined candidate is verified inside bisect before it is a root).
        for (i in 1..samples) {
            val prevY = ys[i - 1]
            val y = ys[i]
            if (prevY != null && y != null && prevY != 0.0 && y != 0.0 && (prevY > 0) != (y > 0)) {
                bisect(f, xs[i - 1], xs[i])?.let { roots.add(it) }
            }
        }
        // 07-F2: roots on a domain edge (defined on one side only, e.g. sqrt(x) at 0).
        for (i in 1..samples) {
            val prevY = ys[i - 1]
            val y = ys[i]
            if (prevY == null && y != null) {
                edgeRoot(f, xs[i - 1], xs[i])?.let { roots.add(it) }
            } else if (prevY != null && y == null) {
                edgeRoot(f, xs[i], xs[i - 1])?.let { roots.add(it) }
            }
        }
        // 07-F2: tangent (even-multiplicity) and close-pair roots. At a local
        // dip of |f| with no root nearby, sub-scan the bracket finely for a
        // close pair; failing that, minimise |f| and accept only a true touch.
        for (i in 1 until samples) {
            val yPrev = ys[i - 1] ?: continue
            val y = ys[i] ?: continue
            val yNext = ys[i + 1] ?: continue
            if (y == 0.0 || yPrev == 0.0 || yNext == 0.0) continue
            val ay = abs(y)
            if (ay >= abs(yPrev) || ay >= abs(yNext)) continue
            if (roots.any { abs(it - xs[i]) <= stepSize * 1.5 }) continue
            val a = xs[i - 1]
            val b = xs[i + 1]
            var foundHere = 0
            var px = a
            var py = f(a)
            for (j in 1..100) {
                val x = a + (b - a) * j / 100.0
                val yy = f(x)
                if (yy == 0.0) {
                    // Exact-zero subpoint: a root the sign-change test cannot see
                    // (and the next subpoint has py == 0.0, so it is skipped too).
                    roots.add(x); foundHere++
                } else if (py != null && yy != null && py != 0.0 && (py > 0) != (yy > 0)) {
                    bisect(f, px, x)?.let { roots.add(it); foundHere++ }
                }
                px = x; py = yy
            }
            if (foundHere == 0) {
                val scale = maxOf(abs(yPrev), ay, abs(yNext))
                goldenMinAbs(f, a, b)?.let { (xStar, fxStar) ->
                    if (abs(fxStar) <= 1e-7 * maxOf(1.0, scale)) roots.add(xStar)
                }
            }
        }
        val uniq = roots.distinctBy { Math.round(it * 1e8) / 1e8 }.sorted()
        return ok(
            RootResult(
                NodePrinter.print(n), uniq,
                listOf(
                    "Scanned [${NodePrinter.format(from)}, ${NodePrinter.format(to)}] for sign changes of ${NodePrinter.print(n)} = 0.",
                    "Each bracket is refined by bisection, and a candidate is only kept when the function is actually near zero there — a pole that merely changes sign is not a root.",
                    "Tangent roots (where the graph touches zero without crossing) and roots on a domain edge are looked for separately.",
                ) + zeroSegments.map { (segFrom, segTo) ->
                    "${NodePrinter.print(n)} is zero at every sampled point between ${NodePrinter.format(segFrom)} and ${NodePrinter.format(segTo)} (identically zero there), so it is reported by those endpoints, not once per sample."
                } + listOf(
                    if (uniq.isEmpty()) "No root was found in this interval at a scan resolution of ${NodePrinter.format(stepSize)} — try a wider range, or a narrower interval around a suspected tangent root." else "Found ${uniq.size} root(s).",
                ),
            ),
        )
    }

    private fun bisect(f: (Double) -> Double?, a: Double, b: Double, tol: Double = 1e-12): Double? {
        var lo = a; var hi = b
        var flo = f(lo) ?: return null
        var fhi = f(hi) ?: return null
        // 07-F1: verify against the ORIGINAL bracket ends. Near a pole the
        // shrunk bracket's own ends are enormous too, so only the original
        // scale distinguishes a true root (residual -> 0) from a pole
        // (residual blows up, e.g. tan at pi/2 or 1/x at 0).
        val endScale = maxOf(abs(flo), abs(fhi))
        var iter = 0
        while (abs(hi - lo) > tol && iter < 200) {
            val mid = (lo + hi) / 2
            val fm = f(mid) ?: return null
            if (fm == 0.0) return mid
            if ((flo < 0) != (fm < 0)) { hi = mid; fhi = fm } else { lo = mid; flo = fm }
            iter++
        }
        val candidate = (lo + hi) / 2
        val fc = f(candidate) ?: return null
        if (!fc.isFinite()) return null
        if (abs(fc) > 1e-6 * maxOf(1.0, endScale)) return null
        return candidate
    }

    /**
     * 07-F2: root on the edge of the domain, between a point where f is
     * undefined ([nullX]) and a defined point ([defX]). Refines the
     * defined/undefined boundary; accepts it only when f actually tends
     * to zero there (a boundary pole such as 1/sqrt(x) is rejected).
     */
    private fun edgeRoot(f: (Double) -> Double?, nullX: Double, defX: Double): Double? {
        var lo = nullX
        var hi = defX
        repeat(80) {
            val mid = (lo + hi) / 2
            if (f(mid) == null) lo = mid else hi = mid
        }
        val fh = f(hi) ?: return null
        val fDef = f(defX) ?: return null
        return if (fh == 0.0 || abs(fh) <= 1e-6 * maxOf(1.0, abs(fDef))) hi else null
    }

    /** Golden-section minimisation of |f| on [a, b]; null counts as +infinity. */
    private fun goldenMinAbs(f: (Double) -> Double?, a0: Double, b0: Double): Pair<Double, Double>? {
        var a = a0
        var b = b0
        val gr = (Math.sqrt(5.0) - 1.0) / 2.0
        fun g(x: Double): Double = f(x)?.let { abs(it) } ?: Double.POSITIVE_INFINITY
        var c = b - gr * (b - a)
        var d = a + gr * (b - a)
        var gc = g(c)
        var gd = g(d)
        repeat(80) {
            if (gc < gd) {
                b = d; d = c; gd = gc; c = b - gr * (b - a); gc = g(c)
            } else {
                a = c; c = d; gc = gd; d = a + gr * (b - a); gd = g(d)
            }
        }
        val x = (a + b) / 2
        val fx = f(x) ?: return null
        return x to fx
    }

    /** Local extrema via f'(x) = 0, classified by the second derivative. */
    fun extrema(expr: String, fromText: String, toText: String): CalcResult<ExtremaResult> = guarded {
        val node = parseOrErr(expr)
        if (node is CalcResult.Err) return node
        val n = (node as CalcResult.Ok).value
        val from = fromText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The interval start must be a number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_START_NOT_NUMBER)
        val to = toText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The interval end must be a number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_END_NOT_NUMBER)
        // 07-F12: NaN/Infinity bounds parse as doubles but cannot be scanned.
        if (!from.isFinite()) return errLocalized(ErrorKind.InvalidInput, "The interval start must be a finite number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_START_NOT_NUMBER)
        if (!to.isFinite()) return errLocalized(ErrorKind.InvalidInput, "The interval end must be a finite number",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_END_NOT_NUMBER)
        if (from >= to) return errLocalized(ErrorKind.InvalidInput, "The interval must be increasing",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_NOT_INCREASING)
        // 07-F11: differentiate and evaluate in the expression's own variable.
        val v = soleVariable(n) ?: return err(ErrorKind.InvalidInput,
            "Extrema need an expression in a single variable")

        val firstDerivRaw = DifferentiationEngine.differentiate(n, v)
        if (firstDerivRaw is CalcResult.Err) return firstDerivRaw
        val firstDeriv = Simplifier.simplify((firstDerivRaw as CalcResult.Ok).value)
        // 07-F3: a constant function has derivative identically zero; there
        // are no stationary points (not one per scan sample).
        if ((firstDeriv is Node.Num && firstDeriv.value == 0.0) || NodePrinter.print(firstDeriv) == "0") {
            return ok(
                ExtremaResult(
                    NodePrinter.print(n), emptyList(),
                    listOf(
                        "Differentiate: f'($v) = 0.",
                        "The function is constant, so it has no stationary points.",
                    ),
                ),
            )
        }

        // Stationary points satisfy f'(x) = 0, so scan the derivative, not f.
        val critical = (solveRoots(NodePrinter.print(firstDeriv), fromText, toText).valueOrNull())?.roots
            ?: return errLocalized(ErrorKind.Domain, "Could not scan the derivative for stationary points",
            EngineErrorKeysCalculus.EXTREMA_SCAN_FAILED)
        val f = { x: Double -> Evaluator.eval(n, mapOf(v to x)).valueOrNull() }
        // Prefer an exact f″ by differentiating again; fall back to a numeric
        // estimate only where that is not possible.
        val secondDerivNode = (DifferentiationEngine.differentiate(firstDeriv, v) as? CalcResult.Ok)?.value
        // 07-F4: a cusp (|x| at 0) makes f' undefined at the extremum, with
        // opposite signs on either side. Such a sample breaks the f' root
        // scan, so look for undefined f' samples flanked by a sign change
        // and refine the boundary between them.
        val cuspCandidates = mutableListOf<Double>()
        run {
            val fd = { x: Double -> Evaluator.eval(firstDeriv, mapOf(v to x)).valueOrNull() }
            val nSamples = 2000
            val step = (to - from) / nSamples
            val dys = Array(nSamples + 1) { fd(from + it * step) }
            for (i in 1 until nSamples) {
                val yMid = dys[i]
                val yL = dys[i - 1]
                val yR = dys[i + 1]
                if (yMid != null || yL == null || yR == null) continue
                if (yL == 0.0 || yR == 0.0 || (yL > 0) == (yR > 0)) continue
                var lo = from + (i - 1) * step
                var hi = from + (i + 1) * step
                val leftPositive = yL > 0
                repeat(80) {
                    val mid = (lo + hi) / 2
                    val fm = fd(mid)
                    if (fm == null || (fm > 0) == leftPositive) lo = mid else hi = mid
                }
                val candidate = (lo + hi) / 2
                if (f(candidate) != null) cuspCandidates.add(candidate)
            }
        }
        val allCritical = (critical + cuspCandidates).distinctBy { Math.round(it * 1e8) / 1e8 }.sorted()
        val points = ArrayList<Triple<Double, Double, String>>()
        for (x in allCritical) {
            val y = f(x) ?: continue
            val kind = classifyStationaryPoint(firstDeriv, secondDerivNode, x, v)
            points.add(Triple(x, y, kind))
        }
        // 07-F5: endpoints are candidates for the interval's largest and
        // smallest values, reported with a distinct kind. An endpoint that
        // is already a stationary point keeps that classification.
        var endpointAdded = false
        val endpointValues = listOf(from, to).mapNotNull { x -> f(x)?.let { x to it } }
        for ((x, y) in endpointValues) {
            if (points.any { abs(it.first - x) <= 1e-9 * (1.0 + abs(x)) }) continue
            val otherY = endpointValues.firstOrNull { it.first != x }?.second
            val isMax = points.all { y >= it.second } && (otherY == null || y >= otherY)
            val isMin = points.all { y <= it.second } && (otherY == null || y <= otherY)
            val kind = when {
                isMax && !isMin -> "Endpoint maximum"
                isMin && !isMax -> "Endpoint minimum"
                else -> continue
            }
            points.add(Triple(x, y, kind))
            endpointAdded = true
        }
        points.sortBy { it.first }
        return ok(
            ExtremaResult(
                NodePrinter.print(n), points,
                listOf(
                    "Differentiate: f'($v) = ${NodePrinter.print(firstDeriv)}.",
                    "Stationary points satisfy f'($v) = 0 inside [${NodePrinter.format(from)}, ${NodePrinter.format(to)}].",
                    "Each is classified with f''($v); when that is zero, higher derivatives " +
                        "and the sign change of f'($v) are checked.",
                    "The interval endpoints are also tested and reported when they give the largest or smallest value found.",
                    if (points.isEmpty()) "No stationary point was found in this interval."
                    else if (endpointAdded) "Found ${points.size} point(s), including endpoint extrema."
                    else "Found ${points.size} stationary point(s).",
                ),
            ),
        )
    }

    /**
     * A zero second derivative is inconclusive, not automatically an
     * inflection. The first non-zero higher derivative decides: an even order
     * gives an extremum and an odd order gives a stationary inflection.
     */
    private fun classifyStationaryPoint(
        firstDeriv: Node,
        secondDerivNode: Node?,
        x: Double,
        v: String,
    ): String {
        val second = secondDerivNode?.let { DifferentiateNumeric.evaluateAt(it, v, x) }
            ?: DifferentiateNumeric.secondDerivative(firstDeriv, v, x)
        // 07-F4: a null f'' (e.g. at a cusp) is not inconclusive by itself —
        // fall through to the sign-of-f' check below.
        if (second != null && abs(second) > 1e-9) {
            return if (second < 0) "Local maximum" else "Local minimum"
        }

        var derivative = secondDerivNode
        for (order in 3..10) {
            derivative = (derivative?.let { DifferentiationEngine.differentiate(it, v) } as? CalcResult.Ok)
                ?.value ?: break
            val value = DifferentiateNumeric.evaluateAt(derivative, v, x)
                ?: break
            if (abs(value) > 1e-8) {
                return when {
                    order % 2 == 1 -> "Stationary point (inflection)"
                    value > 0 -> "Local minimum"
                    else -> "Local maximum"
                }
            }
        }

        // Fallback for functions whose higher symbolic derivatives are not
        // available: inspect the sign of f' on either side of the point.
        val h = 1e-4
        val left = DifferentiateNumeric.evaluateAt(firstDeriv, v, x - h)
        val right = DifferentiateNumeric.evaluateAt(firstDeriv, v, x + h)
        if (left == null || right == null || left == 0.0 || right == 0.0) {
            return "Stationary point (inconclusive)"
        }
        return when {
            left < 0 && right > 0 -> "Local minimum"
            left > 0 && right < 0 -> "Local maximum"
            else -> "Stationary point (inflection)"
        }
    }

    /** Solves y' = g(x, y) with RK4 from (x₀, y₀) over n steps. */
    fun solveODE(
        odeText: String,
        varName: String,
        x0Text: String,
        y0Text: String,
        stepsText: String,
        stepText: String,
    ): CalcResult<OdeResult> = guarded {
        val node = parseOrErr(odeText)
        if (node is CalcResult.Err) return node
        val g = (node as CalcResult.Ok).value
        val x0 = x0Text.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The initial x must be a number", EngineErrorKeysCalculus.ODE_INITIAL_X_NOT_NUMBER)
        val y0 = y0Text.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The initial y must be a number", EngineErrorKeysCalculus.ODE_INITIAL_Y_NOT_NUMBER)
        val steps = stepsText.trim().toIntOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The number of steps must be a whole number",
            EngineErrorKeysCalculus.ODE_STEPS_NOT_WHOLE)
        val h = stepText.trim().toDoubleOrNull() ?: return errLocalized(ErrorKind.InvalidInput, "The step size must be a number", EngineErrorKeysCalculus.ODE_STEP_NOT_NUMBER)
        if (steps <= 0 || steps > 10000) return errLocalized(ErrorKind.InvalidInput, "Choose between 1 and 10000 steps",
            EngineErrorKeysCalculus.ODE_STEPS_OUT_OF_RANGE)
        if (h <= 0) return errLocalized(ErrorKind.InvalidInput, "The step size must be greater than zero",
            EngineErrorKeysCalculus.ODE_STEP_NOT_POSITIVE)

        val v = varName.lowercase()
        val f = { x: Double, y: Double -> Evaluator.eval(g, mapOf(v to x, "y" to y)).valueOrNull() }
        var x = x0; var y = y0
        val points = mutableListOf(Triple(x, y, 0))
        repeat(steps) {
            val k1 = f(x, y) ?: return errLocalized(ErrorKind.Domain,
                    "y' is undefined at x = ${NodePrinter.format(x)}, y = ${NodePrinter.format(y)}",
                    EngineErrorKeysCalculus.ODE_RHS_UNDEFINED, NodePrinter.format(x), NodePrinter.format(y))
            val k2 = f(x + h / 2, y + h / 2 * k1) ?: return errLocalized(ErrorKind.Domain, "The solution left the defined region", EngineErrorKeysCalculus.ODE_LEFT_REGION)
            val k3 = f(x + h / 2, y + h / 2 * k2) ?: return errLocalized(ErrorKind.Domain, "The solution left the defined region", EngineErrorKeysCalculus.ODE_LEFT_REGION)
            val k4 = f(x + h, y + h * k3) ?: return errLocalized(ErrorKind.Domain, "The solution left the defined region", EngineErrorKeysCalculus.ODE_LEFT_REGION)
            y += h / 6 * (k1 + 2 * k2 + 2 * k3 + k4)
            x += h
            if (!y.isFinite() || !x.isFinite()) {
                return errLocalized(ErrorKind.Overflow, "The numerical solution is not representable",
                    EngineErrorKeysCalculus.ODE_NUMERICAL_NOT_REPRESENTABLE)
            }
            points.add(Triple(x, y, it + 1))
        }
        return ok(
            OdeResult(
                equation = "dy/d$v = ${NodePrinter.print(g)}",
                points = points,
                finalY = y,
                steps = listOf(
                    "Solved with the 4th-order Runge–Kutta method.",
                    "Start y(${NodePrinter.format(x0)}) = ${NodePrinter.format(y0)}, step h = ${NodePrinter.format(h)}, $steps steps.",
                    "Result y(${NodePrinter.format(x)}) ≈ ${NodePrinter.format(y)}",
                ),
            ),
        )
    }

    /**
     * 07-F11: the single variable a roots/extrema expression is in, or null
     * when it mentions several. A constant expression reports "x" (its
     * value does not depend on the variable).
     */
    private fun soleVariable(n: Node): String? {
        val vars = linkedSetOf<String>()
        collectVariables(n, vars)
        return if (vars.size <= 1) vars.firstOrNull() ?: "x" else null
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

    private fun parseOrErr(expr: String): CalcResult<Node> = CalculusParser.parse(expr)
}

/**
 * Derivatives that are not worth carrying symbolically through a whole
 * expression tree.
 */
object DifferentiateNumeric {

    /** Value of [node] at [at], or null where it is undefined. */
    fun evaluateAt(node: Node, v: String, at: Double): Double? =
        Evaluator.eval(node, mapOf(v to at)).valueOrNull()

    /**
     * f″ at [at], given the tree for f′.
     *
     * The formula is the central difference of f′, (g(x+h) − g(x−h)) ÷ 2h. Using
     * the second-difference form (a − 2b + c) ÷ h² on g would measure g″, that is
     * f‴ — which silently classifies every quadratic as an inflection point.
     */
    fun secondDerivative(firstDeriv: Node, v: String, at: Double, h: Double = 1e-5): Double? {
        val f = { x: Double -> Evaluator.eval(firstDeriv, mapOf(v to x)).valueOrNull() }
        val a = f(at + h) ?: return null
        val c = f(at - h) ?: return null
        return (a - c) / (2 * h)
    }
}

data class RootResult(val expression: String, val roots: List<Double>, val steps: List<String>)
data class ExtremaResult(val expression: String, val points: List<Triple<Double, Double, String>>, val steps: List<String>)
data class OdeResult(
    val equation: String,
    val points: List<Triple<Double, Double, Int>>,
    val finalY: Double,
    val steps: List<String>,
)