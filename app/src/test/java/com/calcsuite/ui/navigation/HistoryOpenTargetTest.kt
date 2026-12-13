package com.calcsuite.ui.navigation

import com.calcsuite.data.ToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the history-entry -> screen mapping. No Compose, no device. */
class HistoryOpenTargetTest {

    @Test fun currentCalculatorIdsOpenTheCalculatorScreens() {
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId("calc.standard"))
        assertEquals(HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId("calc.scientific"))
    }

    @Test fun legacyCalculatorIdsOpenTheSameScreens() {
        for (id in listOf("calc", "calc.basic", "calculator", "calculator.standard", "main", "standard")) {
            assertEquals("'$id' should open the calculator", HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId(id))
        }
        for (id in listOf("scientific", "calc.sci", "calculator.scientific")) {
            assertEquals("'$id' should open scientific", HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId(id))
        }
    }

    @Test fun separatorAndCaseVariantsStillResolve() {
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId(" CALC.STANDARD "))
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId("calc_standard"))
        assertEquals(HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId("Calc-Scientific"))
    }

    @Test fun otherIdsKeepTheToolHostRouteAndTheExactStoredId() {
        for (id in listOf(
            "finance.tip", "convert.temperature", "algebra.calculus", "other.ohms_law",
            "not.in.this.build", "", "calc.derivative",
        )) {
            val target = HistoryOpenTarget.forToolId(id)
            assertTrue("'$id' must stay a tool", target is HistoryOpenTarget.Tool)
            assertEquals(id, (target as HistoryOpenTarget.Tool).toolId)
        }
    }

    @Test fun aiSolveEntriesOpenTheAiSolver() {
        // 27-F1: ai.solve history entries must not dead-end at the tool host.
        assertEquals(HistoryOpenTarget.AiSolver, HistoryOpenTarget.forToolId("ai.solve"))
        assertEquals(HistoryOpenTarget.AiSolver, HistoryOpenTarget.forToolId("AI.SOLVE"))
    }

    @Test fun noRegisteredToolIsRedirectedToACalculatorScreen() {
        for (tool in ToolRegistry.all) {
            val target = HistoryOpenTarget.forToolId(tool.id)
            assertTrue(
                "${tool.id} is a tool and must not be mapped to a calculator screen",
                target is HistoryOpenTarget.Tool,
            )
        }
    }
}
