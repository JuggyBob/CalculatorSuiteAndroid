package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Version 1 fixtures and the lossless migration to the version 2 schema. */
class CircuitCodecMigrationTest {

    private fun fixture(name: String): String = checkNotNull(
        javaClass.getResourceAsStream("/electrical/v1/$name.txt"),
    ).bufferedReader().use { it.readText() }

    @Test fun everyLegacyFixtureDecodesAndMigratesWithoutLoss() {
        for (name in listOf("switched", "rotated", "blank-values", "escaped-label")) {
            val legacy = fixture(name)
            assertTrue("$name needs migration", CircuitCodec.needsMigration(legacy))
            val before = CircuitCodec.decode(legacy)
            assertNotNull("$name decodes", before)
            assertTrue("$name has no persisted routes", before!!.wires.all { it.route == null })

            val migrated = CircuitCodec.migrateToCurrent(legacy)
            assertNotNull("$name migrates", migrated)
            val migratedText = checkNotNull(migrated)
            assertTrue("$name writes v2", migratedText.startsWith("v2\n"))
            assertFalse("v2 does not need migration", CircuitCodec.needsMigration(migratedText))
            assertNull("v2 is not migrated again", CircuitCodec.migrateToCurrent(migratedText))
            assertEquals("$name survives migration", before, CircuitCodec.decode(migratedText))
        }
    }

    @Test fun switchedFixtureKeepsTheOpenSwitchAndConnectivity() {
        val circuit = CircuitCodec.decode(fixture("switched"))!!
        assertFalse(circuit.component("S1")!!.switchClosed)
        assertEquals(270.0, circuit.component("V1")!!.rotationDegrees, 0.0)
        assertEquals(TerminalRef("R1", 1), circuit.wires.first { it.id == "w2" }.from)
        assertEquals(TerminalRef("S1", 0), circuit.wires.first { it.id == "w2" }.to)
    }

    @Test fun rotatedFixtureMultipliesQuarterTurnsByNinety() {
        val circuit = CircuitCodec.decode(fixture("rotated"))!!
        assertEquals(270.0, circuit.component("V1")!!.rotationDegrees, 0.0)
        assertEquals(90.0, circuit.component("R1")!!.rotationDegrees, 0.0)
        assertEquals(180.0, circuit.component("R2")!!.rotationDegrees, 0.0)
        assertEquals(0.0, circuit.component("GND")!!.rotationDegrees, 0.0)
    }

    @Test fun blankLegacyValuesStayNullAndTheLegacySwitchFallbackStaysClosed() {
        val circuit = CircuitCodec.decode(fixture("blank-values"))!!
        assertNull(circuit.component("R1")!!.resistance)
        assertNull(circuit.component("V1")!!.voltage)
        assertNull(circuit.component("S1")!!.current)
        assertTrue(circuit.component("S1")!!.switchClosed)
    }

    @Test fun escapedLegacyIdsAndLabelsStillRoundTrip() {
        val circuit = CircuitCodec.decode(fixture("escaped-label"))!!
        val component = circuit.component("R|1")!!
        assertEquals("R|1\\line\nnext", component.label)
        assertEquals(180.0, component.rotationDegrees, 0.0)
        assertEquals(BigDecimal("0.25"), component.powerRating)
        assertEquals("w|1", circuit.wires.single().id)
        assertEquals(TerminalRef("R|1", 1), circuit.wires.single().from)
    }

    @Test fun legacyRotationAndSwitchFallbacksRemainReadable() {
        val legacy = "v1\nc|S1|SWITCH|S1|0|0|not-a-turn|||||"
        val component = CircuitCodec.decode(legacy)!!.component("S1")!!
        assertEquals(0.0, component.rotationDegrees, 0.0)
        assertTrue(component.switchClosed)
    }

    @Test fun invalidOrCurrentVersionTextIsNotMigrated() {
        assertNull(CircuitCodec.migrateToCurrent("v1\nc|R1|RESISTOR"))
        assertNull(CircuitCodec.migrateToCurrent("v2"))
        assertNull(CircuitCodec.migrateToCurrent("v99"))
        assertFalse(CircuitCodec.needsMigration("v2"))
        assertFalse(CircuitCodec.needsMigration("v99"))
    }
}
