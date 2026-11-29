package com.calcsuite.engine.electrical

import com.calcsuite.data.CircuitPreset
import com.calcsuite.data.PresetDocument
import com.calcsuite.data.PresetDecode
import com.calcsuite.data.PresetLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The circuit codec stays authoritative inside a preset document. */
class CircuitPresetCodecRoundTripTest {

    private fun asPreset(encoded: String) = CircuitPreset(
        id = "preset-1",
        toolId = "other.electrical_circuits",
        name = "Lab",
        encoded = encoded,
        createdAt = 1_000L,
        updatedAt = 2_000L,
    )

    private fun readSingle(encoded: String): CircuitPreset {
        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(listOf(asPreset(encoded))))
        assertTrue("preset document is readable", decoded is PresetDecode.Valid)
        return (decoded as PresetDecode.Valid).presets.single()
    }

    @Test fun aMixedCircuitSurvivesThePresetJourney() {
        val original = CircuitExamples.byId("mixed")!!.circuit
        val read = readSingle(CircuitCodec.encode(original))
        val decoded = CircuitCodec.decode(read.encoded)
        assertNotNull("the stored circuit is decoded", decoded)
        assertEquals(original.components, decoded!!.components)
        assertEquals(original.wires, decoded.wires)
    }

    @Test fun anEmptyCircuitIsAValidPreset() {
        val read = readSingle(CircuitCodec.encode(Circuit()))
        assertTrue(read.encoded.startsWith("v2"))
        val decoded = CircuitCodec.decode(read.encoded)
        assertNotNull(decoded)
        assertTrue(decoded!!.isEmpty)
    }

    @Test fun aV1PayloadIsReadButOnlyRewrittenOnSave() {
        val legacy = checkNotNull(
            javaClass.getResourceAsStream("/electrical/v1/switched.txt"),
        ).bufferedReader().use { it.readText() }
        val read = readSingle(legacy)
        assertTrue("the stored text still declares v1", CircuitCodec.needsMigration(read.encoded))
        val before = CircuitCodec.decode(legacy)
        assertEquals(before, CircuitCodec.decode(read.encoded))

        // Overwriting the preset writes v2 with the same circuit.
        val migrated = checkNotNull(CircuitCodec.migrateToCurrent(read.encoded))
        assertTrue(migrated.startsWith("v2"))
        assertEquals(before, CircuitCodec.decode(migrated))
    }

    @Test fun anUnknownVersionIsRefusedOnOpenButTheRowIsKept() {
        val bad = "v3\nc|R1|RESISTOR|R1|0|0|0||||||||"
        val read = readSingle(bad)
        assertNull("an unknown version is never opened", CircuitCodec.decode(read.encoded))
        assertEquals(bad, read.encoded)
    }

    @Test fun oversizedEncodedTextIsRefusedAtAdmission() {
        val atLimit = "v2" + "x".repeat(PresetLimits.MAX_PRESET_ENCODED_LENGTH - 2)
        assertEquals(PresetLimits.MAX_PRESET_ENCODED_LENGTH, atLimit.length)
        assertTrue(PresetLimits.encodedWithinLimit(atLimit))
        assertEquals(false, PresetLimits.encodedWithinLimit(atLimit + "x"))
    }
}
