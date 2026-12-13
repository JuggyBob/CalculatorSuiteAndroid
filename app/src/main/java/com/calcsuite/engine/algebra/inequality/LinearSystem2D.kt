package com.calcsuite.engine.algebra.inequality

import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.Rat
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra
import com.calcsuite.core.formatNumber

import kotlin.math.abs

/** A point on the plane. */
data class PlanePoint(val x: Double, val y: Double) {
    override fun toString(): String = "(${formatNumber(x)}, ${formatNumber(y)})"
}

/**
 * One half-plane of a two-variable system.
 *
 * The inequality is `a·x + b·y + c` having the sign of [sign], where a
 * positive [sign] means the expression must be positive. The boundary is the
 * line `a·x + b·y + c = 0`.
 */
data class HalfPlane(
    val a: Rat,
    val b: Rat,
    val c: Rat,
    val sign: Int,
    val strict: Boolean,
    val original: String,
) {
    /** The value of the linear form at a point. */
    fun value(x: Double, y: Double): Double =
        a.toDouble() * x + b.toDouble() * y + c.toDouble()

    /** True when the point satisfies this half-plane. */
    fun satisfiedBy(x: Double, y: Double): Boolean {
        val v = value(x, y)
        return when {
            strict && sign > 0 -> v > 0
            strict && sign < 0 -> v < 0
            !strict && sign > 0 -> v >= 0
            else -> v <= 0
        }
    }

    /** The boundary line written the way a person would say it. */
    fun boundaryText(xName: String, yName: String): String {
        val terms = mutableListOf<String>()
        if (!a.isZero()) terms.add(term(a, xName))
        if (!b.isZero()) terms.add(term(b, yName))
        if (!c.isZero() || terms.isEmpty()) {
            val sign = if (c.signum() < 0) "−" else "+"
            terms.add("${if (terms.isEmpty()) "" else " $sign "}${c.abs().toString()}")
        }
        val body = terms.joinToString(" ").replace("+ -", "− ").replace("- ", "− ")
        return "$body = 0"
    }

    private fun term(value: Rat, name: String): String {
        val sign = if (value.signum() < 0) "−" else ""
        val magnitude = if (value == Rat.ONE) name else "${value.abs().toString()}·$name"
        return "$sign$magnitude"
    }
}

/**
 * Solves a system of linear inequalities in two variables.
 *
 * Each inequality is rewritten as a half-plane. Mathematical feasibility is
 * decided exactly by elimination, independently of the plotting viewport. The
 * returned polygon is only a clipped representation for drawing an unbounded
 * region; it is never used to decide whether the system has a solution.
 */
object LinearSystem2D {

    /** A linear form `a·x + b·y + c`. */
    private data class Linear(val a: Rat, val b: Rat, val c: Rat)

    /** `a·x + b·y <= c`, or `< c` when strict. */
    private data class Constraint(val a: Rat, val b: Rat, val c: Rat, val strict: Boolean)

    private data class Limit(val value: Rat, val strict: Boolean)

    fun solve(relation: Rel, variables: List<String>): InequalityResult {
        if (variables.size < 2) {
            return InequalityResult.Failed(
                "A two-variable system needs two variables, for example x and y",
                EngineErrorMessage(EngineErrorKeysAlgebra.INEQUALITY_TWO_VARS_NEED_TWO),
            )
        }
        val x = variables[0]
        val y = variables[1]
        // flatten() treats every relation as a condition that must hold. An
        // "or" would need the union of half-planes, not their intersection.
        if (containsOr(relation)) {
            return InequalityResult.Failed(
                "This mode cannot draw an \"or\" between inequalities. Solve each inequality separately.",
                EngineErrorMessage(EngineErrorKeysAlgebra.INEQUALITY_CANNOT_DRAW_OR),
            )
        }
        val parts = flatten(relation)
        if (parts.isEmpty()) return InequalityResult.Failed(
            "Enter at least one inequality",
            EngineErrorMessage(EngineErrorKeysAlgebra.INEQUALITY_ENTER_AT_LEAST_ONE),
        )

        val planes = mutableListOf<HalfPlane>()
        for (part in parts) {
            val difference = IExpr.Sub(part.lhs, part.rhs)
            val linear = toLinear(difference, x, y)
            if (linear == null) {
                return InequalityResult.Failed(
                    "This system can only be solved when every inequality is linear in $x and $y. " +
                        "A term such as $x^2 or $x·$y makes the feasible region curved, which this tool does not draw.",
                    EngineErrorMessage(EngineErrorKeysAlgebra.INEQUALITY_SYSTEM_NOT_LINEAR, listOf(x, y)),
                )
            }
            val sign = when (part.op) {
                CompareOp.GT, CompareOp.GE -> 1
                CompareOp.LT, CompareOp.LE -> -1
                CompareOp.EQ -> 0
            }
            if (sign == 0) {
                return InequalityResult.Failed(
                    "An equality in a two-variable system describes a line rather than a region, " +
                        "so there is no feasible area to shade.",
                    EngineErrorMessage(EngineErrorKeysAlgebra.INEQUALITY_EQUALITY_NO_REGION),
                )
            }
            planes.add(
                HalfPlane(
                    a = linear.a,
                    b = linear.b,
                    c = linear.c,
                    sign = sign,
                    strict = part.op.isStrict,
                    original = "${IExprPrinter.print(part.lhs)} ${part.op.symbol} ${IExprPrinter.print(part.rhs)}",
                ),
            )
        }

        val steps = mutableListOf<String>()
        steps.add("This is a system of ${planes.size} linear inequality${if (planes.size == 1) "" else "s"} in $x and $y.")

        for (plane in planes) {
            val form = linearText(plane, x, y)
            steps.add("Rewrite “${plane.original}” as $form.")
            steps.add("Its boundary is the line ${plane.boundaryText(x, y)}.")
            val test = testPoint(plane, 0.0, 0.0)
            steps.add(
                "Test the point (0, 0): the left side is ${formatNumber(test.first)}, which is " +
                    (if (test.second) "on the required side, so that side is shaded." else "not on the required side."),
            )
        }
        steps.add("Shade the required side of every boundary and keep the region where all of them overlap.")

        val constraints = planes.map { it.toConstraint() }
        val witness = feasiblePoint(constraints)
        val feasible = witness != null
        val unbounded = feasible && isUnbounded(constraints)
        val region = if (witness == null) emptyList() else feasibleRegion(planes, witness)
        if (!feasible) {
            steps.add("The shaded sides do not overlap anywhere, so the system has no solution.")
        } else {
            val vertices = region.joinToString(", ") { it.toString() }
            steps.add("The feasible region has the corner points $vertices.")
        }

        return InequalityResult.Plane(
            PlaneSystem(
                halfPlanes = planes,
                region = region,
                feasible = feasible,
                unbounded = unbounded,
                steps = steps,
                principle = "Each linear inequality is one side of a line, and the solution of the system is " +
                    "where all those sides overlap. Testing one point on each side of a line tells you which " +
                    "side to shade, and the overlapping region is the set of points that satisfy every " +
                    "inequality at once.",
                variableX = x,
                variableY = y,
            ),
        )
    }

    private fun flatten(relation: Rel): List<Rel.Simple> = when (relation) {
        is Rel.Simple -> listOf(relation)
        is Rel.And -> relation.parts.flatMap { flatten(it) }
        is Rel.Or -> relation.parts.flatMap { flatten(it) }
    }

    private fun containsOr(relation: Rel): Boolean = when (relation) {
        is Rel.Simple -> false
        is Rel.And -> relation.parts.any { containsOr(it) }
        is Rel.Or -> true
    }

    /** The linear form of an expression, or null when it is not linear in x and y. */
    private fun toLinear(expr: IExpr, x: String, y: String): Linear? {
        return when (expr) {
        is IExpr.Num -> Linear(Rat.ZERO, Rat.ZERO, expr.value)
        is IExpr.Var -> when (expr.name) {
            x -> Linear(Rat.ONE, Rat.ZERO, Rat.ZERO)
            y -> Linear(Rat.ZERO, Rat.ONE, Rat.ZERO)
            else -> null
        }
        is IExpr.Neg -> toLinear(expr.a, x, y)?.let { Linear(-it.a, -it.b, -it.c) }
        is IExpr.Add -> {
            val a = toLinear(expr.a, x, y) ?: return null
            val b = toLinear(expr.b, x, y) ?: return null
            Linear(a.a + b.a, a.b + b.b, a.c + b.c)
        }
        is IExpr.Sub -> {
            val a = toLinear(expr.a, x, y) ?: return null
            val b = toLinear(expr.b, x, y) ?: return null
            Linear(a.a - b.a, a.b - b.b, a.c - b.c)
        }
        is IExpr.Mul -> {
            val a = toLinear(expr.a, x, y) ?: return null
            val b = toLinear(expr.b, x, y) ?: return null
            // Linear times constant is linear; anything else is not.
            if (a.a.isZero() && a.b.isZero()) Linear(b.a * a.c, b.b * a.c, b.c * a.c)
            else if (b.a.isZero() && b.b.isZero()) Linear(a.a * b.c, a.b * b.c, a.c * b.c)
            else null
        }
        is IExpr.Div -> {
            val a = toLinear(expr.a, x, y) ?: return null
            val b = toLinear(expr.b, x, y) ?: return null
            if (!b.a.isZero() || !b.b.isZero()) return null
            if (b.c.isZero()) return null
            val factor = Rat.ONE / b.c
            Linear(a.a * factor, a.b * factor, a.c * factor)
        }
        is IExpr.Pow -> {
            val exponent = (expr.b as? IExpr.Num)?.value
            // 04-9: expr^0 is the constant 1 only where expr is defined.
            // A base with holes (1/(x-2), sqrt(x), ...) keeps them, so this
            // is not linear here and the caller reports it as such.
            if (exponent == Rat.ZERO) {
                return if (isDefinedEverywhere(expr.a, x, y)) Linear(Rat.ZERO, Rat.ZERO, Rat.ONE) else null
            }
            if (exponent != Rat.ONE) return null
            toLinear(expr.a, x, y)
        }
            is IExpr.Call -> null
        }
    }

    /**
     * True when [expr] is defined at every point of the plane (04-9).
     *
     * Division needs a denominator that is a nonzero constant, a power needs
     * a whole-number exponent of at least 0 over a defined base (matching
     * [NumericEval], where 0^0 is 1), and an absolute value inherits its
     * argument's domain. Anything else may be undefined somewhere.
     */
    private fun isDefinedEverywhere(expr: IExpr, x: String, y: String): Boolean = when (expr) {
        is IExpr.Num, is IExpr.Var -> true
        is IExpr.Neg -> isDefinedEverywhere(expr.a, x, y)
        is IExpr.Add -> isDefinedEverywhere(expr.a, x, y) && isDefinedEverywhere(expr.b, x, y)
        is IExpr.Sub -> isDefinedEverywhere(expr.a, x, y) && isDefinedEverywhere(expr.b, x, y)
        is IExpr.Mul -> isDefinedEverywhere(expr.a, x, y) && isDefinedEverywhere(expr.b, x, y)
        is IExpr.Div -> {
            if (!isDefinedEverywhere(expr.a, x, y) || !isDefinedEverywhere(expr.b, x, y)) {
                false
            } else {
                val denominator = toLinear(expr.b, x, y)
                denominator != null && denominator.a.isZero() && denominator.b.isZero() &&
                    !denominator.c.isZero()
            }
        }
        is IExpr.Pow -> {
            val exponent = (expr.b as? IExpr.Num)?.value?.toBigIntegerOrNull()
            exponent != null && exponent.signum() >= 0 && isDefinedEverywhere(expr.a, x, y)
        }
        is IExpr.Call -> expr.name == "abs" && expr.args.size == 1 &&
            isDefinedEverywhere(expr.args[0], x, y)
    }

    private fun linearText(plane: HalfPlane, x: String, y: String): String {
        val terms = mutableListOf<String>()
        if (!plane.a.isZero()) terms.add(signed(plane.a, x))
        if (!plane.b.isZero()) terms.add(signed(plane.b, y))
        if (!plane.c.isZero() || terms.isEmpty()) {
            terms.add((if (plane.c.signum() < 0) "− " else "+ ") + plane.c.abs().toString())
        }
        val body = terms.joinToString(" ").replace("+ -", "− ")
        val comparator = if (plane.sign > 0) {
            if (plane.strict) ">" else "≥"
        } else {
            if (plane.strict) "<" else "≤"
        }
        return "$body $comparator 0"
    }

    private fun signed(value: Rat, name: String): String {
        val sign = if (value.signum() < 0) "−" else ""
        val magnitude = if (value == Rat.ONE) name else "${value.abs().toString()}·$name"
        return "$sign$magnitude"
    }

    /** The value of the half-plane's form at a point, and whether the point is on the required side. */
    private fun testPoint(plane: HalfPlane, x: Double, y: Double): Pair<Double, Boolean> {
        val value = plane.value(x, y)
        val onSide = plane.satisfiedBy(x, y)
        return Pair(value, onSide)
    }

    private fun HalfPlane.toConstraint(): Constraint = if (sign > 0) {
        Constraint(-a, -b, c, strict)
    } else {
        Constraint(a, b, -c, strict)
    }

    /**
     * Exact Fourier–Motzkin elimination in two variables.
     *
     * It returns a rational witness whenever the half-planes overlap, including
     * for unbounded systems and for strict constraints. No viewport participates
     * in this decision.
     */
    private fun feasiblePoint(constraints: List<Constraint>): Pair<Rat, Rat>? {
        val inX = mutableListOf<Constraint>()
        for (constraint in constraints) {
            if (constraint.b.signum() == 0) {
                inX.add(Constraint(constraint.a, Rat.ZERO, constraint.c, constraint.strict))
            }
        }
        val lowers = constraints.filter { it.b.signum() < 0 }
        val uppers = constraints.filter { it.b.signum() > 0 }
        for (lower in lowers) {
            for (upper in uppers) {
                inX.add(
                    Constraint(
                        a = upper.b * lower.a - lower.b * upper.a,
                        b = Rat.ZERO,
                        c = upper.b * lower.c - lower.b * upper.c,
                        strict = lower.strict || upper.strict,
                    ),
                )
            }
        }
        val x = oneDimensionalPoint(inX) ?: return null
        val y = yAt(constraints, x) ?: return null
        return x to y
    }

    /** Finds a point satisfying one-dimensional constraints `a*x <= c` (or `< c`). */
    private fun oneDimensionalPoint(constraints: List<Constraint>): Rat? {
        var lower: Limit? = null
        var upper: Limit? = null
        for (constraint in constraints) {
            if (constraint.a.signum() == 0) {
                if (!constantSatisfied(constraint.c, constraint.strict)) return null
                continue
            }
            val bound = Limit(constraint.c / constraint.a, constraint.strict)
            if (constraint.a.signum() > 0) {
                upper = tighterUpper(upper, bound)
            } else {
                lower = tighterLower(lower, bound)
            }
        }
        return intervalPoint(lower, upper)
    }

    private fun yAt(constraints: List<Constraint>, x: Rat): Rat? {
        var lower: Limit? = null
        var upper: Limit? = null
        for (constraint in constraints) {
            if (constraint.b.signum() == 0) {
                val remainder = constraint.c - constraint.a * x
                if (!constantSatisfied(remainder, constraint.strict)) return null
            } else {
                val bound = Limit((constraint.c - constraint.a * x) / constraint.b, constraint.strict)
                if (constraint.b.signum() > 0) upper = tighterUpper(upper, bound)
                else lower = tighterLower(lower, bound)
            }
        }
        return intervalPoint(lower, upper)
    }

    private fun tighterLower(current: Limit?, candidate: Limit): Limit = when {
        current == null -> candidate
        candidate.value > current.value -> candidate
        candidate.value < current.value -> current
        candidate.strict && !current.strict -> candidate
        else -> current
    }

    private fun tighterUpper(current: Limit?, candidate: Limit): Limit = when {
        current == null -> candidate
        candidate.value < current.value -> candidate
        candidate.value > current.value -> current
        candidate.strict && !current.strict -> candidate
        else -> current
    }

    private fun intervalPoint(lower: Limit?, upper: Limit?): Rat? = when {
        lower != null && upper != null -> when {
            lower.value < upper.value -> (lower.value + upper.value) / Rat.of(2L)
            lower.value > upper.value -> null
            !lower.strict && !upper.strict -> lower.value
            else -> null
        }
        lower != null -> lower.value + Rat.ONE
        upper != null -> upper.value - Rat.ONE
        else -> Rat.ZERO
    }

    private fun constantSatisfied(c: Rat, strict: Boolean): Boolean =
        if (strict) c.signum() > 0 else c.signum() >= 0

    /** A nonzero recession direction exists iff one coordinate can be scaled to ±1. */
    private fun isUnbounded(constraints: List<Constraint>): Boolean {
        val homogeneous = constraints.map { Constraint(it.a, it.b, Rat.ZERO, false) }
        val normalizations = listOf(
            Constraint(Rat.of(-1L), Rat.ZERO, Rat.of(-1L), false),
            Constraint(Rat.ONE, Rat.ZERO, Rat.of(-1L), false),
            Constraint(Rat.ZERO, Rat.of(-1L), Rat.of(-1L), false),
            Constraint(Rat.ZERO, Rat.ONE, Rat.of(-1L), false),
        )
        return normalizations.any { feasiblePoint(homogeneous + it) != null }
    }

    /**
     * A plotting polygon for a system already proved feasible.
     *
     * The box is enlarged around an exact witness so a feasible half-plane such
     * as x > 100 cannot be mistaken for empty merely because it misses [-40,40]².
     */
    private fun feasibleRegion(planes: List<HalfPlane>, witness: Pair<Rat, Rat>): List<PlanePoint> {
        val witnessX = witness.first.toDouble()
        val witnessY = witness.second.toDouble()
        if (!witnessX.isFinite() || !witnessY.isFinite()) return emptyList()
        val bound = maxOf(40.0, abs(witnessX) + 40.0, abs(witnessY) + 40.0)
        var polygon = listOf(
            PlanePoint(-bound, -bound),
            PlanePoint(bound, -bound),
            PlanePoint(bound, bound),
            PlanePoint(-bound, bound),
        )
        for (plane in planes) {
            polygon = clip(polygon, plane) ?: return emptyList()
        }
        // Exact feasibility is authoritative. This fallback only protects the
        // plot representation from a floating-point clipping miss at the witness.
        return polygon.ifEmpty { listOf(PlanePoint(witnessX, witnessY)) }
    }

    /** Sutherland–Hodgman clipping of a polygon by one half-plane. */
    private fun clip(polygon: List<PlanePoint>, plane: HalfPlane): List<PlanePoint>? {
        if (polygon.isEmpty()) return emptyList()
        val out = mutableListOf<PlanePoint>()
        for (index in polygon.indices) {
            val current = polygon[index]
            val next = polygon[(index + 1) % polygon.size]
            val dCurrent = plane.value(current.x, current.y) * plane.sign
            val dNext = plane.value(next.x, next.y) * plane.sign
            if (dCurrent >= 0) out.add(current)
            if ((dCurrent >= 0) != (dNext >= 0)) {
                val t = dCurrent / (dCurrent - dNext)
                out.add(
                    PlanePoint(
                        current.x + (next.x - current.x) * t,
                        current.y + (next.y - current.y) * t,
                    ),
                )
            }
        }
        return out
    }
}
