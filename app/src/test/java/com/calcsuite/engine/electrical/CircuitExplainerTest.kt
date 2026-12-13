package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The explanation of a circuit.
 *
 * The explanation has to describe the circuit that was actually solved, with
 * the numbers that were actually found. These tests check that the working
 * it shows is the working of the circuit in front of the user, and not a
 * fixed text.
 */
class CircuitExplainerTest {

    private fun example(id: String): CircuitExamples.Example =
        CircuitExamples.byId(id) ?: error("there is no sample called $id")

    private fun explain(example: CircuitExamples.Example): Pair<DcSolution, CircuitExplanation> {
        val result = DcSolver.solve(example.circuit)
        assertTrue("the sample should be solved", result is CalcResult.Ok)
        val solution = (result as CalcResult.Ok).value
        val explanation = CircuitExplainer.explain(
            example.circuit,
            solution,
            CircuitTopology(example.circuit),
        )
        return solution to explanation
    }

    @Test fun theExplanationNamesTheCurrentTheSolverFound() {
        val example = example("series")
        val (solution, explanation) = explain(example)
        assertTrue(
            "the explanation names the current: ${explanation.value}",
            explanation.value.contains(CircuitExplainer.number(solution.totalSourceCurrent)),
        )
    }

    @Test fun theExplanationNamesTheResistanceTheSourceSees() {
        val example = example("series")
        val (solution, explanation) = explain(example)
        assertTrue(
            "the explanation names the resistance: ${explanation.value}",
            explanation.value.contains(CircuitExplainer.number(solution.equivalentResistance!!)),
        )
    }

    @Test fun theWorkingShowsTheRealValuesOfTheParts() {
        val example = example("series")
        val (_, explanation) = explain(example)
        val text = explanation.steps.joinToString(" ") { step ->
            listOfNotNull(step.title, step.formula, step.substitution, step.calculation, step.result)
                .joinToString(" ")
        }
        assertTrue("the 100 ohm part is named: $text", text.contains("100"))
        assertTrue("the 200 ohm part is named: $text", text.contains("200"))
        assertTrue("the 12 V source is named: $text", text.contains("12"))
    }

    @Test fun theReductionNamesThePartsThatWereCombined() {
        val example = example("series")
        val (_, explanation) = explain(example)
        val reduction = explanation.steps.firstOrNull { step -> step.title.contains("R1") }
        assertTrue(
            "the first step names R1: ${explanation.steps.map { it.title }}",
            reduction != null,
        )
        assertTrue(
            "the first step names R2 as well: ${reduction!!.title}",
            reduction.title.contains("R2"),
        )
        assertTrue(
            "the step says they are in series: ${reduction.title}",
            reduction.title.contains("in series"),
        )
    }

    @Test fun theParallelSampleIsReducedAsParallel() {
        val example = example("parallel")
        val (_, explanation) = explain(example)
        val reduction = explanation.steps.firstOrNull { step -> step.title.contains("R1") }
        assertTrue("the reduction is shown", reduction != null)
        assertTrue(
            "the parts are said to be in parallel: ${reduction!!.title}",
            reduction.title.contains("in parallel"),
        )
    }

    @Test fun theReducedCurrentNoteMatchesSeriesAndParallelReductions() {
        // Series sample: the delivered current does flow through every part.
        val (_, series) = explain(example("series"))
        assertTrue(
            "series note: " + series.steps.last().note,
            series.steps.last().note!!.contains("series path"),
        )
        // Parallel sample: the delivered current splits between branches,
        // so the series-path sentence must not be used.
        val (_, parallel) = explain(example("parallel"))
        assertEquals(
            "parallel note",
            "This is the current that is shared between the branches.",
            parallel.steps.last().note,
        )
    }

    @Test fun aSwitchExplanationNoteMatchesItsState() {
        val (solution, _) = explain(example("switch"))
        val switch = example("switch").circuit.of(ComponentKind.SWITCH).first()
        val closed = CircuitExplainer.explainComponent(
            switch,
            solution.components.getValue(switch.id),
            solution,
        )
        assertTrue(
            "closed note: " + closed.note,
            closed.note!!.contains("closed") && !closed.note!!.contains("open switch breaks"),
        )
        val open = CircuitExplainer.explainComponent(
            switch.copy(switchClosed = false),
            solution.components.getValue(switch.id),
            solution,
        )
        assertTrue(
            "open note: " + open.note,
            open.note!!.contains("open switch breaks"),
        )
    }

    @Test fun scientificNotationUsesPointSeparatorsUnderAnyLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("de", "DE"))
            assertEquals("1.234567E+06", CircuitExplainer.number(1234567.0))
            assertEquals("0.12", CircuitExplainer.number(0.12))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun theWorkingHasAFormulaAndItsVariables() {
        val example = example("battery")
        val (_, explanation) = explain(example)
        assertTrue("there is a formula", explanation.formula.isNotBlank())
        assertTrue("there are variables", explanation.variables.isNotEmpty())
        val symbols = explanation.variables.map { it.symbol }
        assertTrue("the voltage is a variable: $symbols", symbols.contains("V"))
        assertTrue("the current is a variable: $symbols", symbols.contains("I"))
        for (variable in explanation.variables) {
            assertTrue(
                "the variable ${variable.symbol} says what it stands for",
                variable.meaning.isNotBlank(),
            )
            assertTrue(
                "the variable ${variable.symbol} says what it was used as",
                variable.value.isNotBlank(),
            )
        }
    }

    @Test fun thereIsACheckThatHolds() {
        for (id in listOf("battery", "series", "parallel", "mixed")) {
            val example = example(id)
            val (_, explanation) = explain(example)
            assertTrue("there are checks for $id", explanation.checks.isNotEmpty())
            for (check in explanation.checks) {
                assertTrue("the check has a title", check.title.isNotBlank())
                assertTrue("the check has a result", !check.result.isNullOrBlank())
            }
        }
    }

    @Test fun parallelBranchesAreNotSummedAsASeriesKvlLoop() {
        val (_, explanation) = explain(example("parallel"))
        assertTrue(
            "parallel branches must not get a false series-loop KVL check",
            explanation.checks.none { it.title == "The voltage drops add up to the source" },
        )
        assertTrue(explanation.checks.none { it.result?.contains("-12") == true })
    }

    @Test fun aSingleSeriesLoopStillGetsAKvlCheck() {
        val (_, explanation) = explain(example("series"))
        val kvl = explanation.checks.first { it.title == "The voltage drops add up to the source" }
        assertTrue("the series-loop drops reconcile: ${kvl.result}", kvl.result!!.contains("0 V"))
    }

    @Test fun closedSwitchCurrentMakesTheKclCheckBalance() {
        val (_, explanation) = explain(example("switch"))
        val kcl = explanation.checks.first { it.title == "The current balances at every point" }
        assertTrue("the switch current is included: ${kcl.result}", kcl.result!!.contains("0 A"))
    }

    @Test fun theExplanationSaysWhyItApplies() {
        val example = example("series")
        val (_, explanation) = explain(example)
        assertTrue("there is a reason", explanation.why.isNotBlank())
        assertTrue(
            "the reason mentions the method: ${explanation.why}",
            explanation.why.contains("series") || explanation.why.contains("nodal"),
        )
    }

    @Test fun theExplanationOfAPartUsesItsOwnNumbers() {
        val example = example("mixed")
        val (solution, _) = explain(example)
        val topology = CircuitTopology(example.circuit)
        val resistor = example.circuit.component("R2")!!
        val result = solution.components.getValue("R2")
        val component = CircuitExplainer.explainComponent(resistor, result, solution)
        assertEquals("R2", component.label)
        assertTrue(
            "the voltage is the one that was found: ${component.voltage}",
            component.voltage.contains(CircuitExplainer.number(result.voltage)),
        )
        assertTrue(
            "the current is the one that was found: ${component.current}",
            component.current.contains(CircuitExplainer.number(result.current)),
        )
        assertTrue(
            "the power is the one that was found: ${component.power}",
            component.power.contains(CircuitExplainer.number(result.power)),
        )
        assertTrue("there is a formula", component.formula.isNotBlank())
        assertTrue("there is a note", component.note.isNotBlank())
        // The topology is built so that the part can be found in it.
        assertTrue(
            "the part is in the topology",
            topology.terminalsIn(topology.nodeOf(resistor.terminals.first())!!).isNotEmpty(),
        )
    }

    @Test fun aSourceIsExplainedAsSupplyingPower() {
        val example = example("battery")
        val (solution, _) = explain(example)
        val source = example.circuit.of(ComponentKind.VOLTAGE_SOURCE).first()
        val result = solution.components.getValue(source.id)
        val component = CircuitExplainer.explainComponent(source, result, solution)
        assertTrue(
            "the explanation mentions the power it supplies: ${component.steps.joinToString(" ")}",
            component.steps.joinToString(" ") { it.result.orEmpty() }
                .contains(CircuitExplainer.number(solution.totalPowerSupplied)),
        )
    }

    @Test fun eachSourceExplanationShowsItsOwnPowerNotTheTotal() {
        // Hand solution: the 12 V node is fixed by V1. R1 (100 ohm) takes
        // 0.12 A to ground. The V2 branch (6 V, R2 200 ohm) sits between the
        // 12 V node and V2's 6 V terminal, so (12-6)/200 = 0.03 A flows into
        // V2. V1 delivers (0.12+0.03) A = 0.15 A and 1.8 W; V2 absorbs
        // 6*0.03 = 0.18 W; together they supply 1.8 - 0.18 = 1.62 W, which
        // is exactly R1 (1.44 W) + R2 (0.18 W) dissipation.
        fun wire(id: String, from: String, fromIndex: Int, to: String, toIndex: Int) =
            CircuitWire(id, TerminalRef(from, fromIndex), TerminalRef(to, toIndex))
        val circuit = Circuit(
            components = listOf(
                CircuitComponent("V1", ComponentKind.VOLTAGE_SOURCE, "V1", voltage = java.math.BigDecimal("12")),
                CircuitComponent("R1", ComponentKind.RESISTOR, "R1", resistance = java.math.BigDecimal("100")),
                CircuitComponent("R2", ComponentKind.RESISTOR, "R2", resistance = java.math.BigDecimal("200")),
                CircuitComponent("V2", ComponentKind.VOLTAGE_SOURCE, "V2", voltage = java.math.BigDecimal("6")),
                CircuitComponent("GND", ComponentKind.GROUND, "GND"),
            ),
            wires = listOf(
                wire("w1", "V1", 0, "R1", 0),
                wire("w2", "V1", 0, "R2", 0),
                wire("w3", "R1", 1, "GND", 0),
                wire("w4", "R2", 1, "V2", 0),
                wire("w5", "V2", 1, "GND", 0),
                wire("w6", "V1", 1, "GND", 0),
            ),
        )
        val result = DcSolver.solve(circuit)
        assertTrue("the circuit should be solved", result is CalcResult.Ok)
        val solution = (result as CalcResult.Ok).value
        assertEquals("the sources together supply 1.62 W", 1.62, solution.totalPowerSupplied, 1e-9)
        for (id in listOf("V1", "V2")) {
            val source = circuit.component(id)!!
            val componentResult = solution.components.getValue(id)
            val component = CircuitExplainer.explainComponent(source, componentResult, solution)
            val step = component.steps.first { it.title == "The power it supplies" }
            assertEquals(
                id + " shows its own supplied power, not the circuit total",
                "= " + CircuitExplainer.number(-componentResult.power) + " W",
                step.result,
            )
        }
    }

    @Test fun theNumbersAreWrittenWithoutFalsePrecision() {
        // A number is written with the digits that matter and no more.
        assertEquals("0.12", CircuitExplainer.number(0.12))
        assertEquals("0", CircuitExplainer.number(0.0))
        assertEquals("?", CircuitExplainer.number(Double.NaN))
        assertEquals("?", CircuitExplainer.number(Double.POSITIVE_INFINITY))

        val written = CircuitExplainer.number(12.0 / 220.0)
        assertTrue("the number is written in full: $written", written.contains("."))
        val decimals = written.substringAfter(".").length
        assertTrue("there are no more than six decimals: $written", decimals <= 6)
        assertEquals(
            "the number is the right one to within what is written",
            12.0 / 220.0,
            written.toDouble(),
            1e-6,
        )
    }

    @Test fun everyCircuitExplanationStatesTheStaticDcScope() {
        val (_, explanation) = explain(example("battery"))
        assertEquals(STATIC_DC_SCOPE, explanation.scope)
        assertTrue(explanation.why.contains(STATIC_DC_SCOPE))
    }

    @Test fun mixedComponentCircuitsUseNodalAnalysisInsteadOfResistiveReduction() {
        for (id in listOf("capacitor-dc", "inductor-dc", "meters-lamp")) {
            val (_, explanation) = explain(example(id))
            assertTrue("$id uses nodal analysis", explanation.why.contains("nodal analysis"))
            assertTrue(
                "$id must not show a resistive reduction",
                explanation.steps.none { it.title.contains(" are in series") || it.title.contains(" are in parallel") },
            )
            assertTrue(explanation.steps.first().title.contains("nodal analysis"))
        }
    }

    @Test fun idealShortCurrentsAreIncludedInTheKclCheck() {
        for (id in listOf("inductor-dc", "meters-lamp")) {
            val (_, explanation) = explain(example(id))
            val kcl = explanation.checks.first { it.title == "The current balances at every point" }
            assertTrue("$id includes ideal-short currents: ${kcl.result}", kcl.result!!.contains("0 A"))
            assertTrue(kcl.note!!.contains("ideal-short"))
        }
    }

    @Test fun everyNewComponentHasASpecificDcExplanation() {
        for ((id, componentId) in listOf(
            "capacitor-dc" to "C1",
            "inductor-dc" to "L1",
            "meters-lamp" to "A1",
            "meters-lamp" to "VM1",
            "meters-lamp" to "LMP1",
        )) {
            val sample = example(id)
            val (solution, _) = explain(sample)
            val component = sample.circuit.component(componentId)!!
            val explanation = CircuitExplainer.explainComponent(
                component,
                solution.components.getValue(componentId),
                solution,
            )
            assertTrue("$componentId has a formula", explanation.formula.isNotBlank())
            assertTrue("$componentId has working", explanation.steps.isNotEmpty())
            assertTrue("$componentId has a limitation", explanation.note.isNotBlank())
            assertFalse(explanation.formula.contains("pending"))
            when (component.kind) {
                ComponentKind.CAPACITOR -> {
                    assertEquals("0.0001 F", explanation.capacitance)
                    assertTrue(explanation.formula.contains("I = 0"))
                }
                ComponentKind.INDUCTOR -> {
                    assertEquals("0.01 H", explanation.inductance)
                    assertTrue(explanation.formula.contains("v = L"))
                }
                ComponentKind.AMMETER -> assertTrue(explanation.note.contains("series"))
                ComponentKind.VOLTMETER -> assertTrue(explanation.note.contains("parallel"))
                ComponentKind.LAMP -> {
                    assertEquals("120 Ω", explanation.resistance)
                    assertTrue(explanation.note.contains("constant-resistance"))
                    assertTrue(explanation.power.contains("1.2"))
                }
                else -> Unit
            }
        }
    }
}
