package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Saving a circuit and reading it back.
 *
 * The text has to keep everything about the circuit: the parts, their
 * values, where they are drawn, and the wires between them.
 */
class CircuitCodecTest {

    @Test fun aCircuitIsWrittenAndReadBack() {
        val original = CircuitExamples.byId("mixed")!!.circuit
        val text = CircuitCodec.encode(original)
        val read = CircuitCodec.decode(text)
        assertNotNull("the circuit is read back", read)
        assertEquals("the parts are the same", original.components, read!!.components)
        assertEquals("the wires are the same", original.wires, read.wires)
    }

    @Test fun everySampleSurvivesTheJourney() {
        for (example in CircuitExamples.all) {
            val read = CircuitCodec.decode(CircuitCodec.encode(example.circuit))
            assertNotNull("the sample ${example.title} is read back", read)
            assertEquals(
                "the parts of ${example.title} are the same",
                example.circuit.components,
                read!!.components,
            )
            assertEquals(
                "the wires of ${example.title} are the same",
                example.circuit.wires,
                read.wires,
            )
        }
    }

    @Test fun theValuesOfThePartsAreKept() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "R1",
                    kind = ComponentKind.RESISTOR,
                    label = "R1",
                    resistance = java.math.BigDecimal("220"),
                    powerRating = java.math.BigDecimal("0.25"),
                ),
                CircuitComponent(
                    id = "V1",
                    kind = ComponentKind.VOLTAGE_SOURCE,
                    label = "V1",
                    voltage = java.math.BigDecimal("12"),
                ),
            ),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))!!
        assertEquals(
            "the resistance is kept",
            java.math.BigDecimal("220"),
            read.component("R1")!!.resistance,
        )
        assertEquals(
            "the power rating is kept",
            java.math.BigDecimal("0.25"),
            read.component("R1")!!.powerRating,
        )
        assertEquals(
            "the voltage is kept",
            java.math.BigDecimal("12"),
            read.component("V1")!!.voltage,
        )
    }

    @Test fun structurallyInvalidDocumentsAreRefused() {
        fun component(id: String, rotation: String = "0") =
            "c|$id|RESISTOR|R1|0|0|$rotation|100|||true|||"
        // Duplicate component ids, and an id shared between a part and a wire.
        assertNull(
            "duplicate component ids are refused",
            CircuitCodec.decode("v2\n" + component("R1") + "\n" + component("R1")),
        )
        assertNull(
            "an id shared by a wire and a part is refused",
            CircuitCodec.decode(
                "v2\n" + component("R1") + "\nw|R1|R1|0|R1|1|",
            ),
        )
        // Dangling terminal references and out-of-range terminal indices.
        assertNull(
            "a wire to a missing component is refused",
            CircuitCodec.decode("v2\n" + component("R1") + "\nw|w1|R9|0|R1|0|"),
        )
        assertNull(
            "terminal index 9 on a resistor is refused",
            CircuitCodec.decode("v2\n" + component("R1") + "\nw|w1|R1|9|R1|0|"),
        )
        // Rotations outside [0, 360).
        assertNull(
            "rotation 360 is refused",
            CircuitCodec.decode("v2\n" + component("R1", rotation = "360")),
        )
        assertNull(
            "a negative rotation is refused",
            CircuitCodec.decode("v2\n" + component("R1", rotation = "-90")),
        )
        // Encoded length past the persistence cap, components within limits.
        val oversized = "v2\nc|R1|RESISTOR|" + "x".repeat(250_000) + "|0|0|0|100|||true|||"
        assertNull("an oversized document is refused", CircuitCodec.decode(oversized))
    }

    @Test fun legacyQuarterTurnsBeyondOneTurnNormalizeIntoRange() {
        // v1 quarter-turns = 4 used to migrate to 360 degrees, a rotation
        // the integrity check rejects; it now wraps to 0.
        val circuit = CircuitCodec.decode("v1\nc|R1|RESISTOR|R1|0|0|4|100|||true|")
        assertNotNull("four quarter turns decode", circuit)
        assertEquals("wrapped to zero degrees", 0.0, circuit!!.component("R1")!!.rotationDegrees, 0.0)
    }

    @Test fun aNameWithTheSeparatorInItIsKept() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "R1",
                    kind = ComponentKind.RESISTOR,
                    label = "R1 | special",
                    resistance = java.math.BigDecimal("100"),
                ),
            ),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))
        assertNotNull("the circuit is read back", read)
        assertEquals("the name is kept", "R1 | special", read!!.component("R1")!!.label)
    }

    @Test fun labelsAndIdsWithCarriageReturnsAndBreaksRoundTrip() {
        // A label can hold anything, including a carriage return. The escape
        // must not leave a raw return behind, because reading splits the
        // text into lines on returns as well as line feeds; one raw return
        // would make the whole saved circuit unreadable.
        val labels = listOf(
            "R1\rX",
            "R1\r\nX",
            "R1\nX",
            "R1\\rX",
            "R1\\nX",
            "back\\slash",
            "a|b\rc\nd\\e",
            "\rleading",
            "trailing\r",
        )
        for (label in labels) {
            val circuit = Circuit(
                components = listOf(
                    CircuitComponent(
                        id = "R1",
                        kind = ComponentKind.RESISTOR,
                        label = label,
                        resistance = java.math.BigDecimal("100"),
                    ),
                ),
            )
            val read = CircuitCodec.decode(CircuitCodec.encode(circuit))
            assertNotNull("a circuit with a tricky label is read back", read)
            assertEquals("the label is kept exactly", label, read!!.component("R1")!!.label)
            assertEquals("the whole circuit is kept", circuit, read)
        }
        // Ids go through the same escape, on components and wire ends alike.
        val withCrId = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "R\r1",
                    kind = ComponentKind.RESISTOR,
                    label = "R1",
                    resistance = java.math.BigDecimal("100"),
                ),
                CircuitComponent(
                    id = "V1",
                    kind = ComponentKind.VOLTAGE_SOURCE,
                    label = "V1",
                    voltage = java.math.BigDecimal("12"),
                ),
            ),
            wires = listOf(
                CircuitWire("w\r1", TerminalRef("R\r1", 0), TerminalRef("V1", 0)),
            ),
        )
        assertEquals(
            "ids with a carriage return are kept",
            withCrId,
            CircuitCodec.decode(CircuitCodec.encode(withCrId)),
        )
    }

    @Test fun whereThePartsAreDrawnIsKept() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "R1",
                    kind = ComponentKind.RESISTOR,
                    label = "R1",
                    x = 120.0,
                    y = -40.0,
                    rotationDegrees = 180.0,
                    resistance = java.math.BigDecimal("100"),
                ),
            ),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))!!
        val component = read.component("R1")!!
        assertEquals("the place is kept", 120.0, component.x, 0.0)
        assertEquals("the place is kept", -40.0, component.y, 0.0)
        assertEquals("the turn is kept", 180.0, component.rotationDegrees, 0.0)
    }

    @Test fun anOpenSwitchStaysOpen() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "S1",
                    kind = ComponentKind.SWITCH,
                    label = "S1",
                    switchClosed = false,
                ),
            ),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))!!
        assertEquals("the switch is still open", false, read.component("S1")!!.switchClosed)
    }

    @Test fun nothingIsReadFromRubbish() {
        assertNull("there is nothing there", CircuitCodec.decode(""))
        assertNull("there is nothing there", CircuitCodec.decode("   "))
        assertNull("the version is missing", CircuitCodec.decode("c|R1|RESISTOR|R1"))
        assertNull("the version is wrong", CircuitCodec.decode("v99"))
        assertNull("the part is unknown", CircuitCodec.decode("v1\nc|R1|FLUB|R1|0|0|0|||||true|"))
        assertNull("the line is short", CircuitCodec.decode("v1\nc|R1|RESISTOR"))
    }

    @Test fun aCircuitIsDescribedInWords() {
        val summary = CircuitCodec.summary(CircuitExamples.byId("series")!!.circuit)
        assertTrue("the resistors are counted: $summary", summary.contains("2 resistors"))
        assertTrue("the source is counted: $summary", summary.contains("1 source"))
    }

    @Test fun aCircuitWithTooManyPartsOrWiresIsNotRead() {
        fun circuitOf(componentCount: Int, wireCount: Int): Circuit {
            val components = (0 until componentCount).map {
                CircuitComponent(
                    id = "C$it",
                    kind = ComponentKind.RESISTOR,
                    label = "C$it",
                    resistance = java.math.BigDecimal("100"),
                )
            }
            val wires = (0 until wireCount).map {
                CircuitWire("w$it", TerminalRef("C0", 0), TerminalRef("C0", 1))
            }
            return Circuit(components, wires)
        }

        val tooManyParts = CircuitCodec.encode(circuitOf(CircuitCodec.MAX_COMPONENTS + 1, 0))
        assertNull("a circuit over the part limit is refused", CircuitCodec.decode(tooManyParts))

        val tooManyWires = CircuitCodec.encode(circuitOf(1, CircuitCodec.MAX_WIRES + 1))
        assertNull("a circuit over the wire limit is refused", CircuitCodec.decode(tooManyWires))

        val atTheLimits = CircuitCodec.encode(
            circuitOf(CircuitCodec.MAX_COMPONENTS, CircuitCodec.MAX_WIRES),
        )
        assertNotNull("a circuit at both limits is read", CircuitCodec.decode(atTheLimits))
    }

    @Test fun hostileNumbersAreRefusedAndOrdinaryOnesSurvive() {
        fun withResistance(text: String) = Circuit(
            components = listOf(
                CircuitComponent(
                    id = "R1",
                    kind = ComponentKind.RESISTOR,
                    label = "R1",
                    resistance = java.math.BigDecimal(text),
                ),
            ),
        )

        for (hostile in listOf("1E+1000000000", "1E-1000000000", "1E+100000", "1E+400")) {
            val encoded = CircuitCodec.encode(withResistance(hostile))
            assertTrue("the encoded value stays short: $encoded", encoded.length < 200)
            assertNull("the hostile value $hostile is refused", CircuitCodec.decode(encoded))
        }

        for (normal in listOf("220", "0.25", "12", "1E+3", "0.000001")) {
            val value = java.math.BigDecimal(normal)
            val read = CircuitCodec.decode(CircuitCodec.encode(withResistance(normal)))
            assertNotNull("the ordinary value $normal is read", read)
            assertEquals(
                "the ordinary value $normal is kept",
                0,
                value.compareTo(read!!.component("R1")!!.resistance),
            )
        }
    }

    @Test fun aPartWithNoValueYetStillSurvives() {
        // A part can be placed before it is valued, and some parts never have
        // a value at all; saving and restoring must keep those empty fields.
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(id = "R1", kind = ComponentKind.RESISTOR, label = "R1"),
                CircuitComponent(id = "S1", kind = ComponentKind.SWITCH, label = "S1"),
                CircuitComponent(id = "GND", kind = ComponentKind.GROUND, label = "Ground"),
            ),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))
        assertNotNull("the circuit is read back", read)
        assertEquals("the parts are kept", circuit.components, read!!.components)
        assertNull("the resistor still has no value", read.component("R1")!!.resistance)
        assertNull("the power rating is still empty", read.component("R1")!!.powerRating)
    }

    @Test fun anUnparseableNumberRefusesTheWholeCircuit() {
        val text = "v1\nc|R1|RESISTOR|R1|0|0|0|not-a-number|||true|"
        assertNull("bad text is not quietly downgraded to an empty value", CircuitCodec.decode(text))
    }

    @Test fun versionTwoRoundTripsDegreesNewValuesAndBothRouteModes() {
        val capacitor = CircuitComponent(
            id = "C1",
            kind = ComponentKind.CAPACITOR,
            label = "C1",
            x = 10.0,
            y = -20.0,
            rotationDegrees = 45.0,
            capacitance = java.math.BigDecimal("0.0001"),
        )
        val inductor = CircuitComponent(
            id = "L1",
            kind = ComponentKind.INDUCTOR,
            label = "L1",
            x = 210.0,
            y = -20.0,
            rotationDegrees = 135.0,
            inductance = java.math.BigDecimal("0.01"),
        )
        fun anchor(component: CircuitComponent, index: Int): CircuitPoint {
            val point = CircuitGeometry.terminalPosition(component, index)
            return CircuitPoint(point.first, point.second)
        }
        val autoFrom = anchor(capacitor, 0)
        val autoTo = anchor(inductor, 1)
        val manualFrom = anchor(capacitor, 1)
        val manualTo = anchor(inductor, 0)
        val manualMiddleX = manualFrom.x / 2.0 + manualTo.x / 2.0
        val circuit = Circuit(
            components = listOf(capacitor, inductor),
            wires = listOf(
                CircuitWire(
                    "auto",
                    TerminalRef("C1", 0),
                    TerminalRef("L1", 1),
                    WireRoute(
                        WireRouteMode.AUTO,
                        listOf(
                            autoFrom,
                            CircuitPoint(autoFrom.x, 40.0),
                            CircuitPoint(autoTo.x, 40.0),
                            autoTo,
                        ),
                    ),
                ),
                CircuitWire(
                    "manual",
                    TerminalRef("C1", 1),
                    TerminalRef("L1", 0),
                    WireRoute(
                        WireRouteMode.MANUAL,
                        listOf(
                            manualFrom,
                            CircuitPoint(manualMiddleX, manualFrom.y),
                            CircuitPoint(manualMiddleX, 10.0),
                            CircuitPoint(manualTo.x, 10.0),
                            manualTo,
                        ),
                    ),
                ),
            ),
        )
        val encoded = CircuitCodec.encode(circuit)
        assertTrue(encoded.startsWith("v2\n"))
        val read = CircuitCodec.decode(encoded)
        assertNotNull(read)
        assertEquals(circuit, read)
    }

    @Test fun aBlankVersionTwoRoutePayloadRemainsAnUnresolvedAutomaticRoute() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(id = "R1", kind = ComponentKind.RESISTOR, label = "R1"),
                CircuitComponent(id = "R2", kind = ComponentKind.RESISTOR, label = "R2"),
            ),
            wires = listOf(CircuitWire("w1", TerminalRef("R1", 0), TerminalRef("R2", 0))),
        )
        val read = CircuitCodec.decode(CircuitCodec.encode(circuit))!!
        assertNull(read.wires.single().route)
    }

    @Test fun malformedRoutesAndNonFiniteNumbersAreRefused() {
        val base = "v2\nc|R1|RESISTOR|R1|0|0|0|100|||true|||\n" +
            "c|R2|RESISTOR|R2|100|0|0|100|||true|||\n"
        fun wire(payload: String) = "$base" + "w|w1|R1|1|R2|0|$payload"
        for (payload in listOf(
            "UNKNOWN;-45,0;55,0",
            "AUTO;-45,0;55",
            "AUTO;-45,0;NaN,0",
            "MANUAL;-45,0;Infinity,0",
            "AUTO;-45,0;",
        )) {
            assertNull("malformed route $payload is refused", CircuitCodec.decode(wire(payload)))
        }
        assertNull(
            "NaN geometry is refused",
            CircuitCodec.decode("v2\nc|R1|RESISTOR|R1|NaN|0|0|100|||true|||"),
        )
        assertNull(
            "infinite rotation is refused",
            CircuitCodec.decode("v2\nc|R1|RESISTOR|R1|0|0|Infinity|100|||true|||"),
        )
        assertNull("unknown version zero is refused", CircuitCodec.decode("v0"))
    }

    @Test fun routePointLimitsAreEnforcedPerWireAndAcrossTheCircuit() {
        val components = listOf(
            CircuitComponent(id = "R1", kind = ComponentKind.RESISTOR, label = "R1"),
            CircuitComponent(id = "R2", kind = ComponentKind.RESISTOR, label = "R2"),
        )
        fun route(count: Int) = WireRoute(
            WireRouteMode.AUTO,
            (0 until count).map { CircuitPoint(it.toDouble(), 0.0) },
        )
        fun circuit(wireCount: Int, pointsPerWire: Int) = Circuit(
            components = components,
            wires = (0 until wireCount).map {
                CircuitWire("w$it", TerminalRef("R1", 0), TerminalRef("R2", 0), route(pointsPerWire))
            },
        )

        assertNull(
            "65 points on one wire are refused",
            CircuitCodec.decode(CircuitCodec.encode(circuit(1, CircuitCodec.MAX_POINTS_PER_WIRE + 1))),
        )
        assertNotNull(
            "8000 total route points are accepted",
            CircuitCodec.decode(
                CircuitCodec.encode(
                    circuit(CircuitCodec.MAX_TOTAL_ROUTE_POINTS / CircuitCodec.MAX_POINTS_PER_WIRE, CircuitCodec.MAX_POINTS_PER_WIRE),
                ),
            ),
        )
        assertNull(
            "more than 8000 total route points are refused",
            CircuitCodec.decode(
                CircuitCodec.encode(
                    circuit(CircuitCodec.MAX_TOTAL_ROUTE_POINTS / CircuitCodec.MAX_POINTS_PER_WIRE + 1, CircuitCodec.MAX_POINTS_PER_WIRE),
                ),
            ),
        )
        assertFalse(CircuitCodec.needsMigration(CircuitCodec.encode(circuit(1, 2))))
    }
}
