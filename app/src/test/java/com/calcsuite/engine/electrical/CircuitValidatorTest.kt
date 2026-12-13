package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * The four states a circuit can stand in.
 *
 * Each of them needs something different from the user, so they have to be
 * told apart and the message has to say what to do.
 */
class CircuitValidatorTest {

    private fun component(
        id: String,
        kind: ComponentKind,
        resistance: String? = null,
        voltage: String? = null,
    ) = CircuitComponent(
        id = id,
        kind = kind,
        label = id,
        resistance = resistance?.let { BigDecimal(it) },
        voltage = voltage?.let { BigDecimal(it) },
    )

    private fun wire(id: String, from: String, fromIndex: Int, to: String, toIndex: Int) =
        CircuitWire(id, TerminalRef(from, fromIndex), TerminalRef(to, toIndex))

    private fun goodCircuit() = Circuit(
        components = listOf(
            component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
            component("R1", ComponentKind.RESISTOR, resistance = "100"),
            component("GND", ComponentKind.GROUND),
        ),
        wires = listOf(
            wire("w1", "V1", 0, "R1", 0),
            wire("w2", "R1", 1, "V1", 1),
            wire("w3", "V1", 1, "GND", 0),
        ),
    )

    @Test fun anEmptyCircuitIsEmpty() {
        val assessment = CircuitValidator.assess(Circuit())
        assertEquals(CircuitState.EMPTY, assessment.state)
        assertNotNull("there is a message", assessment.message)
        assertNotNull("there is a suggestion", assessment.suggestion)
        assertNull("there is no solution", assessment.solution)
    }

    @Test fun aFinishedCircuitIsSolved() {
        val assessment = CircuitValidator.assess(goodCircuit())
        assertEquals(CircuitState.SOLVED, assessment.state)
        assertTrue("the circuit is solved", assessment.isSolved)
        assertNotNull("there is a solution", assessment.solution)
        assertNotNull("there is an explanation", assessment.explanation)
    }

    @Test fun aCircuitWithNoGroundIsIncomplete() {
        val circuit = goodCircuit().let { original ->
            original.copy(
                components = original.components.filter { it.kind != ComponentKind.GROUND },
                wires = original.wires.filter { it.to.componentId != "GND" },
            )
        }
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INCOMPLETE, assessment.state)
        assertTrue(
            "the ground is asked for: ${assessment.message}",
            assessment.message!!.contains("ground"),
        )
    }

    @Test fun aPartThatHangsIsIncomplete() {
        val circuit = goodCircuit().let { original ->
            original.copy(
                components = original.components + component("R2", ComponentKind.RESISTOR, resistance = "50"),
            )
        }
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INCOMPLETE, assessment.state)
        assertTrue(
            "the part is named: ${assessment.message}",
            assessment.message!!.contains("R2"),
        )
        assertEquals("the part is pointed at", "R2", assessment.componentId)
    }

    @Test fun aPartWithNoValueIsIncomplete() {
        val circuit = goodCircuit().let { original ->
            original.copy(
                components = original.components.map {
                    if (it.id == "R1") it.copy(resistance = null) else it
                },
            )
        }
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INCOMPLETE, assessment.state)
        assertTrue(
            "the resistance is asked for: ${assessment.message}",
            assessment.message!!.contains("R1"),
        )
    }

    @Test fun aPartOfZeroResistanceIsInvalid() {
        val circuit = goodCircuit().let { original ->
            original.copy(
                components = original.components.map {
                    if (it.id == "R1") it.copy(resistance = BigDecimal.ZERO) else it
                },
            )
        }
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INVALID, assessment.state)
        assertTrue(
            "the reason is given: ${assessment.message}",
            assessment.message!!.contains("greater than zero"),
        )
    }

    @Test fun aShortCircuitIsInvalid() {
        val circuit = Circuit(
            components = listOf(
                component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                component("GND", ComponentKind.GROUND),
            ),
            wires = listOf(
                wire("w1", "V1", 0, "V1", 1),
                wire("w2", "V1", 1, "GND", 0),
            ),
        )
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INVALID, assessment.state)
        assertTrue(
            "the short circuit is named: ${assessment.message}",
            assessment.message!!.contains("short"),
        )
    }

    @Test fun aBrokenWireIsIncomplete() {
        val circuit = goodCircuit().let { original ->
            original.copy(wires = original.wires + wire("w4", "R1", 0, "R9", 0))
        }
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(CircuitState.INCOMPLETE, assessment.state)
        assertTrue(
            "the wire is named: ${assessment.message}",
            assessment.message!!.contains("wire"),
        )
    }

    @Test fun everyStateThatNeedsSomethingToSaySaysIt() {
        val assessments = listOf(
            CircuitValidator.assess(Circuit()),
            CircuitValidator.assess(goodCircuit().let { original ->
                original.copy(
                    components = original.components.filter { it.kind != ComponentKind.GROUND },
                    wires = original.wires.filter { it.to.componentId != "GND" },
                )
            }),
        )
        for (assessment in assessments) {
            assertTrue("there is a message", !assessment.message.isNullOrBlank())
            assertTrue("there is a suggestion", !assessment.suggestion.isNullOrBlank())
        }
    }

    @Test fun anOversizedCircuitIsInvalidBeforeItIsBuilt() {
        val parts = (0..DcSolver.MAX_COMPONENTS).map {
            component("R$it", ComponentKind.RESISTOR, resistance = "100")
        }
        val byParts = CircuitValidator.assess(Circuit(components = parts))
        assertEquals(CircuitState.INVALID, byParts.state)
        assertTrue("the part limit is named: ${byParts.message}", byParts.message!!.contains("parts"))
        assertTrue("the part limit has a suggestion", !byParts.suggestion.isNullOrBlank())

        val wires = (0..CircuitCodec.MAX_WIRES).map { wire("w$it", "R1", 0, "R1", 1) }
        val byWires = CircuitValidator.assess(
            Circuit(
                components = listOf(component("R1", ComponentKind.RESISTOR, resistance = "100")),
                wires = wires,
            ),
        )
        assertEquals(CircuitState.INVALID, byWires.state)
        assertTrue("the wire limit is named: ${byWires.message}", byWires.message!!.contains("wires"))
        assertTrue("the wire limit has a suggestion", !byWires.suggestion.isNullOrBlank())
    }

    @Test fun theNewComponentExamplesAreSolved() {
        for (id in listOf("capacitor-dc", "inductor-dc", "meters-lamp")) {
            val assessment = CircuitValidator.assess(CircuitExamples.byId(id)!!.circuit)
            assertEquals("$id should be solved: ${assessment.message}", CircuitState.SOLVED, assessment.state)
            assertTrue(assessment.isSolved)
        }
    }

    @Test fun missingAndInvalidReactiveValuesHavePreciseStates() {
        for ((id, componentId, property) in listOf(
            Triple("capacitor-dc", "C1", "capacitance"),
            Triple("inductor-dc", "L1", "inductance"),
        )) {
            val original = CircuitExamples.byId(id)!!.circuit
            val values = listOf(null, BigDecimal.ZERO, BigDecimal("-1"), BigDecimal("1e400"))
            for (value in values) {
                val circuit = original.copy(
                    components = original.components.map { component ->
                        if (component.id != componentId) component else if (property == "capacitance") {
                            component.copy(capacitance = value)
                        } else {
                            component.copy(inductance = value)
                        }
                    },
                )
                val assessment = CircuitValidator.assess(circuit)
                assertEquals(
                    "$componentId value $value has the right state",
                    if (value == null) CircuitState.INCOMPLETE else CircuitState.INVALID,
                    assessment.state,
                )
                assertTrue(assessment.message!!.contains(componentId))
                assertEquals(componentId, assessment.componentId)
            }
        }
    }

    @Test fun lampAndPowerRatingUseTheSharedValueRules() {
        val original = CircuitExamples.byId("meters-lamp")!!.circuit
        for (resistance in listOf(null, BigDecimal.ZERO, BigDecimal("-1"), BigDecimal("1e400"))) {
            val assessment = CircuitValidator.assess(
                original.copy(
                    components = original.components.map {
                        if (it.id == "LMP1") it.copy(resistance = resistance) else it
                    },
                ),
            )
            assertEquals(
                if (resistance == null) CircuitState.INCOMPLETE else CircuitState.INVALID,
                assessment.state,
            )
            assertTrue(assessment.message!!.contains("LMP1"))
        }
        for (rating in listOf(BigDecimal("-1"), BigDecimal("1e400"))) {
            val assessment = CircuitValidator.assess(
                original.copy(
                    components = original.components.map {
                        if (it.id == "LMP1") it.copy(powerRating = rating) else it
                    },
                ),
            )
            assertEquals(CircuitState.INVALID, assessment.state)
            assertTrue(assessment.message!!.contains("power rating"))
        }
    }

    @Test fun meterWiringErrorsAreInvalidAndActionable() {
        val meters = CircuitExamples.byId("meters-lamp")!!.circuit
        val shunt = meters.copy(
            components = meters.components + component("R2", ComponentKind.RESISTOR, resistance = "240"),
            wires = meters.wires + listOf(
                wire("w7", "LMP1", 1, "R2", 0),
                wire("w8", "R2", 1, "V1", 1),
            ),
        )
        val ammeter = CircuitValidator.assess(shunt)
        assertEquals(CircuitState.INVALID, ammeter.state)
        assertTrue(ammeter.message!!.contains("series"))
        assertEquals("A1", ammeter.componentId)

        val seriesMeter = goodCircuit().let { original ->
            original.copy(
                components = original.components + CircuitComponent(
                    "VM1", ComponentKind.VOLTMETER, "VM1",
                ),
                wires = original.wires.map { wire ->
                    if (wire.id == "w1") CircuitWire("w1", wire.from, TerminalRef("VM1", 0)) else wire
                } + wire("w4", "VM1", 1, "R1", 0),
            )
        }
        val voltmeter = CircuitValidator.assess(seriesMeter)
        assertEquals(CircuitState.INVALID, voltmeter.state)
        assertTrue(voltmeter.message!!.contains("parallel"))
        assertEquals("VM1", voltmeter.componentId)
    }

    @Test fun aVoltmeterWithAResistivePathBesideASwitchPathIsValid() {
        // P reaches Q both through two closed switches (no resistance) and
        // through three resistors. The resistive path makes the voltmeter a
        // genuine parallel measurement, however short the switch path is.
        val circuit = Circuit(
            components = listOf(
                component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                component("RL", ComponentKind.RESISTOR, resistance = "100"),
                component("RQ", ComponentKind.RESISTOR, resistance = "100"),
                component("RA", ComponentKind.RESISTOR, resistance = "10"),
                component("RB", ComponentKind.RESISTOR, resistance = "10"),
                component("RC", ComponentKind.RESISTOR, resistance = "10"),
                component("S1", ComponentKind.SWITCH),
                component("S2", ComponentKind.SWITCH),
                component("VM", ComponentKind.VOLTMETER),
                component("GND", ComponentKind.GROUND),
            ),
            wires = listOf(
                wire("w1", "V1", 0, "RL", 0),
                wire("w2", "V1", 0, "S1", 0),
                wire("w3", "V1", 0, "RA", 0),
                wire("w4", "V1", 0, "VM", 0),
                wire("w5", "V1", 1, "GND", 0),
                wire("w6", "V1", 1, "RL", 1),
                wire("w7", "V1", 1, "RQ", 1),
                wire("w8", "S1", 1, "S2", 0),
                wire("w9", "S2", 1, "VM", 1),
                wire("w10", "VM", 1, "RC", 1),
                wire("w11", "VM", 1, "RQ", 0),
                wire("w12", "RA", 1, "RB", 0),
                wire("w13", "RB", 1, "RC", 0),
            ),
        )
        val assessment = CircuitValidator.assess(circuit)
        assertEquals(
            "the voltmeter has a resistive path: " + assessment.message,
            CircuitState.SOLVED,
            assessment.state,
        )
        assertEquals(
            "both ends sit on the 12 V node, so the meter reads zero",
            0.0,
            assessment.solution!!.components.getValue("VM").voltage,
            1e-9,
        )
    }

    @Test fun integrityAndRouteFailuresAreInvalidBeforeSolving() {
        val duplicate = goodCircuit().copy(
            components = goodCircuit().components + component("R1", ComponentKind.RESISTOR, resistance = "50"),
        )
        val duplicateAssessment = CircuitValidator.assess(duplicate)
        assertEquals(CircuitState.INVALID, duplicateAssessment.state)
        assertEquals(EngineErrorKeysElectrical.CIRCUIT_DUPLICATE_ID, duplicateAssessment.messageL10n?.key)

        val badGeometry = goodCircuit().copy(
            components = goodCircuit().components.map {
                if (it.id == "R1") it.copy(x = Double.NaN) else it
            },
        )
        assertEquals(CircuitState.INVALID, CircuitValidator.assess(badGeometry).state)

        val badRoute = goodCircuit().copy(
            wires = goodCircuit().wires.map { wire ->
                if (wire.id == "w1") {
                    wire.copy(
                        route = WireRoute(
                            WireRouteMode.AUTO,
                            List(WireRouting.MAX_POINTS_PER_WIRE + 1) { CircuitPoint(it.toDouble(), 0.0) },
                        ),
                    )
                } else {
                    wire
                }
            },
        )
        val routeAssessment = CircuitValidator.assess(badRoute)
        assertEquals(CircuitState.INVALID, routeAssessment.state)
        assertEquals(EngineErrorKeysElectrical.CIRCUIT_ROUTE_POINT_LIMIT, routeAssessment.messageL10n?.key)
    }
}
