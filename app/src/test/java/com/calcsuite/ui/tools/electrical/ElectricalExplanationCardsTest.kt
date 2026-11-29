package com.calcsuite.ui.tools.electrical

import com.calcsuite.R
import com.calcsuite.engine.electrical.CalculatorResult
import com.calcsuite.engine.electrical.CircuitExplanation
import com.calcsuite.engine.electrical.ExplanationStep
import com.calcsuite.engine.electrical.FormulaVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure seams of the electrical adapter: which sections exist, in what order,
 * and which start open. Rendering is Compose; the rich step and variable
 * fields are guarded here so the migration cannot flatten them.
 */
class ElectricalExplanationCardsTest {

    private fun step(title: String) = ExplanationStep(
        title = title,
        formula = "I = V / R",
        substitution = "= 12 / 100",
        calculation = "= 0.12",
        result = "0.12 A",
        note = "Used in the next step.",
    )

    private val variable = FormulaVariable("R", "resistance", "100", "Ω")

    private val explanation = CircuitExplanation(
        title = "Circuit",
        value = "0.12 A",
        meaning = "The source supplies a current.",
        formula = "I = V / R",
        variables = listOf(variable),
        steps = listOf(step("The current through the circuit")),
        why = "Ohm's law applies to the resistor.",
        checkTitle = "Checks",
        checks = listOf(step("The current balances")),
    )

    @Test fun everyElectricalSectionAppearsInReadingOrder() {
        val specs = electricalSectionSpecs(
            explanation.formula,
            explanation.steps,
            explanation.why,
            explanation.checks,
        )
        assertEquals(
            listOf(
                ElectricalSectionKey.RESULT,
                ElectricalSectionKey.FORMULA,
                ElectricalSectionKey.STEPS,
                ElectricalSectionKey.WHY,
                ElectricalSectionKey.CHECKS,
            ),
            specs.map { it.key },
        )
        assertEquals(R.string.explain_result_and_meaning_title, specs[0].titleRes)
        assertEquals(R.string.explain_formula_and_variables_title, specs[1].titleRes)
        assertEquals(R.string.explain_step_by_step_calculation_title, specs[2].titleRes)
        assertEquals(R.string.explain_why_formula_applies_title, specs[3].titleRes)
        assertTrue("only the formula starts open", specs[1].initiallyExpanded)
        assertFalse(specs[0].initiallyExpanded)
        assertFalse(specs[2].initiallyExpanded)
        assertFalse(specs[3].initiallyExpanded)
        assertFalse(specs[4].initiallyExpanded)
    }

    @Test fun absentProseDoesNotCreateEmptySections() {
        val specs = electricalSectionSpecs("", emptyList(), "", emptyList())
        assertEquals(listOf(ElectricalSectionKey.RESULT), specs.map { it.key })
    }

    @Test fun eachOptionalSectionIsIndependent() {
        assertEquals(
            listOf(ElectricalSectionKey.RESULT, ElectricalSectionKey.FORMULA),
            electricalSectionSpecs("I = V / R", emptyList(), "", emptyList()).map { it.key },
        )
        assertEquals(
            listOf(ElectricalSectionKey.RESULT, ElectricalSectionKey.STEPS),
            electricalSectionSpecs("", explanation.steps, "", emptyList()).map { it.key },
        )
        assertEquals(
            listOf(ElectricalSectionKey.RESULT, ElectricalSectionKey.WHY),
            electricalSectionSpecs("", emptyList(), explanation.why, emptyList()).map { it.key },
        )
        assertEquals(
            listOf(ElectricalSectionKey.RESULT, ElectricalSectionKey.CHECKS),
            electricalSectionSpecs("", emptyList(), "", explanation.checks).map { it.key },
        )
    }

    @Test fun richStepAndVariableFieldsSurviveTheAdapterSeam() {
        val rich = explanation.steps.single()
        assertEquals("I = V / R", rich.formula)
        assertEquals("= 12 / 100", rich.substitution)
        assertEquals("= 0.12", rich.calculation)
        assertEquals("0.12 A", rich.result)
        assertEquals("Used in the next step.", rich.note)
        assertEquals("R", variable.symbol)
        assertEquals("resistance", variable.meaning)
        assertEquals("100", variable.value)
        assertEquals("Ω", variable.unit)
        assertEquals("Checks", explanation.checkTitle)
    }

    @Test fun calculatorResultsUseTheSameSectionMapping() {
        val result = CalculatorResult(
            title = "Voltage divider",
            headline = "4 V",
            variables = listOf(variable),
            steps = explanation.steps,
            why = explanation.why,
            checks = explanation.checks,
            formula = "Vout = Vin * R2 / (R1 + R2)",
        )
        val specs = electricalSectionSpecs(result.formula, result.steps, result.why, result.checks)
        assertEquals(5, specs.size)
        assertEquals(ElectricalSectionKey.FORMULA, specs[1].key)
    }
}
