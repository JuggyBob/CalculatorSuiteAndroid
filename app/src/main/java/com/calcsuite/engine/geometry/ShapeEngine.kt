package com.calcsuite.engine.geometry

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKey
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import com.calcsuite.ui.i18n.EngineErrorKeysGeometry
import java.math.BigDecimal
import java.math.MathContext

/**
 * Plane-shape engine: typed inputs in, fully labelled results out.
 *
 * ## Label conventions used by [ShapeResult]
 * - The literal word `unit` in a label is a placeholder for the length unit the
 *   screen collects (e.g. `cm`); the UI replaces it, so `Perimeter (unit)`
 *   becomes `Perimeter (cm)`.
 * - `(°)` marks degree values, `(count)` marks dimensionless counts.
 * - `primary` is the shape's area in squared units.
 *
 * Irrational quantities (π, square roots) are computed with
 * [GeometryMath] at [com.calcsuite.core.Num.EVAL_CONTEXT] precision; the
 * engines note where a value is inherently an approximation.
 */
enum class ShapeKind {
    SQUARE, RECTANGLE, TRIANGLE, EQUILATERAL_TRIANGLE, PARALLELOGRAM,
    RHOMBUS, TRAPEZOID, CIRCLE, SEMICIRCLE, ELLIPSE, REGULAR_POLYGON,
}

/** How a triangle is specified. */
enum class TriangleMode { BASE_HEIGHT, THREE_SIDES, TWO_SIDES_INCLUDED_ANGLE }

/** How a circle is specified. */
enum class CircleMode { RADIUS, DIAMETER, CIRCUMFERENCE }

/** How a rhombus is specified. */
enum class RhombusMode { DIAGONALS, SIDE_ANGLE }

/** How a regular polygon is specified. */
enum class PolygonMode { SIDE, CIRCUMRADIUS }

/** One typed input of a shape. `id` keys the screen's input map. */
data class ShapeField(val id: String, val label: String, val optional: Boolean = false)

/** Result of a shape calculation. See the file KDoc for label conventions. */
data class ShapeResult(
    /** Area in squared units, when the inputs determine it. */
    val primary: BigDecimal? = null,
    /** Labelled secondary quantities; all are determined by the inputs. */
    val quantities: List<Pair<String, BigDecimal>>,
    /** Quantities the inputs cannot determine (never silently zero). */
    val unavailable: List<String>,
    /** Substituted formulas, one per calculated quantity. */
    val steps: List<String>,
    /** Non-fatal notes (irrationality, assumptions, precision). */
    val validation: List<String>,
)

object ShapeEngine {

    private val CTX: MathContext = GeometryMath.CTX
    private val TWO = BigDecimal("2")
    private val THREE = BigDecimal("3")
    private val FOUR = BigDecimal("4")
    private val ONE_EIGHTY = BigDecimal("180")
    private val NINETY = BigDecimal("90")
    private val THREE_SIXTY = BigDecimal("360")

    // ------------------------------------------------------------ source data

    /** The typed inputs of a shape in its default mode (UI field layout). */
    fun fields(kind: ShapeKind): List<ShapeField> = when (kind) {
        ShapeKind.SQUARE -> listOf(ShapeField("side", "Side s"))
        ShapeKind.RECTANGLE -> listOf(ShapeField("width", "Width w"), ShapeField("height", "Height h"))
        ShapeKind.TRIANGLE -> listOf(
            ShapeField("sideA", "Side a"), ShapeField("sideB", "Side b"), ShapeField("sideC", "Side c"),
        )
        ShapeKind.EQUILATERAL_TRIANGLE -> listOf(ShapeField("side", "Side s"))
        ShapeKind.PARALLELOGRAM -> listOf(
            ShapeField("base", "Base b"), ShapeField("height", "Height h"),
            ShapeField("side", "Slanted side a", optional = true),
        )
        ShapeKind.RHOMBUS -> listOf(
            ShapeField("diagP", "Diagonal p"), ShapeField("diagQ", "Diagonal q"),
        )
        ShapeKind.TRAPEZOID -> listOf(
            ShapeField("baseA", "Base a"), ShapeField("baseB", "Base b"), ShapeField("height", "Height h"),
            ShapeField("leg1", "Leg 1", optional = true), ShapeField("leg2", "Leg 2", optional = true),
        )
        ShapeKind.CIRCLE -> listOf(ShapeField("radius", "Radius r"))
        ShapeKind.SEMICIRCLE -> listOf(ShapeField("radius", "Radius r"))
        ShapeKind.ELLIPSE -> listOf(
            ShapeField("semiMajor", "Semi-axis a"), ShapeField("semiMinor", "Semi-axis b"),
        )
        ShapeKind.REGULAR_POLYGON -> listOf(
            ShapeField("sides", "Number of sides n"), ShapeField("side", "Side s"),
        )
    }

    // ---------------------------------------------------------------- square

    fun square(side: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(side, "Side")?.let { return it }
        val area = side.multiply(side, CTX)
        val perimeter = side.multiply(FOUR, CTX)
        val diagonal = side.multiply(GeometryMath.sqrt(TWO), CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (unit)" to perimeter,
                    "Diagonal (unit)" to diagonal,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = s² = ${n(side)}² = ${n(area)}",
                    "Perimeter = 4s = 4 × ${n(side)} = ${n(perimeter)}",
                    "Diagonal = s√2 = ${n(side)} × √2 ≈ ${n(diagonal)}",
                ),
                validation = listOf("The diagonal s√2 is irrational; the displayed value is rounded."),
            ),
        )
    }

    // ------------------------------------------------------------- rectangle

    fun rectangle(width: BigDecimal, height: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(width, "Width")?.let { return it }
        requirePositive(height, "Height")?.let { return it }
        val area = width.multiply(height, CTX)
        val perimeter = width.add(height, CTX).multiply(TWO, CTX)
        val diagonal = GeometryMath.hypot(width, height)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (unit)" to perimeter,
                    "Diagonal (unit)" to diagonal,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = w × h = ${n(width)} × ${n(height)} = ${n(area)}",
                    "Perimeter = 2(w + h) = 2 × (${n(width)} + ${n(height)}) = ${n(perimeter)}",
                    "Diagonal = √(w² + h²) = √(${n(width.multiply(width, CTX))} + " +
                        "${n(height.multiply(height, CTX))}) ≈ ${n(diagonal)}",
                ),
                validation = listOf("The diagonal √(w² + h²) is rational only for special widths and heights; the displayed value is rounded."),
            ),
        )
    }

    // -------------------------------------------------------------- triangle

    fun triangleBaseHeight(base: BigDecimal, height: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(base, "Base")?.let { return it }
        requirePositive(height, "Height")?.let { return it }
        val area = base.multiply(height, CTX).divide(TWO, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = emptyList(),
                unavailable = listOf("Side lengths (unit)", "Perimeter (unit)", "Angles (°)"),
                steps = listOf(
                    "Area = ½ × base × height = ½ × ${n(base)} × ${n(height)} = ${n(area)}",
                ),
                validation = listOf(
                    "A base and a height fix the area only: infinitely many triangles share them, " +
                        "so the side lengths, perimeter and angles are not determined.",
                ),
            ),
        )
    }

    fun triangleThreeSides(a: BigDecimal, b: BigDecimal, c: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(a, "Side a")?.let { return it }
        requirePositive(b, "Side b")?.let { return it }
        requirePositive(c, "Side c")?.let { return it }
        val sumAB = a.add(b, CTX)
        val sumAC = a.add(c, CTX)
        val sumBC = b.add(c, CTX)
        val failure = when {
            sumAB.compareTo(c) <= 0 -> Triple(a, b, c)
            sumAC.compareTo(b) <= 0 -> Triple(a, c, b)
            sumBC.compareTo(a) <= 0 -> Triple(b, c, a)
            else -> null
        }
        if (failure != null) {
            val (x, y, z) = failure
            return errLocalized(
                ErrorKind.Domain,
                "Sides ${n(a)}, ${n(b)} and ${n(c)} do not form a triangle: " +
                    "${n(x)} + ${n(y)} = ${n(x.add(y, CTX))} is not greater than ${n(z)}",
                EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY,
                n(a), n(b), n(c), n(x), n(y), n(x.add(y, CTX)), n(z),
            )
        }
        val perimeter = sumAB.add(c, CTX)
        val semi = perimeter.divide(TWO, CTX)
        val radicand = GeometryMath.heronRadicand(a, b, c)
        val area = GeometryMath.sqrt(radicand)
        val angleA = angleOpposite(a, b, c)
        val angleB = angleOpposite(b, a, c)
        val angleC = ONE_EIGHTY.subtract(angleA, CTX).subtract(angleB, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (unit)" to perimeter,
                    "Semi-perimeter (unit)" to semi,
                    "Angle A (opposite a) (°)" to angleA,
                    "Angle B (opposite b) (°)" to angleB,
                    "Angle C (opposite c) (°)" to angleC,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "s = (a + b + c)/2 = (${n(a)} + ${n(b)} + ${n(c)})/2 = ${n(semi)}",
                    "Area = √(s(s − a)(s − b)(s − c)) = " +
                        "√(${n(semi)} × ${n(semi.subtract(a, CTX))} × ${n(semi.subtract(b, CTX))} × " +
                        "${n(semi.subtract(c, CTX))}) = √${n(radicand)} = ${n(area)}",
                    "Perimeter = a + b + c = ${n(perimeter)}",
                    "A = 2·atan(√((s − b)(s − c))/√(s(s − a))) ≈ ${n(angleA)}°",
                    "B = 2·atan(√((s − a)(s − c))/√(s(s − b))) ≈ ${n(angleB)}°",
                    "C = 180° − A − B ≈ ${n(angleC)}°",
                ),
                validation = listOf(
                    "The angles use the stable half-angle form, then inverse trigonometry, so even " +
                        "the tiny angles of needle-like triangles keep their accuracy; the values are " +
                        "approximate to about 15 significant digits.",
                ),
            ),
        )
    }

    fun triangleTwoSidesAngle(
        a: BigDecimal,
        b: BigDecimal,
        angleDeg: BigDecimal,
    ): CalcResult<ShapeResult> {
        requirePositive(a, "Side a")?.let { return it }
        requirePositive(b, "Side b")?.let { return it }
        if (angleDeg.signum() <= 0 || angleDeg.compareTo(ONE_EIGHTY) >= 0) {
            return errLocalized(
                ErrorKind.Domain,
                "Included angle must be greater than 0° and less than 180°",
                EngineErrorKey.GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE,
            )
        }
        val sinC = GeometryMath.sinDegrees(angleDeg)
        val cosC = GeometryMath.cosDegrees(angleDeg)
        val area = a.multiply(b, CTX).multiply(sinC, CTX).divide(TWO, CTX)
        // c² = (a − b)² + 2ab(1 − cos C) avoids the cancellation of the textbook form.
        val cSquared = a.subtract(b, CTX).multiply(a.subtract(b, CTX), CTX)
            .add(a.multiply(b, CTX).multiply(TWO, CTX).multiply(BigDecimal.ONE.subtract(cosC, CTX), CTX), CTX)
        if (cSquared.signum() < 0) {
            return errLocalized(
                ErrorKind.Domain,
                "The included angle is too close to 180° for these sides",
                EngineErrorKeysGeometry.TRIANGLE_INCLUDED_ANGLE_TOO_CLOSE,
            )
        }
        val c = GeometryMath.sqrt(cSquared)
        val perimeter = a.add(b, CTX).add(c, CTX)
        val semi = perimeter.divide(TWO, CTX)
        val angleA = angleOpposite(a, b, c)
        val angleB = ONE_EIGHTY.subtract(angleA, CTX).subtract(angleDeg, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Third side c (unit)" to c,
                    "Perimeter (unit)" to perimeter,
                    "Semi-perimeter (unit)" to semi,
                    "Angle A (opposite a) (°)" to angleA,
                    "Angle B (opposite b) (°)" to angleB,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = ½ab·sin C = ½ × ${n(a)} × ${n(b)} × sin ${n(angleDeg)}° = ${n(area)}",
                    "c = √(a² + b² − 2ab·cos C) = √(${n(a.multiply(a, CTX))} + ${n(b.multiply(b, CTX))} − " +
                        "2 × ${n(a)} × ${n(b)} × cos ${n(angleDeg)}°) ≈ ${n(c)}",
                    "Perimeter = a + b + c ≈ ${n(perimeter)}, so s ≈ ${n(semi)}",
                    "A = 2·atan(√((s − b)(s − c))/√(s(s − a))) ≈ ${n(angleA)}°",
                    "B = 180° − A − C ≈ ${n(angleB)}°",
                ),
                validation = listOf(
                    "C = ${n(angleDeg)}° is the angle between sides a and b.",
                    "The third side follows from the law of cosines; the angles use the stable " +
                        "half-angle form and are approximate to about 15 significant digits.",
                ),
            ),
        )
    }

    // ----------------------------------------------------- equilateral side

    fun equilateralTriangle(side: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(side, "Side")?.let { return it }
        val sqrt3 = GeometryMath.sqrt(THREE)
        val area = sqrt3.multiply(side.multiply(side, CTX), CTX).divide(FOUR, CTX)
        val perimeter = side.multiply(THREE, CTX)
        val height = sqrt3.multiply(side, CTX).divide(TWO, CTX)
        val inradius = sqrt3.multiply(side, CTX).divide(BigDecimal("6"), CTX)
        val circumradius = sqrt3.multiply(side, CTX).divide(THREE, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (unit)" to perimeter,
                    "Height (unit)" to height,
                    "Inradius (unit)" to inradius,
                    "Circumradius (unit)" to circumradius,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = (√3/4)s² = (√3/4) × ${n(side)}² ≈ ${n(area)}",
                    "Perimeter = 3s = 3 × ${n(side)} = ${n(perimeter)}",
                    "Height = (√3/2)s = (√3/2) × ${n(side)} ≈ ${n(height)}",
                    "Inradius = (√3/6)s ≈ ${n(inradius)}",
                    "Circumradius = (√3/3)s ≈ ${n(circumradius)}",
                ),
                validation = listOf(
                    "All values except the perimeter involve √3 and are rounded; the circumradius is " +
                        "exactly twice the inradius (√3/3 = 2 × √3/6).",
                ),
            ),
        )
    }

    // --------------------------------------------------------- parallelogram

    fun parallelogram(
        base: BigDecimal,
        height: BigDecimal,
        side: BigDecimal? = null,
    ): CalcResult<ShapeResult> {
        requirePositive(base, "Base")?.let { return it }
        requirePositive(height, "Height")?.let { return it }
        if (side != null) requirePositive(side, "Side")?.let { return it }
        val area = base.multiply(height, CTX)
        val quantities = mutableListOf<Pair<String, BigDecimal>>()
        val unavailable = mutableListOf<String>()
        val notes = mutableListOf<String>()
        var longerDiagonal: BigDecimal? = null
        var shorterDiagonal: BigDecimal? = null
        if (side != null) {
            if (side.compareTo(height) < 0) {
                return errLocalized(
                    ErrorKind.Inconsistent,
                    "The slanted side (${n(side)}) cannot be shorter than the height (${n(height)})",
                    EngineErrorKeysGeometry.PARALLELOGRAM_SLANTED_SHORTER_THAN_HEIGHT,
                    n(side), n(height),
                )
            }
            val perimeter = base.add(side, CTX).multiply(TWO, CTX)
            quantities += "Perimeter (unit)" to perimeter
            val acute = GeometryMath.asinDegrees(height.divide(side, CTX))
            if (acute.compareTo(NINETY) == 0) {
                quantities += "Right angle (°)" to acute
            } else {
                quantities += "Acute angle (°)" to acute
                quantities += "Obtuse angle (°)" to ONE_EIGHTY.subtract(acute, CTX)
            }
            // With base, height and slanted side the parallelogram is fixed up to
            // congruence: the horizontal reach x = √(a² − h²) gives both diagonals
            // √((b ± x)² + h²) (leaning the other way only swaps the pair).
            val reach = horizontalReach(side, height)
            longerDiagonal = GeometryMath.hypot(base.add(reach, CTX), height)
            shorterDiagonal = GeometryMath.hypot(base.subtract(reach, CTX), height)
            quantities += "Longer diagonal (unit)" to longerDiagonal!!
            quantities += "Shorter diagonal (unit)" to shorterDiagonal!!
            notes += "The angle follows from sin θ = height / slanted side = ${n(height)}/${n(side)} ≈ ${n(acute)}° " +
                "(the display is rounded)."
        } else {
            unavailable += "Perimeter (unit)"
            unavailable += "Angles (°)"
            unavailable += "Diagonals (unit)"
            notes += "The slanted side is needed for the perimeter, angles and diagonals; the area uses base and height alone."
            notes += "Without the slanted side the diagonals are not determined: they depend on how far the side leans."
        }
        val steps = listOf(
            "Area = b × h = ${n(base)} × ${n(height)} = ${n(area)}",
        ).toMutableList()
        if (side != null) {
            steps += "Perimeter = 2(b + a) = 2 × (${n(base)} + ${n(side)}) = ${n(base.add(side, CTX).multiply(TWO, CTX))}"
            steps += "sin θ = h/a = ${n(height)}/${n(side)} ⇒ θ ≈ ${n(GeometryMath.asinDegrees(height.divide(side, CTX)))}°"
            val reach = horizontalReach(side, height)
            steps += "Diagonals = √((b ± x)² + h²) with x = √(a² − h²) = ${n(reach)}: " +
                "longer ≈ ${n(longerDiagonal!!)}, shorter ≈ ${n(shorterDiagonal!!)}"
        }
        return ok(
            ShapeResult(
                primary = area,
                quantities = quantities,
                unavailable = unavailable,
                steps = steps,
                validation = notes,
            ),
        )
    }

    // ---------------------------------------------------------------- rhombus

    fun rhombusFromDiagonals(p: BigDecimal, q: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(p, "Diagonal p")?.let { return it }
        requirePositive(q, "Diagonal q")?.let { return it }
        val area = p.multiply(q, CTX).divide(TWO, CTX)
        val halfP = p.divide(TWO, CTX)
        val halfQ = q.divide(TWO, CTX)
        val side = GeometryMath.hypot(halfP, halfQ)
        val perimeter = side.multiply(FOUR, CTX)
        val angleAtP = GeometryMath.atanDegrees(q.divide(p, CTX)).multiply(TWO, CTX)
        val angleAtQ = ONE_EIGHTY.subtract(angleAtP, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Side (unit)" to side,
                    "Perimeter (unit)" to perimeter,
                    "Angle at diagonal p vertices (°)" to angleAtP,
                    "Angle at diagonal q vertices (°)" to angleAtQ,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = (p × q)/2 = (${n(p)} × ${n(q)})/2 = ${n(area)}",
                    "Side = √((p/2)² + (q/2)²) = √(${n(halfP)}² + ${n(halfQ)}²) = ${n(side)}",
                    "Perimeter = 4 × side = 4 × ${n(side)} = ${n(perimeter)}",
                    "Angle at the p-diagonal vertices = 2·atan(q/p) = 2·atan(${n(q)}/${n(p)}) ≈ ${n(angleAtP)}°",
                    "Angle at the q-diagonal vertices = 180° − ${n(angleAtP)}° ≈ ${n(angleAtQ)}°",
                ),
                validation = listOf(
                    "A rhombus with diagonals p and q has side √((p/2)² + (q/2)²); the diagonals " +
                        "bisect each other at a right angle.",
                    "The angles are approximate to about 15 significant digits.",
                ),
            ),
        )
    }

    fun rhombusFromSideAngle(side: BigDecimal, angleDeg: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(side, "Side")?.let { return it }
        if (angleDeg.signum() <= 0 || angleDeg.compareTo(ONE_EIGHTY) >= 0) {
            return errLocalized(
                ErrorKind.Domain,
                "Angle θ must be greater than 0° and less than 180°",
                EngineErrorKeysGeometry.RHOMBUS_ANGLE_THETA_RANGE,
            )
        }
        val sin = GeometryMath.sinDegrees(angleDeg)
        val cos = GeometryMath.cosDegrees(angleDeg)
        val area = side.multiply(side, CTX).multiply(sin, CTX)
        val perimeter = side.multiply(FOUR, CTX)
        val height = side.multiply(sin, CTX)
        // The diagonal joining the two θ vertices is 2a·cos(θ/2) = a√(2 + 2cos θ);
        // the other is 2a·sin(θ/2) = a√(2 − 2cos θ).
        val diagonalAcrossTheta = side.multiply(
            GeometryMath.sqrt(TWO.add(TWO.multiply(cos, CTX), CTX)),
            CTX,
        )
        val diagonalAcrossOther = side.multiply(
            GeometryMath.sqrt(TWO.subtract(TWO.multiply(cos, CTX), CTX)),
            CTX,
        )
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (unit)" to perimeter,
                    "Height (unit)" to height,
                    "Diagonal across θ vertices (unit)" to diagonalAcrossTheta,
                    "Diagonal across other vertices (unit)" to diagonalAcrossOther,
                    "Other angle (180° − θ) (°)" to ONE_EIGHTY.subtract(angleDeg, CTX),
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = a²·sin θ = ${n(side)}² × sin ${n(angleDeg)}° = ${n(area)}",
                    "Perimeter = 4a = 4 × ${n(side)} = ${n(perimeter)}",
                    "Height = a·sin θ = ${n(side)} × sin ${n(angleDeg)}° ≈ ${n(height)}",
                    "Diagonal across the θ vertices = a√(2 + 2cos θ) ≈ ${n(diagonalAcrossTheta)}",
                    "Diagonal across the other vertices = a√(2 − 2cos θ) ≈ ${n(diagonalAcrossOther)}",
                ),
                validation = listOf(
                    "The two diagonals satisfy p² + q² = 4a² for the given side a.",
                    "Values involving sin θ, cos θ and square roots are rounded.",
                ),
            ),
        )
    }

    // -------------------------------------------------------------- trapezoid

    fun trapezoid(
        baseA: BigDecimal,
        baseB: BigDecimal,
        height: BigDecimal,
        leg1: BigDecimal? = null,
        leg2: BigDecimal? = null,
    ): CalcResult<ShapeResult> {
        requirePositive(baseA, "Base a")?.let { return it }
        requirePositive(baseB, "Base b")?.let { return it }
        requirePositive(height, "Height")?.let { return it }
        if (leg1 != null) requirePositive(leg1, "Leg 1")?.let { return it }
        if (leg2 != null) requirePositive(leg2, "Leg 2")?.let { return it }
        // A leg spans the full height between the parallel bases, so it can
        // never be shorter than the height itself.
        if (leg1 != null && leg1.compareTo(height) < 0) {
            return errLocalized(
                ErrorKind.Inconsistent,
                "Leg 1 (${n(leg1)}) cannot be shorter than the height (${n(height)})",
                EngineErrorKeysGeometry.TRAPEZOID_LEG_ONE_SHORTER_THAN_HEIGHT,
                n(leg1), n(height),
            )
        }
        if (leg2 != null && leg2.compareTo(height) < 0) {
            return errLocalized(
                ErrorKind.Inconsistent,
                "Leg 2 (${n(leg2)}) cannot be shorter than the height (${n(height)})",
                EngineErrorKeysGeometry.TRAPEZOID_LEG_TWO_SHORTER_THAN_HEIGHT,
                n(leg2), n(height),
            )
        }
        if (leg1 != null && leg2 != null) {
            val baseDifference = baseA.subtract(baseB, CTX).abs()
            val reach1 = horizontalReach(leg1, height)
            val reach2 = horizontalReach(leg2, height)
            val sumReach = reach1.add(reach2, CTX)
            val diffReach = reach1.subtract(reach2, CTX).abs()
            // Both legs given: the signed horizontal projections must combine to exactly
            // the base difference, so |A − B| is x1 + x2 or |x1 − x2| (small relative
            // tolerance for the irrational reaches), not merely at most x1 + x2.
            val tolerance = baseDifference.max(sumReach).multiply(BigDecimal("1e-12"), CTX)
                .add(BigDecimal("1e-24"), CTX)
            val matches = baseDifference.subtract(sumReach, CTX).abs() <= tolerance ||
                baseDifference.subtract(diffReach, CTX).abs() <= tolerance
            if (!matches) {
                return err(
                    ErrorKind.Inconsistent,
                    "The legs cannot span the difference between the bases at the given height",
                )
            }
        }
        val area = baseA.add(baseB, CTX).divide(TWO, CTX).multiply(height, CTX)
        val midline = baseA.add(baseB, CTX).divide(TWO, CTX)
        val quantities = mutableListOf("Midline (unit)" to midline)
        val unavailable = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val steps = mutableListOf(
            "Area = (a + b)/2 × h = (${n(baseA)} + ${n(baseB)})/2 × ${n(height)} = ${n(area)}",
            "Midline = (a + b)/2 = ${n(midline)}",
        )
        if (leg1 != null && leg2 != null) {
            val perimeter = baseA.add(baseB, CTX).add(leg1, CTX).add(leg2, CTX)
            quantities += "Perimeter (unit)" to perimeter
            steps += "Perimeter = a + b + leg₁ + leg₂ = ${n(perimeter)}"
        } else {
            unavailable += "Perimeter (unit)"
            notes += if (leg1 == null && leg2 == null) {
                "Bases and height fix the area; provide both legs to obtain the perimeter."
            } else {
                "Both legs are required for the perimeter; only one was given."
            }
        }
        notes += "The legs do not affect the area, and the height does not follow from the legs alone."
        return ok(
            ShapeResult(
                primary = area,
                quantities = quantities,
                unavailable = unavailable,
                steps = steps,
                validation = notes,
            ),
        )
    }

    // ----------------------------------------------------------------- circle

    fun circle(mode: CircleMode, value: BigDecimal): CalcResult<ShapeResult> {
        val name = when (mode) {
            CircleMode.RADIUS -> "Radius"
            CircleMode.DIAMETER -> "Diameter"
            CircleMode.CIRCUMFERENCE -> "Circumference"
        }
        requirePositive(value, name)?.let { return it }
        val pi = GeometryMath.PI
        val radius = when (mode) {
            CircleMode.RADIUS -> value
            CircleMode.DIAMETER -> value.divide(TWO, CTX)
            CircleMode.CIRCUMFERENCE -> value.divide(TWO.multiply(pi, CTX), CTX)
        }
        val diameter = when (mode) {
            CircleMode.DIAMETER -> value
            else -> radius.multiply(TWO, CTX)
        }
        val circumference = when (mode) {
            CircleMode.CIRCUMFERENCE -> value
            else -> radius.multiply(TWO, CTX).multiply(pi, CTX)
        }
        val area = when (mode) {
            CircleMode.CIRCUMFERENCE -> value.multiply(value, CTX).divide(FOUR.multiply(pi, CTX), CTX)
            else -> radius.multiply(radius, CTX).multiply(pi, CTX)
        }
        val quantities = mutableListOf<Pair<String, BigDecimal>>()
        if (mode != CircleMode.CIRCUMFERENCE) quantities += "Circumference (unit)" to circumference
        if (mode != CircleMode.RADIUS) quantities += "Radius (unit)" to radius
        if (mode != CircleMode.DIAMETER) quantities += "Diameter (unit)" to diameter
        val steps = mutableListOf<String>()
        when (mode) {
            CircleMode.RADIUS -> {
                steps += "Diameter = 2r = 2 × ${n(value)} = ${n(diameter)}"
                steps += "Area = πr² = π × ${n(value)}² ≈ ${n(area)}"
                steps += "Circumference = 2πr = 2π × ${n(value)} ≈ ${n(circumference)}"
            }
            CircleMode.DIAMETER -> {
                steps += "Radius = d/2 = ${n(value)}/2 = ${n(radius)}"
                steps += "Area = π(d/2)² = π × ${n(radius)}² ≈ ${n(area)}"
                steps += "Circumference = πd = π × ${n(value)} ≈ ${n(circumference)}"
            }
            CircleMode.CIRCUMFERENCE -> {
                steps += "Radius = C/(2π) = ${n(value)}/(2π) ≈ ${n(radius)}"
                steps += "Diameter = C/π ≈ ${n(diameter)}"
                steps += "Area = C²/(4π) = ${n(value)}²/(4π) ≈ ${n(area)}"
            }
        }
        return ok(
            ShapeResult(
                primary = area,
                quantities = quantities,
                unavailable = emptyList(),
                steps = steps,
                validation = listOf("π is used at 34-digit precision; displayed values are rounded."),
            ),
        )
    }

    // ------------------------------------------------------------- semicircle

    fun semicircle(radius: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(radius, "Radius")?.let { return it }
        val pi = GeometryMath.PI
        val area = radius.multiply(radius, CTX).multiply(pi, CTX).divide(TWO, CTX)
        val arc = radius.multiply(pi, CTX)
        val perimeter = arc.add(radius.multiply(TWO, CTX), CTX)
        val diameter = radius.multiply(TWO, CTX)
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Arc length (unit)" to arc,
                    "Perimeter (unit)" to perimeter,
                    "Diameter (unit)" to diameter,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = πr²/2 = π × ${n(radius)}²/2 ≈ ${n(area)}",
                    "Arc length = πr = π × ${n(radius)} ≈ ${n(arc)}",
                    "Perimeter = arc + 2r = ${n(arc)} + ${n(diameter)} ≈ ${n(perimeter)}",
                    "Diameter = 2r = ${n(diameter)}",
                ),
                validation = listOf(
                    "The perimeter of a semicircle includes the straight diameter edge (arc + 2r = r(π + 2)).",
                ),
            ),
        )
    }

    // ----------------------------------------------------------------- ellipse

    fun ellipse(semiAxisA: BigDecimal, semiAxisB: BigDecimal): CalcResult<ShapeResult> {
        requirePositive(semiAxisA, "Semi-axis a")?.let { return it }
        requirePositive(semiAxisB, "Semi-axis b")?.let { return it }
        val pi = GeometryMath.PI
        val area = semiAxisA.multiply(semiAxisB, CTX).multiply(pi, CTX)
        // Ramanujan's second approximation (the one the localized FormulaCard
        // describes): P ≈ π(a + b)[1 + 3h / (10 + √(4 − 3h))], h = ((a − b)/(a + b))².
        val axisSum = semiAxisA.add(semiAxisB, CTX)
        val axisDiff = semiAxisA.subtract(semiAxisB, CTX)
        val diffRatio = axisDiff.divide(axisSum, CTX)
        val h = diffRatio.multiply(diffRatio, CTX)
        val threeH = h.multiply(THREE, CTX)
        val correction = BigDecimal.ONE.add(
            threeH.divide(
                BigDecimal("10").add(
                    GeometryMath.sqrt(BigDecimal("4").subtract(threeH, CTX)),
                    CTX,
                ),
                CTX,
            ),
            CTX,
        )
        val perimeter = pi.multiply(axisSum, CTX).multiply(correction, CTX)
        val large = semiAxisA.max(semiAxisB)
        val small = semiAxisA.min(semiAxisB)
        val ratio = small.divide(large, CTX)
        val eccentricity = GeometryMath.sqrt(BigDecimal.ONE.subtract(ratio.multiply(ratio, CTX), CTX))
        val notes = mutableListOf<String>()
        if (semiAxisA.compareTo(semiAxisB) < 0) {
            notes += "Semi-axis a was smaller than b; the axes were used exactly as entered " +
                "(the ellipse is the same shape, rotated)."
        }
        // The Ramanujan second approximation is already stated by the localized
        // FormulaCard body (explain_geometry_shape_ellipse_explanation), so no
        // duplicate engine note is produced here.
        return ok(
            ShapeResult(
                primary = area,
                quantities = listOf(
                    "Perimeter (Ramanujan) (unit)" to perimeter,
                    "Eccentricity" to eccentricity,
                ),
                unavailable = emptyList(),
                steps = listOf(
                    "Area = πab = π × ${n(semiAxisA)} × ${n(semiAxisB)} ≈ ${n(area)}",
                    "Perimeter ≈ π(a + b)[1 + 3h/(10 + √(4 − 3h))] with h = ${n(h)} ≈ ${n(perimeter)}",
                    "Eccentricity = √(1 − (minor/major)²) with minor/major = ${n(ratio)} ≈ ${n(eccentricity)}",
                ),
                validation = notes,
            ),
        )
    }

    // -------------------------------------------------------- regular polygon

    fun regularPolygonFromSide(sides: Int, side: BigDecimal): CalcResult<ShapeResult> {
        checkSideCount(sides)?.let { return it }
        requirePositive(side, "Side")?.let { return it }
        val step = GeometryMath.PI.divide(BigDecimal(sides), CTX)
        val cot = GeometryMath.cotRadians(step) ?: return errLocalized(
            ErrorKind.Domain,
            "The polygon angle produces an undefined cotangent",
            EngineErrorKeysGeometry.POLYGON_UNDEFINED_COTANGENT,
        )
        val sin = GeometryMath.sinRadians(step)
        if (sin.signum() == 0) return errLocalized(
            ErrorKind.Domain,
            "The polygon geometry is degenerate",
            EngineErrorKeysGeometry.POLYGON_DEGENERATE,
        )
        val perimeter = BigDecimal(sides).multiply(side, CTX)
        val apothem = side.multiply(cot, CTX).divide(TWO, CTX)
        val area = BigDecimal(sides).divide(FOUR, CTX).multiply(side.multiply(side, CTX), CTX).multiply(cot, CTX)
        val circumradius = side.divide(TWO.multiply(sin, CTX), CTX)
        return ok(
            polygonResult(
                sides = sides,
                area = area,
                perimeter = perimeter,
                apothem = apothem,
                circumradius = circumradius,
                steps = listOf(
                    "Perimeter = n × s = $sides × ${n(side)} = ${n(perimeter)}",
                    "Apothem = s / (2·tan(π/n)) = ${n(side)} / (2·tan(π/$sides)) ≈ ${n(apothem)}",
                    "Area = (n/4)·s²·cot(π/n) = ($sides/4) × ${n(side)}² × cot(π/$sides) ≈ ${n(area)}",
                    "Area (check) = ½ × perimeter × apothem ≈ ${n(perimeter.divide(TWO, CTX).multiply(apothem, CTX))}",
                    "Circumradius = s / (2·sin(π/n)) ≈ ${n(circumradius)}",
                ),
            ),
        )
    }

    fun regularPolygonFromCircumradius(sides: Int, circumradius: BigDecimal): CalcResult<ShapeResult> {
        checkSideCount(sides)?.let { return it }
        requirePositive(circumradius, "Circumradius")?.let { return it }
        val step = GeometryMath.PI.divide(BigDecimal(sides), CTX)
        val sin = GeometryMath.sinRadians(step)
        val cos = GeometryMath.cosRadians(step)
        val side = circumradius.multiply(TWO.multiply(sin, CTX), CTX)
        val perimeter = BigDecimal(sides).multiply(side, CTX)
        val apothem = circumradius.multiply(cos, CTX)
        val area = BigDecimal(sides)
            .divide(TWO, CTX)
            .multiply(circumradius.multiply(circumradius, CTX), CTX)
            .multiply(GeometryMath.sinRadians(step.multiply(TWO, CTX)), CTX)
        return ok(
            polygonResult(
                sides = sides,
                area = area,
                perimeter = perimeter,
                apothem = apothem,
                circumradius = circumradius,
                steps = listOf(
                    "Side = 2R·sin(π/n) = 2 × ${n(circumradius)} × sin(π/$sides) ≈ ${n(side)}",
                    "Perimeter = n × s ≈ ${n(perimeter)}",
                    "Apothem = R·cos(π/n) ≈ ${n(apothem)}",
                    "Area = (n/2)·R²·sin(2π/n) = ($sides/2) × ${n(circumradius)}² × sin(2π/$sides) ≈ ${n(area)}",
                ),
            ),
        )
    }

    private fun polygonResult(
        sides: Int,
        area: BigDecimal,
        perimeter: BigDecimal,
        apothem: BigDecimal,
        circumradius: BigDecimal,
        steps: List<String>,
    ): ShapeResult {
        val n = BigDecimal(sides)
        val interior = n.subtract(TWO, CTX).multiply(ONE_EIGHTY, CTX).divide(n, CTX)
        val exterior = THREE_SIXTY.divide(n, CTX)
        val diagonals = n.multiply(n.subtract(THREE, CTX), CTX).divide(TWO, CTX)
        return ShapeResult(
            primary = area,
            quantities = listOf(
                "Perimeter (unit)" to perimeter,
                "Apothem (unit)" to apothem,
                "Circumradius (unit)" to circumradius,
                "Interior angle (°)" to interior,
                "Exterior angle (°)" to exterior,
                "Diagonals (count)" to diagonals,
            ),
            unavailable = emptyList(),
            steps = steps + listOf(
                "Interior angle = (n − 2) × 180°/n = ${n(interior)}°",
                "Exterior angle = 360°/n = ${n(exterior)}°",
                "Diagonals = n(n − 3)/2 = ${n(diagonals)}",
            ),
            validation = listOf(
                "The polygon is assumed regular (all sides and angles equal); trigonometric values " +
                    "are computed at 34-digit precision and displayed rounded.",
            ),
        )
    }

    // ----------------------------------------------------------------- shared

    private fun angleOpposite(opposite: BigDecimal, sideB: BigDecimal, sideC: BigDecimal): BigDecimal {
        // Half-angle form A = 2·atan(√((s−b)(s−c)) / √(s(s−a))): unlike acos it keeps
        // relative accuracy for tiny angles in needle-like triangles. s is computed at
        // twice the working precision so (s − a) survives for near-degenerate sides.
        // The atan2 is evaluated as atan(y/x), or 90° − atan(x/y) when y > x, so angles
        // near 180° also keep their small deviation from the endpoint.
        val wide = MathContext(CTX.precision * 2, CTX.roundingMode)
        val s = opposite.add(sideB, wide).add(sideC, wide).divide(TWO, wide)
        val y = GeometryMath.sqrt(
            s.subtract(sideB, wide).multiply(s.subtract(sideC, wide), wide),
            wide,
        )
        val x = GeometryMath.sqrt(s.multiply(s.subtract(opposite, wide), wide), wide)
        if (y.signum() == 0) return BigDecimal.ZERO
        if (x.signum() == 0) return ONE_EIGHTY
        val halfAngle = if (y.compareTo(x) <= 0) {
            GeometryMath.atanDegrees(y.divide(x, CTX))
        } else {
            NINETY.subtract(GeometryMath.atanDegrees(x.divide(y, CTX)), CTX)
        }
        return halfAngle.multiply(TWO, CTX)
    }

    private fun checkSideCount(sides: Int): CalcResult<ShapeResult>? =
        if (sides < 3) errLocalized<ShapeResult>(
            ErrorKind.Domain,
            "A regular polygon needs at least 3 sides",
            EngineErrorKeysGeometry.POLYGON_MIN_SIDES,
        ) else null

    private fun requirePositive(value: BigDecimal, name: String): CalcResult<ShapeResult>? =
        if (value.signum() <= 0) errLocalized<ShapeResult>(
            ErrorKind.InvalidInput,
            "$name must be greater than zero",
            EngineErrorKeysGeometry.SHAPE_MUST_BE_POSITIVE,
            name,
        ) else null

    private fun n(value: BigDecimal): String = GeometryMath.n(value)

    /** The greatest horizontal distance a leg can span at the given height. */
    private fun horizontalReach(leg: BigDecimal, height: BigDecimal): BigDecimal {
        val squared = leg.multiply(leg, CTX)
            .subtract(height.multiply(height, CTX), CTX)
            .coerceAtLeast(BigDecimal.ZERO)
        return GeometryMath.sqrt(squared, CTX)
    }
}
