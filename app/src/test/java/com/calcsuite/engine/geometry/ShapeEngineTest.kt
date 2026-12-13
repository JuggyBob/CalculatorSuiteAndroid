package com.calcsuite.engine.geometry

import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.expr.Consts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import java.math.BigDecimal
import java.math.MathContext

class ShapeEngineTest {

    private val sqrt2 = BigDecimal("1.4142135623730950488016887242096980786")
    private val sqrt3 = BigDecimal("1.7320508075688772935274463415058723669")

    private fun bd(text: String): BigDecimal = BigDecimal(text)

    private fun okValue(result: CalcResult<ShapeResult>): ShapeResult {
        assertTrue("Expected success but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun error(result: CalcResult<ShapeResult>): CalcError {
        assertTrue("Expected failure but was $result", result is CalcResult.Err)
        return (result as CalcResult.Err).error
    }

    /** Relative comparison with 1e-9 default tolerance. */
    private fun assertClose(
        expected: BigDecimal,
        actual: BigDecimal,
        tol: Double = 1e-9,
        message: String = "",
    ) {
        val diff = actual.subtract(expected).abs()
        val scale = expected.abs().max(BigDecimal("1e-12"))
        val relative = diff.divide(scale, MathContext(20)).toDouble()
        assertTrue("$message expected ≈ $expected, was $actual (relative diff $relative)", relative < tol)
    }

    private fun quantity(result: ShapeResult, label: String): BigDecimal =
        result.quantities.firstOrNull { it.first == label }?.second
            ?: throw AssertionError("Missing \"$label\" in ${result.quantities.map { it.first }}")

    private fun exact(expected: String, actual: BigDecimal, message: String = "") {
        assertEquals("$message expected exactly $expected, was $actual", 0, actual.compareTo(bd(expected)))
    }

    private fun rejected(actual: CalcResult<ShapeResult>, kind: ErrorKind, message: String = "") {
        val err = error(actual)
        assertEquals("$message kind for ${err.message}", kind, err.kind)
    }

    // ------------------------------------------------------------------ square

    @Test fun squareSideThree() {
        val r = okValue(ShapeEngine.square(bd("3")))
        exact("9", r.primary!!, "area")
        exact("12", quantity(r, "Perimeter (unit)"), "perimeter")
        assertClose(bd("3").multiply(sqrt2), quantity(r, "Diagonal (unit)"), message = "diagonal")
        assertTrue("irrational note missing", r.validation.any { it.contains("irrational") })
    }

    // --------------------------------------------------------------- rectangle

    @Test fun rectangleThreeByFour() {
        val r = okValue(ShapeEngine.rectangle(bd("3"), bd("4")))
        exact("12", r.primary!!, "area")
        exact("14", quantity(r, "Perimeter (unit)"), "perimeter")
        exact("5", quantity(r, "Diagonal (unit)"), "diagonal")
    }

    @Test fun rectangleIsSymmetric() {
        val a = okValue(ShapeEngine.rectangle(bd("3"), bd("4")))
        val b = okValue(ShapeEngine.rectangle(bd("4"), bd("3")))
        assertEquals(0, a.primary!!.compareTo(b.primary!!))
        exact("5", quantity(a, "Diagonal (unit)"))
    }

    // ---------------------------------------------------------------- triangle

    @Test fun triangleBaseHeight() {
        val r = okValue(ShapeEngine.triangleBaseHeight(bd("6"), bd("4")))
        exact("12", r.primary!!, "area")
        assertTrue("perimeter must be unavailable", r.unavailable.any { it.startsWith("Perimeter") })
        assertTrue("side lengths must be unavailable", r.unavailable.any { it.startsWith("Side lengths") })
    }

    @Test fun triangleHeronThreeFourFive() {
        val r = okValue(ShapeEngine.triangleThreeSides(bd("3"), bd("4"), bd("5")))
        exact("6", r.primary!!, "area")
        exact("12", quantity(r, "Perimeter (unit)"), "perimeter")
        exact("6", quantity(r, "Semi-perimeter (unit)"), "semi-perimeter")
        assertClose(bd("36.869897645844021296855612559093"), quantity(r, "Angle A (opposite a) (°)"), 1e-9, "angle A")
        assertClose(bd("90"), quantity(r, "Angle C (opposite c) (°)"), 1e-9, "right angle C")
        assertTrue("no angles left over", r.unavailable.isEmpty())
    }

    @Test fun triangleInequalityRejects() {
        val err = error(ShapeEngine.triangleThreeSides(bd("1"), bd("2"), bd("5")))
        assertEquals(ErrorKind.Domain, err.kind)
        assertTrue("message should name the failing sum: ${err.message}", err.message.contains("1 + 2"))
        rejected(ShapeEngine.triangleThreeSides(bd("5"), bd("1"), bd("2")), ErrorKind.Domain, "b+c")
        rejected(ShapeEngine.triangleThreeSides(bd("3"), bd("9"), bd("3")), ErrorKind.Domain, "a+c")
        rejected(ShapeEngine.triangleThreeSides(bd("2"), bd("3"), bd("5")), ErrorKind.Domain, "degenerate")
    }

    @Test fun triangleTwoSidesIncludedAngle() {
        val r = okValue(ShapeEngine.triangleTwoSidesAngle(bd("3"), bd("4"), bd("90")))
        exact("6", r.primary!!, "area")
        exact("5", quantity(r, "Third side c (unit)"), "third side")
        exact("12", quantity(r, "Perimeter (unit)"), "perimeter")
        assertClose(bd("36.869897645844021296855612559093"), quantity(r, "Angle A (opposite a) (°)"), 1e-9, "A")
        // sin 60° × 2² / 2 = √3
        val equilateral = okValue(ShapeEngine.triangleTwoSidesAngle(bd("2"), bd("2"), bd("60")))
        assertClose(sqrt3, equilateral.primary!!, message = "SAS equilateral area")
        assertClose(bd("2"), quantity(equilateral, "Third side c (unit)"), 1e-9, "third side of equilateral")
    }

    @Test fun triangleAngleBounds() {
        rejected(ShapeEngine.triangleTwoSidesAngle(bd("1"), bd("1"), bd("0")), ErrorKind.Domain, "0°")
        rejected(ShapeEngine.triangleTwoSidesAngle(bd("1"), bd("1"), bd("180")), ErrorKind.Domain, "180°")
        rejected(ShapeEngine.triangleTwoSidesAngle(bd("1"), bd("1"), bd("-30")), ErrorKind.Domain, "negative")
        rejected(ShapeEngine.triangleTwoSidesAngle(bd("1"), bd("-1"), bd("60")), ErrorKind.InvalidInput, "negative side")
    }

    // ------------------------------------------------------------ equilateral

    @Test fun equilateralSideTwo() {
        val r = okValue(ShapeEngine.equilateralTriangle(bd("2")))
        assertClose(sqrt3, r.primary!!, message = "area")
        assertClose(sqrt3, quantity(r, "Height (unit)"), message = "height")
        exact("6", quantity(r, "Perimeter (unit)"), "perimeter")
        assertClose(sqrt3.divide(bd("3"), MathContext(30)), quantity(r, "Inradius (unit)"), 1e-9, "inradius")
        assertClose(sqrt3.multiply(bd("2")).divide(bd("3"), MathContext(30)), quantity(r, "Circumradius (unit)"), 1e-9, "circumradius")
        assertClose(
            quantity(r, "Circumradius (unit)"),
            quantity(r, "Inradius (unit)").multiply(bd("2")),
            1e-30,
            "circumradius is twice the inradius",
        )
    }

    // ----------------------------------------------------------- parallelogram

    @Test fun parallelogramWithSide() {
        val r = okValue(ShapeEngine.parallelogram(bd("5"), bd("3"), bd("4")))
        exact("15", r.primary!!, "area")
        exact("18", quantity(r, "Perimeter (unit)"), "perimeter")
        val acute = quantity(r, "Acute angle (°)")
        assertClose(BigDecimal.valueOf(Math.toDegrees(kotlin.math.asin(0.75))), acute, 1e-9, "acute angle")
        // Diagonals are determined once the slanted side is given: x = √(16−9) = √7.
        val reach = kotlin.math.sqrt(7.0)
        assertClose(
            BigDecimal.valueOf(kotlin.math.sqrt((5.0 + reach) * (5.0 + reach) + 9.0)),
            quantity(r, "Longer diagonal (unit)"), 1e-9, "longer diagonal",
        )
        assertClose(
            BigDecimal.valueOf(kotlin.math.sqrt((5.0 - reach) * (5.0 - reach) + 9.0)),
            quantity(r, "Shorter diagonal (unit)"), 1e-9, "shorter diagonal",
        )
        assertTrue("diagonals available with side", r.unavailable.none { it.startsWith("Diagonals") })
    }

    @Test fun parallelogramRightAngleWhenSideEqualsHeight() {
        val r = okValue(ShapeEngine.parallelogram(bd("5"), bd("3"), bd("3")))
        exact("90", quantity(r, "Right angle (°)"), "right angle")
        assertTrue("no acute/obtuse pair at 90 degrees", r.quantities.none { it.first.startsWith("Acute") || it.first.startsWith("Obtuse") })
        // Rectangle: both diagonals are √(5² + 3²) = √34.
        assertClose(bd("34").let { BigDecimal.valueOf(kotlin.math.sqrt(34.0)) }, quantity(r, "Longer diagonal (unit)"), 1e-9, "longer diagonal")
        assertClose(BigDecimal.valueOf(kotlin.math.sqrt(34.0)), quantity(r, "Shorter diagonal (unit)"), 1e-9, "shorter diagonal")
    }

    @Test fun parallelogramWithoutSide() {
        val r = okValue(ShapeEngine.parallelogram(bd("5"), bd("3")))
        exact("15", r.primary!!, "area")
        assertTrue("perimeter unavailable", r.unavailable.any { it.startsWith("Perimeter") })
        assertTrue("angles unavailable", r.unavailable.any { it.startsWith("Angles") })
        assertTrue("diagonals unavailable", r.unavailable.any { it.startsWith("Diagonals") })
        assertTrue("no perimeter row", r.quantities.none { it.first.startsWith("Perimeter") })
    }

    @Test fun parallelogramSideShorterThanHeight() {
        rejected(ShapeEngine.parallelogram(bd("5"), bd("3"), bd("2")), ErrorKind.Inconsistent, "side < height")
    }

    // ---------------------------------------------------------------- rhombus

    @Test fun rhombusDiagonalsSixEight() {
        val r = okValue(ShapeEngine.rhombusFromDiagonals(bd("6"), bd("8")))
        exact("24", r.primary!!, "area")
        exact("5", quantity(r, "Side (unit)"), "side")
        exact("20", quantity(r, "Perimeter (unit)"), "perimeter")
        val expectedAngle = BigDecimal.valueOf(2 * Math.toDegrees(kotlin.math.atan(8.0 / 6.0)))
        assertClose(expectedAngle, quantity(r, "Angle at diagonal p vertices (°)"), 1e-9, "angle at p")
        assertClose(
            bd("180").subtract(expectedAngle),
            quantity(r, "Angle at diagonal q vertices (°)"),
            1e-9,
            "angle at q",
        )
    }

    @Test fun rhombusSideAndAngle() {
        val square = okValue(ShapeEngine.rhombusFromSideAngle(bd("5"), bd("90")))
        exact("25", square.primary!!, "area")
        exact("20", quantity(square, "Perimeter (unit)"), "perimeter")
        val squareDiagonal = bd("5").multiply(sqrt2)
        assertClose(squareDiagonal, quantity(square, "Diagonal across θ vertices (unit)"), 1e-9, "diagonal θ")
        assertClose(squareDiagonal, quantity(square, "Diagonal across other vertices (unit)"), 1e-9, "diagonal other")
        val expected = BigDecimal.valueOf(kotlin.math.sin(Math.toRadians(60.0)))
        val sixty = okValue(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("60")))
        assertClose(expected, sixty.primary!!, 1e-9, "area at 60°")
        assertClose(sqrt3, quantity(sixty, "Diagonal across θ vertices (unit)"), 1e-9, "60° diagonal")
        assertClose(bd("1"), quantity(sixty, "Diagonal across other vertices (unit)"), 1e-9, "120° diagonal")
        assertTrue(sixty.steps.any { it.contains("Diagonal across the θ vertices = a√(2 + 2cos θ)") })
        assertTrue(sixty.steps.any { it.contains("Diagonal across the other vertices = a√(2 − 2cos θ)") })

        val obtuse = okValue(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("120")))
        assertClose(bd("1"), quantity(obtuse, "Diagonal across θ vertices (unit)"), 1e-9, "120° diagonal")
        assertClose(sqrt3, quantity(obtuse, "Diagonal across other vertices (unit)"), 1e-9, "60° diagonal")
        // The other angle is labelled neutrally: at θ = 120° it is an acute 60°,
        // at θ = 60° it is an obtuse 120°.
        exact("60", quantity(obtuse, "Other angle (180° − θ) (°)"), "other angle at 120")
        exact("120", quantity(sixty, "Other angle (180° − θ) (°)"), "other angle at 60")
    }

    @Test fun rhombusDiagonalHalfAngleIdentities() {
        // Degree input path (the engine) vs. radian half-angle identities:
        // dθ = 2a·cos(θ/2) = a√(2+2cosθ), dOther = 2a·sin(θ/2) = a√(2−2cosθ).
        val side = bd("3")
        for (degrees in listOf("30", "60", "90", "120", "150")) {
            val theta = bd(degrees)
            val result = okValue(ShapeEngine.rhombusFromSideAngle(side, theta))
            val half = GeometryMath.radians(theta.divide(bd("2"), GeometryMath.CTX))
            val twoA = side.multiply(bd("2"), GeometryMath.CTX)
            val expectedTheta = twoA.multiply(GeometryMath.cosRadians(half), GeometryMath.CTX)
            val expectedOther = twoA.multiply(GeometryMath.sinRadians(half), GeometryMath.CTX)
            assertClose(expectedTheta, quantity(result, "Diagonal across θ vertices (unit)"), 1e-9, "θ diagonal at $degrees°")
            assertClose(expectedOther, quantity(result, "Diagonal across other vertices (unit)"), 1e-9, "other diagonal at $degrees°")
        }
    }

    @Test fun rhombusDiagonalsRoundTrip() {
        // Independent check through the separate rhombusFromDiagonals routine:
        // feeding back (dθ, dOther) must recover side a and the angle θ at the dθ vertices.
        val sixty = okValue(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("60")))
        val dTheta = quantity(sixty, "Diagonal across θ vertices (unit)")
        val dOther = quantity(sixty, "Diagonal across other vertices (unit)")
        val back = okValue(ShapeEngine.rhombusFromDiagonals(dTheta, dOther))
        assertClose(bd("1"), quantity(back, "Side (unit)"), 1e-9, "round-trip side")
        assertClose(bd("60"), quantity(back, "Angle at diagonal p vertices (°)"), 1e-9, "round-trip angle")
    }

    @Test fun rhombusAngleEdges() {
        // 90° is the symmetric case: both diagonals are a√2.
        val square = okValue(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("90")))
        assertClose(sqrt2, quantity(square, "Diagonal across θ vertices (unit)"), 1e-9, "90° θ diagonal")
        assertClose(sqrt2, quantity(square, "Diagonal across other vertices (unit)"), 1e-9, "90° other diagonal")

        // 0° and 180° are degenerate and rejected; no NaN or division by zero.
        rejected(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("0")), ErrorKind.Domain, "0°")
        rejected(ShapeEngine.rhombusFromSideAngle(bd("1"), bd("180")), ErrorKind.Domain, "180°")

        // Near-degenerate in-range angles stay finite and satisfy p² + q² = 4a².
        for (degrees in listOf("0.000001", "179.999999")) {
            val r = okValue(ShapeEngine.rhombusFromSideAngle(bd("1"), bd(degrees)))
            val p = quantity(r, "Diagonal across θ vertices (unit)")
            val q = quantity(r, "Diagonal across other vertices (unit)")
            assertTrue("$degrees° θ diagonal must be non-negative", p.signum() >= 0)
            assertTrue("$degrees° other diagonal must be non-negative", q.signum() >= 0)
            val sumSquares = p.multiply(p).add(q.multiply(q))
            assertClose(bd("4"), sumSquares, 1e-9, "$degrees° p² + q²")
        }
    }

    @Test fun rhombusRejects() {
        rejected(ShapeEngine.rhombusFromDiagonals(bd("0"), bd("8")), ErrorKind.InvalidInput, "zero diagonal")
        rejected(ShapeEngine.rhombusFromSideAngle(bd("5"), bd("180")), ErrorKind.Domain, "180°")
        rejected(ShapeEngine.rhombusFromSideAngle(bd("-5"), bd("60")), ErrorKind.InvalidInput, "negative side")
    }

    // -------------------------------------------------------------- trapezoid

    @Test fun trapezoidArea() {
        val r = okValue(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3")))
        exact("15", r.primary!!, "area")
        exact("5", quantity(r, "Midline (unit)"), "midline")
        assertTrue("perimeter unavailable without legs", r.unavailable.any { it.startsWith("Perimeter") })
    }

    @Test fun trapezoidWithLegs() {
        val r = okValue(ShapeEngine.trapezoid(bd("1"), bd("5"), bd("3"), bd("3"), bd("5")))
        exact("9", r.primary!!, "area")
        exact("14", quantity(r, "Perimeter (unit)"), "perimeter")
        assertTrue(r.unavailable.isEmpty())
        val oneLeg = okValue(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), bd("3")))
        assertTrue("one leg is not enough", oneLeg.unavailable.any { it.startsWith("Perimeter") })
    }

    @Test fun trapezoidRejectsLegsThatCannotSpanTheBaseDifference() {
        val result = ShapeEngine.trapezoid(bd("1"), bd("100"), bd("1"), bd("1"), bd("1"))
        val err = error(result)
        assertEquals(ErrorKind.Inconsistent, err.kind)
        assertTrue(err.message.contains("cannot span"))
    }

    @Test fun trapezoidRejectsLegCombinationsThatDoNotSpanExactly() {
        // Projections are 0 and 4, so the base difference can only be 4, not 2.
        val result = ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), bd("3"), bd("5"))
        val err = error(result)
        assertEquals(ErrorKind.Inconsistent, err.kind)
        assertTrue(err.message.contains("cannot span"))
        // Equal bases force equal signed projections (reach 4 vs 0): impossible too.
        val equalBases = ShapeEngine.trapezoid(bd("4"), bd("4"), bd("3"), bd("5"), bd("3"))
        assertEquals(ErrorKind.Inconsistent, error(equalBases).kind)
    }

    @Test fun trapezoidAcceptsLegsWhoseReachExactlySpansTheBases() {
        val r = okValue(ShapeEngine.trapezoid(bd("1"), bd("5"), bd("3"), bd("3"), bd("5")))
        exact("9", r.primary!!, "area")
        exact("14", quantity(r, "Perimeter (unit)"), "perimeter")
    }

    // ----------------------------------------------------------------- circle

    @Test fun circleRadiusTwo() {
        val r = okValue(ShapeEngine.circle(CircleMode.RADIUS, bd("2")))
        assertClose(Consts.PI.multiply(bd("4")), r.primary!!, message = "area = 4π")
        assertClose(Consts.PI.multiply(bd("4")), quantity(r, "Circumference (unit)"), message = "circumference = 4π")
        exact("4", quantity(r, "Diameter (unit)"), "diameter")
    }

    @Test fun circleDiameterPath() {
        val r = okValue(ShapeEngine.circle(CircleMode.DIAMETER, bd("4")))
        assertClose(Consts.PI.multiply(bd("4")), r.primary!!, message = "area = 4π")
        exact("2", quantity(r, "Radius (unit)"), "radius")
        assertClose(Consts.PI.multiply(bd("4")), quantity(r, "Circumference (unit)"), message = "circumference")
    }

    @Test fun circleCircumferencePath() {
        val c = Consts.PI.multiply(bd("4"))
        val r = okValue(ShapeEngine.circle(CircleMode.CIRCUMFERENCE, c))
        assertClose(Consts.PI.multiply(bd("4")), r.primary!!, message = "area")
        assertClose(bd("2"), quantity(r, "Radius (unit)"), message = "radius")
        assertClose(bd("4"), quantity(r, "Diameter (unit)"), message = "diameter")
    }

    @Test fun circleRejectsZero() {
        rejected(ShapeEngine.circle(CircleMode.RADIUS, bd("0")), ErrorKind.InvalidInput, "zero radius")
        rejected(ShapeEngine.circle(CircleMode.CIRCUMFERENCE, bd("-2")), ErrorKind.InvalidInput, "negative circumference")
    }

    // ------------------------------------------------------------- semicircle

    @Test fun semicircleRadiusTwo() {
        val r = okValue(ShapeEngine.semicircle(bd("2")))
        assertClose(Consts.PI.multiply(bd("2")), r.primary!!, message = "area = 2π")
        assertClose(Consts.PI.multiply(bd("2")), quantity(r, "Arc length (unit)"), message = "arc = 2π")
        assertClose(Consts.PI.multiply(bd("2")).add(bd("4")), quantity(r, "Perimeter (unit)"), message = "perimeter = 2π + 4")
    }

    // ---------------------------------------------------------------- ellipse

    @Test fun ellipseThreeByTwo() {
        val r = okValue(ShapeEngine.ellipse(bd("3"), bd("2")))
        assertClose(Consts.PI.multiply(bd("6")), r.primary!!, message = "area = 6π")
        val perimeter = quantity(r, "Perimeter (Ramanujan) (unit)")
        assertTrue(
            "perimeter $perimeter not within 1e-5 of 15.86543959",
            perimeter.subtract(bd("15.86543959")).abs().compareTo(bd("0.00001")) < 0,
        )
        val h = ((3.0 - 2.0) / (3.0 + 2.0)).pow(2.0)
        val expected = BigDecimal.valueOf(
            kotlin.math.PI * 5.0 * (1.0 + 3.0 * h / (10.0 + kotlin.math.sqrt(4.0 - 3.0 * h))),
        )
        assertClose(expected, perimeter, 1e-9, "Ramanujan II perimeter")
        assertClose(
            BigDecimal.valueOf(kotlin.math.sqrt(5.0) / 3.0),
            quantity(r, "Eccentricity"),
            1e-9,
            "eccentricity = √5/3",
        )
    }

    @Test fun ellipseSwappedAxesKeepMinorMajorRatio() {
        val swapped = okValue(ShapeEngine.ellipse(bd("2"), bd("3")))
        assertClose(
            BigDecimal.valueOf(kotlin.math.sqrt(5.0) / 3.0),
            quantity(swapped, "Eccentricity"),
            1e-9,
            "eccentricity with a < b",
        )
        assertTrue("step names minor/major", swapped.steps.any { it.contains("minor/major") })
        val normal = okValue(ShapeEngine.ellipse(bd("3"), bd("2")))
        assertEquals(0, quantity(swapped, "Perimeter (Ramanujan) (unit)").compareTo(quantity(normal, "Perimeter (Ramanujan) (unit)")))
    }

    // ----------------------------------------------------- regular polygon

    @Test fun regularHexagonFromSide() {
        val r = okValue(ShapeEngine.regularPolygonFromSide(6, bd("2")))
        assertClose(bd("6").multiply(sqrt3), r.primary!!, message = "area = 6√3")
        exact("12", quantity(r, "Perimeter (unit)"), "perimeter")
        assertClose(sqrt3, quantity(r, "Apothem (unit)"), message = "apothem = √3")
        exact("9", quantity(r, "Diagonals (count)"), "diagonals")
        exact("120", quantity(r, "Interior angle (°)"), "interior angle")
        exact("60", quantity(r, "Exterior angle (°)"), "exterior angle")
    }

    @Test fun regularHexagonFromCircumradius() {
        val r = okValue(ShapeEngine.regularPolygonFromCircumradius(6, bd("2")))
        assertClose(sqrt3, quantity(r, "Apothem (unit)"), message = "apothem")
        assertClose(bd("6").multiply(sqrt3), r.primary!!, message = "area = 6√3")
        assertClose(bd("12"), quantity(r, "Perimeter (unit)"), 1e-9, "perimeter")
        exact("2", quantity(r, "Circumradius (unit)"), "circumradius stays the input")
    }

    @Test fun regularPolygonRejectsTooFewSides() {
        rejected(ShapeEngine.regularPolygonFromSide(2, bd("1")), ErrorKind.Domain, "n = 2")
        rejected(ShapeEngine.regularPolygonFromCircumradius(0, bd("1")), ErrorKind.Domain, "n = 0")
        rejected(ShapeEngine.regularPolygonFromSide(6, bd("0")), ErrorKind.InvalidInput, "zero side")
    }

    @Test fun triangleShapeAreaCheckAgainstSides() {
        // 5-5-6 isosceles: height √(25 − 9) = 4, area 12, apex angle acos(14/50).
        val r = okValue(ShapeEngine.triangleThreeSides(bd("5"), bd("5"), bd("6")))
        exact("12", r.primary!!, "area")
        assertClose(
            BigDecimal.valueOf(Math.toDegrees(kotlin.math.acos(0.28))),
            quantity(r, "Angle C (opposite c) (°)"),
            1e-9,
            "apex angle",
        )
    }

    // -------------------------------------------------------------- validation

    @Test fun zeroAndNegativeDimensionsRejectedEverywhere() {
        rejected(ShapeEngine.square(bd("0")), ErrorKind.InvalidInput, "square 0")
        rejected(ShapeEngine.square(bd("-3")), ErrorKind.InvalidInput, "square -3")
        rejected(ShapeEngine.rectangle(bd("0"), bd("4")), ErrorKind.InvalidInput, "rectangle 0")
        rejected(ShapeEngine.rectangle(bd("3"), bd("-4")), ErrorKind.InvalidInput, "rectangle -4")
        rejected(ShapeEngine.triangleBaseHeight(bd("0"), bd("4")), ErrorKind.InvalidInput, "triangle 0 base")
        rejected(ShapeEngine.triangleBaseHeight(bd("6"), bd("-4")), ErrorKind.InvalidInput, "triangle -4 height")
        rejected(ShapeEngine.triangleThreeSides(bd("0"), bd("4"), bd("5")), ErrorKind.InvalidInput, "zero side")
        rejected(ShapeEngine.equilateralTriangle(bd("0")), ErrorKind.InvalidInput, "equilateral 0")
        rejected(ShapeEngine.parallelogram(bd("0"), bd("3")), ErrorKind.InvalidInput, "parallelogram 0")
        rejected(ShapeEngine.rhombusFromDiagonals(bd("6"), bd("0")), ErrorKind.InvalidInput, "rhombus 0")
        rejected(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("0")), ErrorKind.InvalidInput, "trapezoid 0 height")
        rejected(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), bd("-1")), ErrorKind.InvalidInput, "negative leg")
        rejected(ShapeEngine.circle(CircleMode.RADIUS, bd("0")), ErrorKind.InvalidInput, "circle 0")
        rejected(ShapeEngine.circle(CircleMode.DIAMETER, bd("-4")), ErrorKind.InvalidInput, "circle -4")
        rejected(ShapeEngine.semicircle(bd("0")), ErrorKind.InvalidInput, "semicircle 0")
        rejected(ShapeEngine.ellipse(bd("0"), bd("2")), ErrorKind.InvalidInput, "ellipse 0")
        rejected(ShapeEngine.ellipse(bd("3"), bd("-2")), ErrorKind.InvalidInput, "ellipse -2")
        rejected(ShapeEngine.regularPolygonFromSide(4, bd("0")), ErrorKind.InvalidInput, "polygon 0")
        rejected(ShapeEngine.regularPolygonFromCircumradius(4, bd("-1")), ErrorKind.InvalidInput, "polygon -1")
    }

    @Test fun everyShapeProducesSteps() {
        val results = listOf(
            ShapeEngine.square(bd("3")),
            ShapeEngine.rectangle(bd("3"), bd("4")),
            ShapeEngine.triangleBaseHeight(bd("6"), bd("4")),
            ShapeEngine.triangleThreeSides(bd("3"), bd("4"), bd("5")),
            ShapeEngine.triangleTwoSidesAngle(bd("3"), bd("4"), bd("60")),
            ShapeEngine.equilateralTriangle(bd("2")),
            ShapeEngine.parallelogram(bd("5"), bd("3"), bd("4")),
            ShapeEngine.rhombusFromDiagonals(bd("6"), bd("8")),
            ShapeEngine.rhombusFromSideAngle(bd("5"), bd("60")),
            ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3")),
            ShapeEngine.circle(CircleMode.RADIUS, bd("2")),
            ShapeEngine.semicircle(bd("2")),
            ShapeEngine.ellipse(bd("3"), bd("2")),
            ShapeEngine.regularPolygonFromSide(5, bd("2")),
            ShapeEngine.regularPolygonFromCircumradius(5, bd("2")),
        )
        results.forEachIndexed { index, value ->
            val r = okValue(value)
            assertTrue("shape #$index has no steps", r.steps.isNotEmpty())
            assertTrue("shape #$index has empty steps", r.steps.all { it.isNotBlank() })
            assertTrue("shape #$index has no primary", r.primary != null)
        }
    }

    @Test fun labelConventionsUseUnitPlaceholder() {
        val r = okValue(ShapeEngine.circle(CircleMode.RADIUS, bd("1")))
        assertTrue(
            "labels should use the 'unit' placeholder: ${r.quantities.map { it.first }}",
            r.quantities.all { it.first.contains("unit") || it.first.contains("°") || it.first.contains("count") },
        )
    }

    @Test fun nearDegenerateTriangleKeepsHeronPrecision() {
        // 1 + 1 > 2 − 1e−33 by a hair; the true area is √(1e−33), not √2·1e−16.5.
        val r = okValue(ShapeEngine.triangleThreeSides(bd("1"), bd("1"), bd("1.999999999999999999999999999999999")))
        assertClose(
            bd("3.162277660168379331998893544432717e-17"),
            r.primary!!,
            1e-9,
            "area of nearly degenerate triangle",
        )
        // The stable half-angle form keeps the tiny angles non-zero and relative:
        // A = B is about 1.8e-15 degrees, C = 180 - A - B (not collapsed 0/180).
        val angleA = quantity(r, "Angle A (opposite a) (°)")
        assertTrue("tiny angle A stays positive: $angleA", angleA.signum() > 0)
        assertTrue("tiny angle A below 1e-12: $angleA", angleA.compareTo(bd("1e-12")) < 0)
        val angleC = quantity(r, "Angle C (opposite c) (°)")
        assertTrue("angle C below 180: $angleC", angleC.compareTo(bd("180")) < 0)
        assertTrue("angle C above 180-1e-12: $angleC", angleC.compareTo(bd("179.999999999999")) > 0)
    }

    @Test fun rectangleDiagonalExtremeMagnitudes() {
        val huge = okValue(ShapeEngine.rectangle(bd("1e400"), bd("1e400")))
        assertClose(
            bd("1.414213562373095048801688724209698e400"),
            quantity(huge, "Diagonal (unit)"),
            1e-9,
            "diagonal outside double range",
        )
        val tiny = okValue(ShapeEngine.rectangle(bd("1e-400"), bd("1e-400")))
        val tinyExpected = bd("1.414213562373095048801688724209698e-400")
        val tinyDiagonal = quantity(tiny, "Diagonal (unit)")
        val tinyRelative = tinyDiagonal.subtract(tinyExpected).abs().divide(tinyExpected, MathContext(20))
        assertTrue(
            "diagonal below double range: expected ≈ $tinyExpected, was $tinyDiagonal",
            tinyRelative.toDouble() < 1e-9,
        )
    }

    @Test fun trapezoidLegShorterThanHeightRejected() {
        rejected(
            ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), bd("2")),
            ErrorKind.Inconsistent,
            "leg 1 shorter than height",
        )
        rejected(
            ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), null, bd("2.9")),
            ErrorKind.Inconsistent,
            "leg 2 shorter than height",
        )
    }

    @Test fun fieldsMatchDefaultModes() {
        assertEquals(
            listOf("sideA", "sideB", "sideC"),
            ShapeEngine.fields(ShapeKind.TRIANGLE).map { it.id },
        )
        assertEquals(
            listOf("diagP", "diagQ"),
            ShapeEngine.fields(ShapeKind.RHOMBUS).map { it.id },
        )
    }
}
