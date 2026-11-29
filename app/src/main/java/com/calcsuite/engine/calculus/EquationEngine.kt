package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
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
        if (from >= to) return errLocalized(ErrorKind.InvalidInput, "The interval must be increasing",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_NOT_INCREASING)

        val f = { x: Double -> Evaluator.eval(n, mapOf("x" to x)).valueOrNull() }
        val roots = mutableListOf<Double>()
        val stepSize = (to - from) / samples
        var prevX = from
        var prevY = f(from)
        for (i in 1..samples) {
            val x = from + i * stepSize
            val y = f(x)
            if (y != null && prevY != null) {
                if (prevY == 0.0) roots.add(prevX)
                else if (y == 0.0) roots.add(x)
                else if ((prevY > 0) != (y > 0)) {
                    bisect(f, prevX, x)?.let { roots.add(it) }
                }
            }
            prevX = x; prevY = y
        }
        val uniq = roots.distinctBy { Math.round(it * 1e8) / 1e8 }.sorted()
        return ok(
            RootResult(
                NodePrinter.print(n), uniq,
                listOf(
                    "Scanned [${NodePrinter.format(from)}, ${NodePrinter.format(to)}] for sign changes of ${NodePrinter.print(n)} = 0.",
                    "Each bracket is refined by bisection.",
                    if (uniq.isEmpty()) "No root was found in this interval — try a wider range." else "Found ${uniq.size} root(s).",
                ),
            ),
        )
    }

    private fun bisect(f: (Double) -> Double?, a: Double, b: Double, tol: Double = 1e-12): Double? {
        var lo = a; var hi = b
        var flo = f(lo) ?: return null
        var fhi = f(hi) ?: return null
        var iter = 0
        while (abs(hi - lo) > tol && iter < 200) {
            val mid = (lo + hi) / 2
            val fm = f(mid) ?: return null
            if (fm == 0.0) return mid
            if ((flo < 0) != (fm < 0)) { hi = mid; fhi = fm } else { lo = mid; flo = fm }
            iter++
        }
        return (lo + hi) / 2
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
        if (from >= to) return errLocalized(ErrorKind.InvalidInput, "The interval must be increasing",
            EngineErrorKeysCalculus.EQUATION_INTERVAL_NOT_INCREASING)

        val firstDerivRaw = DifferentiationEngine.differentiate(n, "x")
        if (firstDerivRaw is CalcResult.Err) return firstDerivRaw
        val firstDeriv = Simplifier.simplify((firstDerivRaw as CalcResult.Ok).value)

        // Stationary points satisfy f'(x) = 0, so scan the derivative, not f.
        val critical = (solveRoots(NodePrinter.print(firstDeriv), fromText, toText).valueOrNull())?.roots
            ?: return errLocalized(ErrorKind.Domain, "Could not scan the derivative for stationary points",
            EngineErrorKeysCalculus.EXTREMA_SCAN_FAILED)
        val f = { x: Double -> Evaluator.eval(n, mapOf("x" to x)).valueOrNull() }
        // Prefer an exact f″ by differentiating again; fall back to a numeric
        // estimate only where that is not possible.
        val secondDerivNode = (DifferentiationEngine.differentiate(firstDeriv, "x") as? CalcResult.Ok)?.value
        val points = ArrayList<Triple<Double, Double, String>>()
        for (x in critical) {
            val y = f(x) ?: continue
            val kind = classifyStationaryPoint(firstDeriv, secondDerivNode, x)
            points.add(Triple(x, y, kind))
        }
        return ok(
            ExtremaResult(
                NodePrinter.print(n), points,
                listOf(
                    "Differentiate: f'(x) = ${NodePrinter.print(firstDeriv)}.",
                    "Stationary points satisfy f'(x) = 0 inside [${NodePrinter.format(from)}, ${NodePrinter.format(to)}].",
                    "Each is classified with f''(x); when that is zero, higher derivatives " +
                        "and the sign change of f'(x) are checked.",
                    if (points.isEmpty()) "No stationary point was found in this interval." else "Found ${points.size} stationary point(s).",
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
    ): String {
        val second = secondDerivNode?.let { DifferentiateNumeric.evaluateAt(it, "x", x) }
            ?: DifferentiateNumeric.secondDerivative(firstDeriv, "x", x)
        if (second == null) return "Stationary point (inconclusive)"
        if (abs(second) > 1e-9) {
            return if (second < 0) "Local maximum" else "Local minimum"
        }

        var derivative = secondDerivNode
        for (order in 3..10) {
            derivative = (derivative?.let { DifferentiationEngine.differentiate(it, "x") } as? CalcResult.Ok)
                ?.value ?: return "Stationary point (inconclusive)"
            val value = DifferentiateNumeric.evaluateAt(derivative, "x", x)
                ?: return "Stationary point (inconclusive)"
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
        val left = DifferentiateNumeric.evaluateAt(firstDeriv, "x", x - h)
        val right = DifferentiateNumeric.evaluateAt(firstDeriv, "x", x + h)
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