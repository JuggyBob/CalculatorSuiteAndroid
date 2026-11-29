package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JSON document and quarantine decisions for saved circuit presets. */
class CircuitPresetDocumentTest {

    private val tool = "other.electrical_circuits"

    private fun preset(
        id: String,
        name: String = "Lab",
        encoded: String = "v2",
        toolId: String = tool,
        createdAt: Long = 1_000L,
        updatedAt: Long = 2_000L,
    ) = CircuitPreset(id, toolId, name, encoded, createdAt, updatedAt)

    @Test fun blankIsEmptyNotCorrupt() {
        assertTrue(PresetDocument.decodeChecked("") is PresetDecode.Empty)
        assertTrue(PresetDocument.decodeChecked("   ") is PresetDecode.Empty)
    }

    @Test fun zeroOneAndManyRecordsRoundTripInOrder() {
        for (records in listOf(
            emptyList(),
            listOf(preset("1")),
            listOf(preset("1", "Lab"), preset("2", "Bench"), preset("3", "Rig")),
        )) {
            val decoded = PresetDocument.decodeChecked(PresetDocument.encode(records))
            assertTrue(decoded is PresetDecode.Valid)
            val valid = decoded as PresetDecode.Valid
            assertEquals(0, valid.skipped)
            assertEquals(records, valid.presets)
        }
    }

    @Test fun renameOnlyUpdatesTheNameAndTime() {
        val original = preset("1", "Lab")
        val renamed = original.copy(name = "Bench", updatedAt = 9_000L)
        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(listOf(renamed)))
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(listOf(renamed), valid.presets)
        assertEquals(original.createdAt, valid.presets.single().createdAt)
        assertEquals(original.encoded, valid.presets.single().encoded)
    }

    @Test fun malformedOversizedAndNonArrayDocumentsAreCorrupt() {
        for (bad in listOf(
            "not json at all",
            "[{\"id\":5}",
            "{\"a\":1}",
            "x".repeat(PresetLimits.MAX_STORED_JSON_LENGTH + 1),
            "[".repeat(20_000) + "0" + "]".repeat(20_000),
        )) {
            assertTrue("damaged document must be reported", PresetDocument.decodeChecked(bad) is PresetDecode.Corrupt)
        }
    }

    @Test fun badIndividualRecordsAreSkippedNotFatal() {
        val json = PresetDocument.encode(
            listOf(
                preset("good", "Lab"),
                preset("bad-tool", "Bench", toolId = "Bad/Id"),
                preset("blank-name", "   "),
                preset("long-name", "x".repeat(PresetLimits.MAX_NAME_LENGTH + 1)),
                preset("long-encoded", encoded = "x".repeat(PresetLimits.MAX_PRESET_ENCODED_LENGTH + 1)),
                preset("bad-time", createdAt = 0L),
                preset("good", "Duplicate id"),
            ),
        )
        val decoded = PresetDocument.decodeChecked(json)
        assertTrue("the readable rows survive", decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(listOf(preset("good", "Lab")), valid.presets)
        assertEquals(6, valid.skipped)
    }

    @Test fun aDamagedCircuitTextIsNotCheckedAtDecodeTime() {
        // A codec regression must not erase the row: it is refused on open.
        val decoded = PresetDocument.decodeChecked(
            PresetDocument.encode(listOf(preset("1", "Lab", encoded = "not a circuit"))),
        )
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals("not a circuit", valid.presets.single().encoded)
        assertEquals(0, valid.skipped)
    }

    @Test fun recordsBeyondTheCountCapAreCountedAsSkipped() {
        val records = (0 until PresetLimits.MAX_PRESETS + 3).map { preset(it.toString(), "P$it") }
        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(records))
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(PresetLimits.MAX_PRESETS, valid.presets.size)
        assertEquals(3, valid.skipped)
    }

    @Test fun quarantineKeepsReadableRawTextOnly() {
        assertEquals("[]", PresetDocument.quarantineRaw("[]"))
        assertEquals(
            "x".repeat(PresetLimits.MAX_BACKUP_RAW_LENGTH),
            PresetDocument.quarantineRaw("x".repeat(PresetLimits.MAX_BACKUP_RAW_LENGTH)),
        )
        assertEquals(null, PresetDocument.quarantineRaw("   "))
        assertEquals(null, PresetDocument.quarantineRaw("x".repeat(PresetLimits.MAX_BACKUP_RAW_LENGTH + 1)))
    }
}
