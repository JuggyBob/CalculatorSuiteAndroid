package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Batch D AI hand-over regressions: 25-F6..F12 (open-in-tool destinations). */
class ToolDestinationsTest {

    private fun dest(aiToolId: String, arguments: Map<String, String>): ToolDestination {
        val destination = ToolDestinations.forAiTool(aiToolId, arguments)
        assertNotNull("no destination for $aiToolId", destination)
        return destination!!
    }

    @Test fun odeConditionUsesTheDependentVariable() {
        // 25-F6: y(0) = 1, never x(0) = 1.
        val d = dest(
            "calculus.ode",
            mapOf(
                "equation" to "dy/dx = 2y", "variable" to "x",
                "initialPoint" to "0", "initialValue" to "1",
            ),
        )
        assertEquals("y(0) = 1", d.values["condition"])
    }

    @Test fun gcfNumbersBecomeTheInputField() {
        // 25-F7: the screen reads one input field.
        val d = dest("algebra.gcf", mapOf("first" to "36", "second" to "24"))
        assertEquals("algebra.gcf_lcm", d.toolId)
        assertEquals("36, 24", d.values["input"])
    }

    @Test fun rootsIntervalMapsToLimits() {
        // 25-F8: from/to land in lowerLimit/upperLimit.
        val d = dest(
            "calculus.roots",
            mapOf("expression" to "x^2 - 4", "from" to "-10", "to" to "10"),
        )
        assertEquals("-10", d.values["lowerLimit"])
        assertEquals("10", d.values["upperLimit"])
    }

    @Test fun complexPointPairIsSplit() {
        // 25-F9.
        val d = dest(
            "advanced.complex",
            mapOf("expression" to "z^2", "point" to "1, 1"),
        )
        assertEquals("1", d.values["pointReal"])
        assertEquals("1", d.values["pointImag"])
    }

    @Test fun partialOpensPartialWithBothVariables() {
        // 25-F10.
        val d = dest(
            "calculus.partial",
            mapOf(
                "expression" to "x^2 + y^2", "variable" to "x",
                "secondVariable" to "y", "order" to "1",
            ),
        )
        assertEquals("calculus.multivariable", d.toolId)
        assertEquals("x, y", d.values["variablesText"])
        assertEquals("PARTIAL", d.values["operation"])
        assertEquals("y", d.values["secondVariable"])
    }

    @Test fun pdeKindBoundaryAndSourceAreCarried() {
        // 25-F11.
        val d = dest(
            "advanced.pde",
            mapOf(
                "equation" to "poisson", "boundary" to "0",
                "source" to "x^2", "length" to "1",
            ),
        )
        assertEquals("poisson", d.values["kindName"])
        assertEquals("0", d.values["boundaryText"])
        assertEquals("x^2", d.values["sourceText"])
    }

    @Test fun fourierPeriodAndHarmonicsAreCarried() {
        // 25-F11 (Fourier half).
        val d = dest(
            "advanced.fourier",
            mapOf("expression" to "sin(x)", "from" to "0", "to" to "3.14159"),
        )
        assertEquals("3.14159", d.values["period"])
        assertEquals("8", d.values["harmonics"])
    }

    @Test fun projectionOpensItsSectionWithItsVectors() {
        // 25-F12.
        val d = dest(
            "advanced.linear_algebra",
            mapOf(
                "operation" to "projection",
                "firstVector" to "3, 4", "secondVector" to "1, 0",
            ),
        )
        assertEquals("Projections and least squares", d.values["section"])
        assertEquals("3, 4", d.values["target"])
        assertEquals("1, 0", d.values["basis"])
    }

    @Test fun leastSquaresOpensItsSectionWithPointsAndRightHandSide() {
        // 25-F12 (least squares half).
        val d = dest(
            "advanced.linear_algebra",
            mapOf(
                "operation" to "least_squares", "points" to "0,1; 1,3; 2,5",
            ),
        )
        assertEquals("Projections and least squares", d.values["section"])
        assertEquals("0,1; 1,3; 2,5", d.values["data"])
        assertEquals("1, 3, 5", d.values["right"])
    }

    @Test fun unknownAiToolHasNoDestination() {
        assertNull(ToolDestinations.forAiTool("nope.tool", mapOf("expression" to "x")))
    }
}
