package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.geometry.ShapeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Pure JVM checks for the five prose geometry steps. The engines stay pure and
 * keep their canonical English steps; only the prose ones carry a key, and
 * notation-only steps deliberately fall back to the English item at the seam.
 */
class GeometryStepProseTest {

    private fun steps(result: CalcResult<com.calcsuite.engine.geometry.ShapeResult>): List<String> =
        (result as CalcResult.Ok).value.steps

    private val twoSides by lazy {
        steps(ShapeEngine.triangleTwoSidesAngle(bd("3"), bd("4"), bd("90")))
    }
    private val rhombusDiagonals by lazy {
        steps(ShapeEngine.rhombusFromDiagonals(bd("6"), bd("8")))
    }
    private val rhombusSideAngle by lazy {
        steps(ShapeEngine.rhombusFromSideAngle(bd("5"), bd("60")))
    }

    @Test
    fun fiveProseStepsMapToRegisteredKeys() {
        val perimeter = twoSides.single { it.startsWith("Perimeter = a + b + c") }
        val pAngle = rhombusDiagonals.single { it.startsWith("Angle at the p-diagonal vertices") }
        val qAngle = rhombusDiagonals.single { it.startsWith("Angle at the q-diagonal vertices") }
        val longDiagonal = rhombusSideAngle.single { it.startsWith("Diagonal across the θ vertices") }
        val shortDiagonal = rhombusSideAngle.single { it.startsWith("Diagonal across the other vertices") }

        assertEquals(
            "explain_geometry_shape_triangle_two_sides_step_perimeter",
            GeometryExplanationProse.stepText(perimeter)!!.key,
        )
        assertEquals(2, GeometryExplanationProse.stepText(perimeter)!!.args.size)
        assertEquals(
            "explain_geometry_shape_rhombus_diagonals_step_angle_p",
            GeometryExplanationProse.stepText(pAngle)!!.key,
        )
        assertEquals(
            "explain_geometry_shape_rhombus_diagonals_step_angle_q",
            GeometryExplanationProse.stepText(qAngle)!!.key,
        )
        assertEquals(
            "explain_geometry_shape_rhombus_side_angle_step_long_diagonal",
            GeometryExplanationProse.stepText(longDiagonal)!!.key,
        )
        assertEquals(
            "explain_geometry_shape_rhombus_side_angle_step_short_diagonal",
            GeometryExplanationProse.stepText(shortDiagonal)!!.key,
        )
    }

    @Test
    fun notationStepsStayUntranslated() {
        val notation = twoSides.first { it.startsWith("Area = ") }
        assertNull(GeometryExplanationProse.stepText(notation))
        assertTrue(rhombusDiagonals.any { it.startsWith("Area = ") && GeometryExplanationProse.stepText(it) == null })
    }

    @Test
    fun existingValidationMappingIsUnchanged() {
        val note = "The diagonal s√2 is irrational; the displayed value is rounded."
        assertEquals(
            "explain_geometry_shape_square_validation_0",
            GeometryExplanationProse.text(note)!!.key,
        )
        assertNotNull(GeometryExplanationProse.text("π is used at 34-digit precision; displayed values are rounded."))
    }

    private fun bd(value: String): BigDecimal = BigDecimal(value)
}
