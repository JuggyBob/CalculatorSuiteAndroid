package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.TOO_DEEP_MESSAGE
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The operation a multivariable calculation performs.
 */
enum class MultiOperation(val label: String) {
    PARTIAL("Partial derivative"),
    GRADIENT("Gradient"),
    DIRECTIONAL("Directional derivative"),
    JACOBIAN("Jacobian"),
    HESSIAN("Hessian"),
    DIVERGENCE("Divergence"),
    CURL("Curl"),
    LAPLACIAN("Laplacian"),
    CRITICAL("Critical points"),
    DOUBLE_INTEGRAL("Double integral"),
    TRIPLE_INTEGRAL("Triple integral"),
    LINE_INTEGRAL("Line integral"),
}

/**
 * The result of a multivariable calculation.
 *
 * The explanation is built from the working that was actually done, so the
 * steps, the numbers and the answer always agree.
 */
data class MultiResult(
    val operation: MultiOperation,
    /** The main answer, one entry per part. */
    val values: List<String>,
    /** The value of the whole expression at the evaluation point, when asked for. */
    val valueAtPoint: Double?,
    /** The explanation. */
    val explanation: Explanation,
    /** The classification of a critical point, when the operation found one. */
    val classifications: List<PointClassification> = emptyList(),
    /** The points that were found, for the graph. */
    val points: List<DoubleArray> = emptyList(),
    /** The gradient vectors, for the graph. */
    val vectors: List<DoubleArray> = emptyList(),
)

/** How a critical point was classified. */
enum class PointClass(val label: String) {
    MINIMUM("Local minimum"),
    MAXIMUM("Local maximum"),
    SADDLE("Saddle point"),
    INCONCLUSIVE("Inconclusive"),
    DEGENERATE("Degenerate critical point"),
}

/** One critical point and its classification. */
data class PointClassification(
    /** The point, one entry per variable. */
    val point: DoubleArray,
    /** The value of the function there. */
    val value: Double,
    /** The class of the point. */
    val classification: PointClass,
    /** The Hessian at the point, row by row. */
    val hessian: List<DoubleArray>,
    /** Why the point was classified that way. */
    val reason: String,
)

/**
 * Multivariable calculus on the existing expression engine.
 *
 * The engine works on the same trees the ordinary calculus uses, so a
 * function of two or three variables is read, differentiated, integrated and
 * evaluated exactly as a function of one variable is. The partial derivatives
 * come from the engine's own differentiation, which holds the other variables
 * still, and the integrals reuse the adaptive Simpson routine.
 */
object MultivariableEngine {

    /** Evaluations shared by every nested integral in one request. */
    const val MAX_INTEGRAL_EVALUATIONS = 100_000

    /**
     * The largest repeated symbolic differentiation the tool supports.
     * Each order differentiates and simplifies the whole tree again, so the
     * supported range is deliberately small.
     */
    const val MAX_PARTIAL_ORDER = 12

    /** Refinement depths: nested integrals get less depth than a single one. */
    const val MAX_INTEGRATION_DEPTH = 18
    const val NESTED_INTEGRATION_DEPTH = 12
    const val INNERMOST_INTEGRATION_DEPTH = 10

    private const val BUDGET_MESSAGE =
        "The integral needs too many evaluations; try a smoother function or smaller bounds"

    /** Raised when a nested integral has spent the shared evaluation budget. */
    private class BudgetExceeded : RuntimeException(
        "The integral needs too many evaluations; try a smoother function or smaller bounds",
    )

    /** One counter for all the nested Simpson rules of a single request. */
    private class Budget(var remaining: Int) {
        fun spend() {
            if (remaining <= 0) throw BudgetExceeded()
            remaining--
        }
    }

    // ------------------------------------------------------------ derivatives

    /**
     * The partial derivative of a function with respect to one variable.
     */
    fun partialDerivative(
        function: Node,
        variable: String,
        order: Int = 1,
        checkCancelled: () -> Unit = {},
    ): CalcResult<Node> {
        if (order < 1) {
            return err(ErrorKind.InvalidInput, "The partial derivative order must be at least 1.")
        }
        if (order > MAX_PARTIAL_ORDER) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Choose an order between 1 and $MAX_PARTIAL_ORDER.",
                EngineErrorKeysCalculus.TAYLOR_ORDER_OUT_OF_RANGE,
            )
        }
        var current = function
        repeat(order) {
            checkCancelled()
            val next = DifferentiationEngine.differentiate(current, variable)
            if (next is CalcResult.Err) return next
            current = (next as CalcResult.Ok).value
        }
        return CalcResult.Ok(current)
    }

    /**
     * The partial derivative with respect to two variables, one after the
     * other — a mixed partial derivative.
     */
    fun mixedPartial(
        function: Node,
        first: String,
        second: String,
    ): CalcResult<Node> {
        val step = DifferentiationEngine.differentiate(function, first)
        if (step is CalcResult.Err) return step
        val second2 = DifferentiationEngine.differentiate((step as CalcResult.Ok).value, second)
        if (second2 is CalcResult.Err) return second2
        return CalcResult.Ok((second2 as CalcResult.Ok).value)
    }

    /**
     * The gradient: the vector of the first partial derivatives.
     */
    fun gradient(function: Node, variables: List<String>): CalcResult<List<Node>> {
        val out = mutableListOf<Node>()
        for (v in variables) {
            val derivative = DifferentiationEngine.differentiate(function, v)
            if (derivative is CalcResult.Err) return derivative
            out.add((derivative as CalcResult.Ok).value)
        }
        return CalcResult.Ok(out)
    }

    /**
     * The Hessian: the matrix of the second partial derivatives.
     */
    fun hessian(function: Node, variables: List<String>): CalcResult<List<List<Node>>> {
        val out = mutableListOf<List<Node>>()
        for (row in variables) {
            val line = mutableListOf<Node>()
            for (col in variables) {
                val derivative = mixedPartial(function, row, col)
                if (derivative is CalcResult.Err) return derivative
                line.add((derivative as CalcResult.Ok).value)
            }
            out.add(line)
        }
        return CalcResult.Ok(out)
    }

    /**
     * The Jacobian of a vector-valued function.
     *
     * The matrix has one row per component of the function and one column
     * per variable.
     */
    fun jacobian(
        components: List<Node>,
        variables: List<String>,
    ): CalcResult<List<List<Node>>> {
        val out = mutableListOf<List<Node>>()
        for (component in components) {
            val line = mutableListOf<Node>()
            for (v in variables) {
                val derivative = DifferentiationEngine.differentiate(component, v)
                if (derivative is CalcResult.Err) return derivative
                line.add((derivative as CalcResult.Ok).value)
            }
            out.add(line)
        }
        return CalcResult.Ok(out)
    }

    /**
     * The divergence of a vector field: the sum of the diagonal partial
     * derivatives.
     */
    fun divergence(field: List<Node>, variables: List<String>): CalcResult<Node> {
        if (field.size != variables.size) {
            return errLocalized(ErrorKind.InvalidInput,
                "A vector field in ${variables.size} dimensions needs " +
                    "${variables.size} components, but ${field.size} were given.",
                EngineErrorKeysCalculus.MULTI_FIELD_COMPONENT_MISMATCH,
                variables.size.toString(), variables.size.toString(), field.size.toString(),
            )
        }
        var sum: Node = Node.Num(0.0)
        for (i in field.indices) {
            val derivative = DifferentiationEngine.differentiate(field[i], variables[i])
            if (derivative is CalcResult.Err) return derivative
            sum = Node.Add(sum, (derivative as CalcResult.Ok).value)
        }
        return CalcResult.Ok(sum)
    }

    /**
     * The curl of a vector field in three dimensions.
     */
    fun curl(field: List<Node>, variables: List<String>): CalcResult<List<Node>> {
        if (field.size != 3 || variables.size != 3) {
            return errLocalized(ErrorKind.InvalidInput, "The curl is defined for a vector field in three dimensions.",
                EngineErrorKeysCalculus.MULTI_CURL_NEEDS_THREE_DIMS,
            )
        }
        val (p, q, r) = Triple(field[0], field[1], field[2])
        val (x, y, z) = Triple(variables[0], variables[1], variables[2])
        // ∇×F = (∂F₃/∂y − ∂F₂/∂z,  ∂F₁/∂z − ∂F₃/∂x,  ∂F₂/∂x − ∂F₁/∂y)
        val dqz = DifferentiationEngine.differentiate(q, z)
        val dry = DifferentiationEngine.differentiate(r, y)
        val dpz = DifferentiationEngine.differentiate(p, z)
        val drx = DifferentiationEngine.differentiate(r, x)
        val dqx = DifferentiationEngine.differentiate(q, x)
        val dpy = DifferentiationEngine.differentiate(p, y)
        val results = listOf(dqz, dry, dpz, drx, dqx, dpy)
        if (results.any { it is CalcResult.Err }) {
            return errLocalized(ErrorKind.InvalidInput, "One of the derivatives could not be formed.",
                EngineErrorKeysCalculus.MULTI_DERIVATIVE_FAILED,
            )
        }
        val dqzValue = (results[0] as CalcResult.Ok).value
        val dryValue = (results[1] as CalcResult.Ok).value
        val dpzValue = (results[2] as CalcResult.Ok).value
        val drxValue = (results[3] as CalcResult.Ok).value
        val dqxValue = (results[4] as CalcResult.Ok).value
        val dpyValue = (results[5] as CalcResult.Ok).value
        return CalcResult.Ok(
            listOf(
                Node.Sub(dryValue, dqzValue),
                Node.Sub(dpzValue, drxValue),
                Node.Sub(dqxValue, dpyValue),
            ),
        )
    }

    /**
     * The Laplacian: the sum of the second partial derivatives.
     */
    fun laplacian(function: Node, variables: List<String>): CalcResult<Node> {
        var sum: Node = Node.Num(0.0)
        for (v in variables) {
            val second = partialDerivative(function, v, 2)
            if (second is CalcResult.Err) return second
            sum = Node.Add(sum, (second as CalcResult.Ok).value)
        }
        return CalcResult.Ok(sum)
    }

    // -------------------------------------------------------------- numerics

    /** The value of a tree at a point. */
    fun evaluate(node: Node, variables: List<String>, point: DoubleArray): Double? {
        if (variables.size != point.size) return null
        val environment = mutableMapOf<String, Double>()
        for (i in variables.indices) environment[variables[i].lowercase()] = point[i]
        return Evaluator.eval(node, environment).valueOrNull()
    }

    /**
     * The directional derivative at a point.
     *
     * The direction is normalised first when the caller asks for it, which is
     * the convention that makes the result the rate of change per unit
     * distance.
     */
    fun directionalDerivative(
        gradient: List<Node>,
        variables: List<String>,
        point: DoubleArray,
        direction: DoubleArray,
        normalise: Boolean,
    ): CalcResult<Double> {
        if (direction.size != variables.size) {
            return errLocalized(ErrorKind.InvalidInput, "The direction must have one entry for each variable.",
                EngineErrorKeysCalculus.MULTI_DIRECTION_SIZE,
            )
        }
        var v = direction.copyOf()
        if (normalise) {
            val length = sqrt(v.sumOf { it * it })
            if (length < 1e-12) {
                return errLocalized(ErrorKind.InvalidInput, "The direction vector has no direction, because it is the zero vector.",
                    EngineErrorKeysCalculus.MULTI_DIRECTION_ZERO,
                )
            }
            for (i in v.indices) v[i] /= length
        }
        var total = 0.0
        val terms = mutableListOf<String>()
        for (i in gradient.indices) {
            val value = evaluate(gradient[i], variables, point) ?: return errLocalized(ErrorKind.Domain, "The gradient could not be evaluated at that point.",
                EngineErrorKeysCalculus.MULTI_GRADIENT_EVAL_FAILED,
            )
            total += value * v[i]
            terms.add("${formatReal(value)}·${formatReal(v[i])}")
        }
        return CalcResult.Ok(total)
    }

    /**
     * The critical points of a function of two variables, and how each one is
     * classified.
     *
     * The points are found by scanning a grid for where the gradient changes
     * sign, and then refined with Newton's method on the gradient system.
     * The classification comes from the Hessian; when the Hessian test is
     * inconclusive the point is reported as inconclusive rather than being
     * given a class it does not have.
     */
    fun criticalPoints(
        function: Node,
        variables: List<String>,
        box: List<DoubleArray>,
        samples: Int = 41,
    ): CalcResult<List<PointClassification>> {
        if (variables.size != 2) {
            return errLocalized(ErrorKind.InvalidInput, "The critical point search works for a function of two variables.",
                EngineErrorKeysCalculus.MULTI_CRITICAL_NEEDS_TWO_VARS,
            )
        }
        if (box.size != 2 || box.any { it.size != 2 || !it[0].isFinite() || !it[1].isFinite() || it[0] > it[1] } || samples < 2) {
            return err(ErrorKind.InvalidInput, "Give two finite, increasing bound pairs and at least two samples per axis.")
        }
        val gradient = gradient(function, variables)
        if (gradient is CalcResult.Err) return gradient
        val components = (gradient as CalcResult.Ok).value
        val hessianNodes = hessian(function, variables)
        if (hessianNodes is CalcResult.Err) return hessianNodes
        val hessianMatrix = (hessianNodes as CalcResult.Ok).value

        val xRange = box[0]
        val yRange = box[1]
        val stepX = (xRange[1] - xRange[0]) / (samples - 1)
        val stepY = (yRange[1] - yRange[0]) / (samples - 1)

        val candidates = mutableListOf<DoubleArray>()
        for (i in 0 until samples) {
            for (j in 0 until samples) {
                val x = xRange[0] + stepX * i
                val y = yRange[0] + stepY * j
                val gx = evaluate(components[0], variables, doubleArrayOf(x, y))
                val gy = evaluate(components[1], variables, doubleArrayOf(x, y))
                if (gx == null || gy == null) continue
                if (abs(gx) < 1e-9 && abs(gy) < 1e-9) {
                    candidates.add(doubleArrayOf(x, y))
                    continue
                }
                // Look for a sign change in both components between this
                // point and one of its eight neighbours. The neighbours along
                // the axes matter as much as the diagonal ones, because a
                // critical point often has the gradient changing sign in only
                // one direction.
                for (di in -1..1) {
                    for (dj in -1..1) {
                        if (di == 0 && dj == 0) continue
                        val nx = x + di * stepX
                        val ny = y + dj * stepY
                        if (nx < xRange[0] || nx > xRange[1]) continue
                        if (ny < yRange[0] || ny > yRange[1]) continue
                        val ngx = evaluate(components[0], variables, doubleArrayOf(nx, ny))
                        val ngy = evaluate(components[1], variables, doubleArrayOf(nx, ny))
                        if (ngx == null || ngy == null) continue
                        if (gx * ngx <= 0 && gy * ngy <= 0) {
                            candidates.add(doubleArrayOf(x, y))
                        }
                    }
                }
            }
        }

        val refined = mutableListOf<DoubleArray>()
        for (candidate in candidates) {
            val point = newtonRefine(components, hessianMatrix, variables, candidate, box) ?: continue
            val duplicate = refined.any { existing ->
                abs(existing[0] - point[0]) < 1e-4 && abs(existing[1] - point[1]) < 1e-4
            }
            if (!duplicate) refined.add(point)
        }

        val out = refined.mapNotNull { point ->
            val value = evaluate(function, variables, point) ?: return@mapNotNull null
            val hessianAt = ArrayList<DoubleArray>(hessianMatrix.size)
            for (row in hessianMatrix) {
                val values = DoubleArray(row.size)
                for (c in row.indices) {
                    values[c] = evaluate(row[c], variables, point) ?: return@mapNotNull null
                }
                hessianAt.add(values)
            }
            val classification = classify(hessianAt)
            PointClassification(
                point = point,
                value = value,
                classification = classification.first,
                hessian = hessianAt,
                reason = classification.second,
            )
        }
        return CalcResult.Ok(out)
    }

    /**
     * Newton's method on the gradient system, constrained to the search box.
     * A candidate is returned only when it is inside the box and its gradient
     * residual is small; failed or out-of-box refinements are discarded.
     */
    private fun newtonRefine(
        gradient: List<Node>,
        hessian: List<List<Node>>,
        variables: List<String>,
        start: DoubleArray,
        box: List<DoubleArray>,
    ): DoubleArray? {
        var point = start.copyOf()
        fun gradientAt(at: DoubleArray): DoubleArray? {
            val values = DoubleArray(gradient.size)
            for (i in gradient.indices) {
                values[i] = evaluate(gradient[i], variables, at) ?: return null
            }
            return values.takeIf { g -> g.all { it.isFinite() } }
        }
        fun inside(at: DoubleArray): Boolean = at.indices.all { i ->
            at[i].isFinite() && at[i] >= box[i][0] - 1e-12 && at[i] <= box[i][1] + 1e-12
        }

        repeat(24) {
            if (!inside(point)) return null
            val g = gradientAt(point) ?: return null
            val residual = hypot(g[0], g[1])
            if (residual <= 1e-9) return point

            val h = Array(2) { DoubleArray(2) }
            for (r in 0..1) {
                for (c in 0..1) {
                    h[r][c] = evaluate(hessian[r][c], variables, point) ?: return null
                }
            }
            val determinant = h[0][0] * h[1][1] - h[0][1] * h[1][0]
            val determinantScale = maxOf(1.0, abs(h[0][0] * h[1][1]), abs(h[0][1] * h[1][0]))
            if (!determinant.isFinite() || abs(determinant) <= 1e-14 * determinantScale) return null
            // 08-16: the second component of H^-1 g uses h[1][0], not h[0][1].
            val dx = (-g[0] * h[1][1] + g[1] * h[0][1]) / determinant
            val dy = (-h[0][0] * g[1] + h[1][0] * g[0]) / determinant
            if (!dx.isFinite() || !dy.isFinite()) return null

            // Trust-region cap followed by backtracking. A Newton proposal is
            // accepted only if it stays in the box and reduces the residual.
            val stepLength = hypot(dx, dy)
            val trustRadius = maxOf(1.0, box[0][1] - box[0][0], box[1][1] - box[1][0])
            val factor = if (stepLength > trustRadius) trustRadius / stepLength else 1.0
            var accepted = false
            var alpha = factor
            repeat(24) {
                val trial = doubleArrayOf(point[0] + alpha * dx, point[1] + alpha * dy)
                if (inside(trial)) {
                    val trialGradient = gradientAt(trial)
                    if (trialGradient != null && hypot(trialGradient[0], trialGradient[1]) < residual) {
                        point = trial
                        accepted = true
                        return@repeat
                    }
                }
                alpha *= 0.5
            }
            if (!accepted) return null
        }
        return point.takeIf { inside(it) }?.let { candidate ->
            gradientAt(candidate)?.takeIf { hypot(it[0], it[1]) <= 1e-7 }?.let { candidate }
        }
    }

    /**
     * The classification of a critical point from its Hessian.
     *
     * The second-derivative test: a positive definite Hessian gives a local
     * minimum, a negative definite one a local maximum, and an indefinite one
     * a saddle point. When the determinant is zero the test says nothing,
     * and that is what is reported.
     */
    fun classify(hessian: List<DoubleArray>): Pair<PointClass, String> {
        val a = hessian[0][0]
        // 08-16: the determinant uses both off-diagonal entries, exactly
        // as determinantOf does. Squaring h[0][1] assumed a symmetry the
        // two differentiation orders do not guarantee at singular points.
        val b = hessian[0][1]
        val d = hessian[1][0]
        val c = hessian[1][1]
        val determinant = a * c - b * d
        val trace = a + c
        if (abs(determinant) < 1e-10) {
            return PointClass.INCONCLUSIVE to
                "The determinant of the Hessian is zero, so the second-derivative test " +
                "says nothing about this point. A higher-order test would be needed."
        }
        if (determinant < 0) {
            return PointClass.SADDLE to
                "The determinant of the Hessian is negative, so the Hessian is indefinite " +
                "and the point is a saddle point."
        }
        if (trace > 0) {
            return PointClass.MINIMUM to
                "The determinant is positive and the trace is positive, so the Hessian is " +
                "positive definite and the point is a local minimum."
        }
        return PointClass.MAXIMUM to
            "The determinant is positive and the trace is negative, so the Hessian is " +
            "negative definite and the point is a local maximum."
    }

    // ------------------------------------------------------------ integration

    /**
     * A double integral over a rectangle, by nested adaptive Simpson.
     *
     * The inner integral is done for each value of the outer variable, and the
     * outer one is then integrated in the same way.
     */
    fun doubleIntegral(
        function: Node,
        variables: List<String>,
        bounds: List<DoubleArray>,
    ): CalcResult<Double> = try {
        doubleIntegralImpl(function, variables, bounds, Budget(MAX_INTEGRAL_EVALUATIONS))
    } catch (e: BudgetExceeded) {
        errLocalized(ErrorKind.InvalidInput, BUDGET_MESSAGE, EngineErrorKeysCalculus.MULTI_INTEGRAL_BUDGET)
    } catch (e: StackOverflowError) {
        errLocalized(ErrorKind.Overflow, TOO_DEEP_MESSAGE, EngineErrorKeysCalculus.GUARD_NESTED_TOO_DEEP)
    }

    private fun doubleIntegralImpl(
        function: Node,
        variables: List<String>,
        bounds: List<DoubleArray>,
        budget: Budget,
    ): CalcResult<Double> {
        if (variables.size != 2 || bounds.size != 2) {
            return errLocalized(ErrorKind.InvalidInput, "A double integral needs two variables and two pairs of bounds.",
                EngineErrorKeysCalculus.MULTI_DOUBLE_INTEGRAL_BOUNDS,
            )
        }
        val x = variables[0]
        val y = variables[1]
        val outer = adaptiveSimpson(
            { point -> innerIntegral(function, x, y, bounds[1], point, budget) },
            bounds[0][0], bounds[0][1], MAX_INTEGRATION_DEPTH, budget,
        )
        if (outer == null) {
            return errLocalized(ErrorKind.Domain,
                "The integral could not be evaluated on the whole region; the function " +
                    "may be undefined somewhere inside it.",
                EngineErrorKeysCalculus.MULTI_DOUBLE_INTEGRAL_REGION,
            )
        }
        return CalcResult.Ok(outer)
    }

    /** The inner integral, for each value of the outer variable. */
    private fun innerIntegral(
        function: Node,
        x: String,
        y: String,
        yBounds: DoubleArray,
        at: Double,
        budget: Budget,
    ): Double? {
        val withX = substitute(function, x, Node.Num(at))
        return adaptiveSimpson(
            { yPoint -> Evaluator.eval(withX, mapOf(y to yPoint)).valueOrNull() },
            yBounds[0], yBounds[1], NESTED_INTEGRATION_DEPTH, budget,
        )
    }

    /**
     * An adaptive Simpson rule for a function of one variable.
     *
     * The engine's own routine works on a tree, which is enough for a single
     * integral. A multiple integral has to integrate a value that is itself
     * the result of an integral, so the rule is repeated here with a
     * function. Every level drawn from one request draws from the same
     * [Budget], so a hostile nested integrand cannot grow without limit.
     */
    fun adaptiveSimpson(
        f: (Double) -> Double?,
        lo: Double,
        hi: Double,
        depth: Int = MAX_INTEGRATION_DEPTH,
    ): Double? = try {
        adaptiveSimpson(f, lo, hi, depth.coerceIn(0, MAX_INTEGRATION_DEPTH), Budget(MAX_INTEGRAL_EVALUATIONS))
    } catch (e: BudgetExceeded) {
        null
    } catch (e: StackOverflowError) {
        null
    }

    private fun adaptiveSimpson(f: (Double) -> Double?, lo: Double, hi: Double, depth: Int, budget: Budget): Double? {
        if (hi < lo) {
            val forward = adaptiveSimpson(f, hi, lo, depth, budget)
            return forward?.let { -it }
        }
        if (hi == lo) {
            budget.spend()
            return f(lo)
        }
        val whole = simpson(f, lo, hi, budget) ?: return null
        return refine(f, lo, hi, whole, depth, budget)
    }

    private fun refine(
        f: (Double) -> Double?,
        lo: Double,
        hi: Double,
        whole: Double,
        depth: Int,
        budget: Budget,
    ): Double? {
        val middle = (lo + hi) / 2
        val left = simpson(f, lo, middle, budget) ?: return null
        val right = simpson(f, middle, hi, budget) ?: return null
        if (!left.isFinite() || !right.isFinite()) return null
        val difference = left + right - whole
        if (depth <= 0 || abs(difference) < 1e-12) {
            val estimate = left + right + difference / 15
            return if (estimate.isFinite()) estimate else null
        }
        val refinedLeft = refine(f, lo, middle, left, depth - 1, budget) ?: return null
        val refinedRight = refine(f, middle, hi, right, depth - 1, budget) ?: return null
        return refinedLeft + refinedRight
    }

    private fun simpson(f: (Double) -> Double?, lo: Double, hi: Double, budget: Budget): Double? {
        budget.spend()
        val a = f(lo) ?: return null
        budget.spend()
        val b = f((lo + hi) / 2) ?: return null
        budget.spend()
        val c = f(hi) ?: return null
        return (hi - lo) / 6 * (a + 4 * b + c)
    }

    /**
     * A triple integral over a box, by nested adaptive Simpson.
     */
    fun tripleIntegral(
        function: Node,
        variables: List<String>,
        bounds: List<DoubleArray>,
    ): CalcResult<Double> = try {
        tripleIntegralImpl(function, variables, bounds, Budget(MAX_INTEGRAL_EVALUATIONS))
    } catch (e: BudgetExceeded) {
        errLocalized(ErrorKind.InvalidInput, BUDGET_MESSAGE, EngineErrorKeysCalculus.MULTI_INTEGRAL_BUDGET)
    } catch (e: StackOverflowError) {
        errLocalized(ErrorKind.Overflow, TOO_DEEP_MESSAGE, EngineErrorKeysCalculus.GUARD_NESTED_TOO_DEEP)
    }

    private fun tripleIntegralImpl(
        function: Node,
        variables: List<String>,
        bounds: List<DoubleArray>,
        budget: Budget,
    ): CalcResult<Double> {
        if (variables.size != 3 || bounds.size != 3) {
            return errLocalized(ErrorKind.InvalidInput, "A triple integral needs three variables and three pairs of bounds.",
                EngineErrorKeysCalculus.MULTI_TRIPLE_INTEGRAL_BOUNDS,
            )
        }
        val (x, y, z) = Triple(variables[0], variables[1], variables[2])
        val outer = adaptiveSimpson(
            { point ->
                val withX = substitute(function, x, Node.Num(point))
                adaptiveSimpson(
                    { yPoint ->
                        val withY = substitute(withX, y, Node.Num(yPoint))
                        adaptiveSimpson(
                            { zPoint ->
                                val withZ = substitute(withY, z, Node.Num(zPoint))
                                Evaluator.eval(withZ, emptyMap()).valueOrNull()
                            },
                            bounds[2][0], bounds[2][1], INNERMOST_INTEGRATION_DEPTH, budget,
                        )
                    },
                    bounds[1][0], bounds[1][1], NESTED_INTEGRATION_DEPTH, budget,
                )
            },
            bounds[0][0], bounds[0][1], MAX_INTEGRATION_DEPTH, budget,
        )
        if (outer == null) {
            return errLocalized(ErrorKind.Domain, "The integral could not be evaluated on the whole box.",
                EngineErrorKeysCalculus.MULTI_TRIPLE_INTEGRAL_BOX,
            )
        }
        return CalcResult.Ok(outer)
    }

    /**
     * A line integral of a scalar function along a curve, `∫ f·ds`.
     *
     * The curve is given parametrically, and the arc length element is
     * `√(x′(t)² + y′(t)²)·dt`.
     */
    fun lineIntegral(
        function: Node,
        variables: List<String>,
        curve: List<Node>,
        from: Double,
        to: Double,
    ): CalcResult<Double> = try {
        lineIntegralImpl(function, variables, curve, from, to)
    } catch (e: BudgetExceeded) {
        errLocalized(ErrorKind.InvalidInput, BUDGET_MESSAGE, EngineErrorKeysCalculus.MULTI_INTEGRAL_BUDGET)
    } catch (e: StackOverflowError) {
        errLocalized(ErrorKind.Overflow, TOO_DEEP_MESSAGE, EngineErrorKeysCalculus.GUARD_NESTED_TOO_DEEP)
    }

    private fun lineIntegralImpl(
        function: Node,
        variables: List<String>,
        curve: List<Node>,
        from: Double,
        to: Double,
    ): CalcResult<Double> {
        if (variables.size != 2 || curve.size != 2) {
            return errLocalized(ErrorKind.InvalidInput, "A line integral needs two variables and a curve given by two functions.",
                EngineErrorKeysCalculus.MULTI_LINE_INTEGRAL_CURVE,
            )
        }
        val t = "t"
        val dx = DifferentiationEngine.differentiate(curve[0], t)
        val dy = DifferentiationEngine.differentiate(curve[1], t)
        if (dx is CalcResult.Err || dy is CalcResult.Err) {
            return errLocalized(ErrorKind.InvalidInput, "The curve could not be differentiated.",
                EngineErrorKeysCalculus.MULTI_LINE_CURVE_DIFF_FAILED,
            )
        }
        val speed = Node.Fun(
            "sqrt",
            listOf(
                Node.Add(
                    Node.Pow((dx as CalcResult.Ok).value, Node.Num(2.0)),
                    Node.Pow((dy as CalcResult.Ok).value, Node.Num(2.0)),
                ),
            ),
        )
        val pulledBack = substitute(substitute(function, variables[0], curve[0]), variables[1], curve[1])
        val integrand = Node.Mul(pulledBack, speed)
        val value = adaptiveSimpson(
            { at -> Evaluator.eval(integrand, mapOf(t to at)).valueOrNull() },
            from, to, MAX_INTEGRATION_DEPTH, Budget(MAX_INTEGRAL_EVALUATIONS),
        )
        if (value == null) {
            return errLocalized(ErrorKind.Domain, "The integral could not be evaluated along the whole curve.",
                EngineErrorKeysCalculus.MULTI_LINE_INTEGRAL_CURVE_EVAL,
            )
        }
        return CalcResult.Ok(value)
    }

    /**
     * Replaces a variable by an expression.
     */
    fun substitute(node: Node, variable: String, replacement: Node): Node = when (node) {
        is Node.Var ->
            if (node.name.equals(variable, ignoreCase = true)) replacement else node
        is Node.Num -> node
        is Node.Const -> node
        is Node.Neg -> Node.Neg(substitute(node.a, variable, replacement))
        is Node.Add -> Node.Add(
            substitute(node.a, variable, replacement),
            substitute(node.b, variable, replacement),
        )
        is Node.Sub -> Node.Sub(
            substitute(node.a, variable, replacement),
            substitute(node.b, variable, replacement),
        )
        is Node.Mul -> Node.Mul(
            substitute(node.a, variable, replacement),
            substitute(node.b, variable, replacement),
        )
        is Node.Div -> Node.Div(
            substitute(node.a, variable, replacement),
            substitute(node.b, variable, replacement),
        )
        is Node.Pow -> Node.Pow(
            substitute(node.a, variable, replacement),
            substitute(node.b, variable, replacement),
        )
        is Node.Fun -> Node.Fun(node.name, node.args.map { substitute(it, variable, replacement) })
    }

    /** Parses an expression. */
    fun parse(text: String): CalcResult<Node> = CalculusParser.parse(text)

    /**
     * Parses an expression when the variables are known.
     *
     * The multiplication signs between adjacent variables are put in first, so
     * that `3xy` is read as `3·x·y` rather than as three times a variable
     * called `xy`.
     */
    fun parse(text: String, variables: List<String>): CalcResult<Node> =
        CalculusParser.parse(insertImplicitProducts(text, variables))

    /**
     * Puts in the multiplication signs the expression parser cannot see.
     *
     * The parser reads a run of letters as one name, so `3xy` would be read as
     * three times a variable called `xy` rather than as `3·x·y`. When the
     * variables are known, the text can be prepared: wherever two of them sit
     * next to each other, a multiplication sign goes between them.
     */
    fun insertImplicitProducts(text: String, variables: List<String>): String {
        if (variables.isEmpty()) return text
        val names = variables
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }
        if (names.isEmpty()) return text
        val out = StringBuilder()
        var index = 0
        // True when the last thing copied was a whole variable name, in which
        // case the next name starts a new factor rather than continuing a word.
        var previousWasName = false
        while (index < text.length) {
            val name = names.firstOrNull { candidate ->
                text.startsWith(candidate, index) &&
                    (previousWasName || !isInsideAWord(text, index))
            }
            if (name == null) {
                out.append(text[index])
                index++
                previousWasName = false
                continue
            }
            val previous = out.lastOrNull()
            if (previous != null && (previous.isLetterOrDigit() || previous == '_')) {
                out.append('*')
            }
            out.append(name)
            index += name.length
            previousWasName = true
        }
        return out.toString()
    }

    /**
     * True when the position is inside a longer word, so it is not a name.
     *
     * A letter before the position means it is inside a word; a digit does
     * not, because a digit is a number and the letter after it starts a new
     * factor.
     */
    private fun isInsideAWord(text: String, index: Int): Boolean {
        if (index == 0) return false
        val previous = text[index - 1]
        return previous.isLetter() || previous == '_'
    }

    /** The printed form of a tree. */
    fun render(node: Node): String = NodePrinter.print(node)
}
