package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Static DC behavior of capacitors, inductors, meters, and lamps. */
class DcSolverNewComponentsTest {

    private fun example(id: String): CircuitExamples.Example =
        CircuitExamples.byId(id) ?: error("there is no sample called $id")

    private fun solve(circuit: Circuit): DcSolution {
        val result = DcSolver.solve(circuit)
        assertTrue(
            "the circuit should be solved: ${(result as? CalcResult.Err)?.error?.message.orEmpty()}",
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value
    }

    private fun failure(circuit: Circuit): CalcResult.Err {
        val result = DcSolver.solve(circuit)
        assertTrue("the circuit should be refused", result is CalcResult.Err)
        return result as CalcResult.Err
    }

    private fun assertClose(expected: Double, actual: Double, tolerance: Double = 1e-9) {
        assertEquals(expected, actual, tolerance)
    }

    private fun assertFinite(solution: DcSolution) {
        assertTrue(solution.nodeVoltages.values.all { it.isFinite() })
        assertTrue(solution.sourceCurrents.values.all { it.isFinite() })
        assertTrue(solution.totalSourceCurrent.isFinite())
        assertTrue(solution.totalPowerSupplied.isFinite())
        assertTrue(solution.totalPowerDissipated.isFinite())
        assertTrue(solution.powerBalance.isFinite())
        assertTrue(solution.equivalentResistance?.isFinite() != false)
        for (result in solution.components.values) {
            assertTrue("${result.componentId} voltage", result.voltage.isFinite())
            assertTrue("${result.componentId} current", result.current.isFinite())
            assertTrue("${result.componentId} power", result.power.isFinite())
        }
    }

    @Test fun capacitorAcrossResistorIsOpenAndDoesNotChangeTheAnswer() {
        val solution = solve(example("capacitor-dc").circuit)
        assertClose(0.12, solution.totalSourceCurrent, 1e-12)
        assertClose(100.0, solution.equivalentResistance!!, 1e-6)
        assertClose(1.44, solution.totalPowerDissipated)
        val capacitor = solution.components.getValue("C1")
        assertClose(12.0, capacitor.voltage)
        assertClose(0.0, capacitor.current)
        assertClose(0.0, capacitor.power)
        assertFinite(solution)
    }

    @Test fun openOnlySourceCircuitHasNoEquivalentResistance() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent("V1", ComponentKind.VOLTAGE_SOURCE, "V1", voltage = BigDecimal("12")),
                CircuitComponent("C1", ComponentKind.CAPACITOR, "C1", capacitance = BigDecimal("0.0001")),
                CircuitComponent("GND", ComponentKind.GROUND, "GND"),
            ),
            wires = listOf(
                CircuitWire("w1", TerminalRef("V1", 0), TerminalRef("C1", 0)),
                CircuitWire("w2", TerminalRef("C1", 1), TerminalRef("V1", 1)),
                CircuitWire("w3", TerminalRef("V1", 1), TerminalRef("GND", 0)),
            ),
        )
        val solution = solve(circuit)
        assertClose(0.0, solution.totalSourceCurrent)
        assertNull("an open circuit has no finite equivalent resistance", solution.equivalentResistance)
        assertClose(12.0, solution.components.getValue("C1").voltage)
        assertFinite(solution)
    }

    @Test fun inductorInSeriesIsAnIdealShort() {
        val solution = solve(example("inductor-dc").circuit)
        assertClose(0.12, solution.totalSourceCurrent, 1e-12)
        assertClose(100.0, solution.equivalentResistance!!, 1e-6)
        val inductor = solution.components.getValue("L1")
        assertClose(0.12, inductor.current, 1e-12)
        assertClose(0.0, inductor.voltage)
        assertClose(0.0, inductor.power)
        assertClose(0.0, solution.powerBalance)
        assertFinite(solution)
    }

    @Test fun everyConstrainedBranchUsesItsOwnColumn() {
        val original = example("inductor-dc").circuit
        val ammeter = CircuitComponent("A1", ComponentKind.AMMETER, "A1", x = 150.0, y = 5.0)
        val circuit = original.copy(
            components = original.components + ammeter,
            wires = original.wires.map { wire ->
                if (wire.id == "w3") {
                    CircuitWire("w3", wire.from, TerminalRef("A1", 0))
                } else {
                    wire
                }
            } + CircuitWire("w7", TerminalRef("A1", 1), TerminalRef("V1", 1)),
        )
        val solution = solve(circuit)
        assertClose(0.12, solution.components.getValue("R1").current, 1e-12)
        assertClose(0.12, solution.components.getValue("L1").current, 1e-12)
        assertClose(0.12, solution.components.getValue("A1").current, 1e-12)
        assertClose(0.0, solution.components.getValue("A1").voltage)
        assertClose(0.0, solution.powerBalance)
        assertFinite(solution)
    }

    @Test fun metersMeasureTheLampWithoutLoadingIt() {
        val solution = solve(example("meters-lamp").circuit)
        assertClose(0.1, solution.totalSourceCurrent, 1e-12)
        assertClose(120.0, solution.equivalentResistance!!, 1e-6)
        val lamp = solution.components.getValue("LMP1")
        assertClose(12.0, lamp.voltage)
        assertClose(0.1, lamp.current, 1e-12)
        assertClose(1.2, lamp.power)
        assertClose(1.2, solution.totalPowerDissipated)
        val ammeter = solution.components.getValue("A1")
        assertClose(0.1, ammeter.current, 1e-12)
        assertClose(0.0, ammeter.voltage)
        val voltmeter = solution.components.getValue("VM1")
        assertClose(12.0, voltmeter.voltage)
        assertClose(0.0, voltmeter.current)
        assertClose(0.0, solution.powerBalance)
        assertFinite(solution)
    }

    @Test fun missingNonPositiveAndNonFiniteReactiveValuesAreRefused() {
        for (kind in listOf(ComponentKind.CAPACITOR, ComponentKind.INDUCTOR)) {
            val original = example(if (kind == ComponentKind.CAPACITOR) "capacitor-dc" else "inductor-dc").circuit
            val componentId = if (kind == ComponentKind.CAPACITOR) "C1" else "L1"
            val values = listOf(null, BigDecimal.ZERO, BigDecimal("-1"), BigDecimal("1e400"))
            for (value in values) {
                val circuit = original.copy(
                    components = original.components.map { component ->
                        if (component.id != componentId) component else when (kind) {
                            ComponentKind.CAPACITOR -> component.copy(capacitance = value)
                            ComponentKind.INDUCTOR -> component.copy(inductance = value)
                            else -> component
                        }
                    },
                )
                val error = failure(circuit).error
                assertEquals(ErrorKind.InvalidInput, error.kind)
                assertTrue("the part is named: ${error.message}", error.message.contains(componentId))
                assertFalse(error.message.contains("NaN"))
                assertFalse(error.message.contains("Infinity"))
            }
        }
    }

    @Test fun idealShortWithBothTerminalsInOneNodeIsRejected() {
        for (kind in listOf(ComponentKind.INDUCTOR, ComponentKind.AMMETER)) {
            val short = CircuitComponent(
                "X1",
                kind,
                "X1",
                capacitance = if (kind == ComponentKind.CAPACITOR) BigDecimal.ONE else null,
                inductance = if (kind == ComponentKind.INDUCTOR) BigDecimal("0.01") else null,
            )
            val circuit = Circuit(
                components = listOf(
                    CircuitComponent("V1", ComponentKind.VOLTAGE_SOURCE, "V1", voltage = BigDecimal("12")),
                    short,
                    CircuitComponent("GND", ComponentKind.GROUND, "GND"),
                ),
                wires = listOf(
                    CircuitWire("w1", TerminalRef("V1", 0), TerminalRef("X1", 0)),
                    CircuitWire("w2", TerminalRef("V1", 0), TerminalRef("X1", 1)),
                    CircuitWire("w3", TerminalRef("V1", 1), TerminalRef("GND", 0)),
                ),
            )
            val error = failure(circuit).error
            assertEquals(ErrorKind.Inconsistent, error.kind)
            assertTrue(error.message.contains("X1"))
            assertFalse(error.message.contains("NaN"))
        }
    }

    @Test fun numericOverflowIsAnErrorNotAnInfiniteResult() {
        val overflowingPower = Circuit(
            components = listOf(
                CircuitComponent("V1", ComponentKind.VOLTAGE_SOURCE, "V1", voltage = BigDecimal("1e308")),
                CircuitComponent("R1", ComponentKind.RESISTOR, "R1", resistance = BigDecimal.ONE),
                CircuitComponent("GND", ComponentKind.GROUND, "GND"),
            ),
            wires = listOf(
                CircuitWire("w1", TerminalRef("V1", 0), TerminalRef("R1", 0)),
                CircuitWire("w2", TerminalRef("R1", 1), TerminalRef("V1", 1)),
                CircuitWire("w3", TerminalRef("V1", 1), TerminalRef("GND", 0)),
            ),
        )
        assertEquals(ErrorKind.Overflow, failure(overflowingPower).error.kind)

        val overflowingConductance = overflowingPower.copy(
            components = overflowingPower.components.map {
                if (it.id == "R1") it.copy(resistance = BigDecimal("1e-320")) else it
            },
        )
        assertEquals(ErrorKind.Overflow, failure(overflowingConductance).error.kind)
    }

    @Test fun linearSolverRejectsMalformedOrNonFiniteSystems() {
        assertNull(DcSolver.solveLinear(Array(1) { DoubleArray(2) }, DoubleArray(1)))
        assertNull(DcSolver.solveLinear(arrayOf(doubleArrayOf(Double.NaN)), doubleArrayOf(1.0)))
        assertNull(DcSolver.solveLinear(arrayOf(doubleArrayOf(1.0)), doubleArrayOf(Double.POSITIVE_INFINITY)))
        assertNotNull(DcSolver.solveLinear(arrayOf(doubleArrayOf(1.0)), doubleArrayOf(2.0)))
    }

    @Test fun everyExampleReturnsOnlyFiniteValues() {
        for (example in CircuitExamples.all) {
            assertFinite(solve(example.circuit))
        }
    }
}
