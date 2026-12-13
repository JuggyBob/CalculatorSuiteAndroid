package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The write gate that keeps an oversized circuit text out of the preset
 * document. Before this gate a >60 k circuit was written successfully and then
 * skipped by [PresetDocument.decodeChecked] on the next read, so the preset
 * appeared to save and then vanished.
 */
class CircuitPresetWriteTest {

    private val tool = "other.electrical_circuits"

    private fun preset(encoded: String, id: String = "1") = CircuitPreset(
        id = id,
        toolId = tool,
        name = "Lab",
        encoded = encoded,
        createdAt = 1_000L,
        updatedAt = 2_000L,
    )

    private fun encodedOfLength(length: Int): String = "x".repeat(length)

    @Test fun justUnderTheEncodedLimitIsAdmittedAndSurvivesARead() {
        val candidate = preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH - 1))
        assertNull(PresetWriteAdmission.errorFor(listOf(candidate)))

        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(listOf(candidate)))
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(0, valid.skipped)
        assertEquals(listOf(candidate), valid.presets)
    }

    @Test fun exactlyAtTheEncodedLimitIsAdmitted() {
        val candidate = preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH))
        assertNull(PresetWriteAdmission.errorFor(listOf(candidate)))

        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(listOf(candidate)))
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(0, valid.skipped)
        assertEquals(1, valid.presets.size)
    }

    @Test fun overTheEncodedLimitIsRejectedWithSize() {
        val oversized = preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH + 1))
        assertEquals(PresetError.SIZE, PresetWriteAdmission.errorFor(listOf(oversized)))

        // A good row plus an oversized one must be refused as a whole: the
        // repository writes nothing, so the existing preset is not replaced.
        val good = preset(encoded = "v2", id = "keep")
        assertEquals(
            PresetError.SIZE,
            PresetWriteAdmission.errorFor(listOf(good, oversized)),
        )
    }

    @Test fun countStillFailsBeforeSize() {
        val records = (0 until PresetLimits.MAX_PRESETS + 1).map {
            preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH + 1), it.toString())
        }
        assertEquals(PresetError.COUNT, PresetWriteAdmission.errorFor(records))
    }

    @Test fun skippedDecodeQuarantinesTheOriginalDocumentBeforeOverwrite() {
        val readable = preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH), "ok")
        val oversized = preset(encodedOfLength(PresetLimits.MAX_PRESET_ENCODED_LENGTH + 1), "too-big")
        val json = PresetDocument.encode(listOf(readable, oversized))

        // Data written by 4.0.0 decodes as Valid with skipped > 0, not Corrupt.
        val decoded = PresetDocument.decodeChecked(json)
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(listOf(readable), valid.presets)
        assertEquals(1, valid.skipped)

        // This is the exact value `write()` assigns to KEY_PRESETS_BACKUP
        // before replacing KEY_PRESETS, so the oversized text stays recoverable.
        assertEquals(json, PresetDocument.quarantineFor(decoded, json))
    }

    @Test fun healthyDecodeDoesNotOverwriteAnEarlierBackup() {
        val json = PresetDocument.encode(listOf(preset("v2")))
        val decoded = PresetDocument.decodeChecked(json)
        assertTrue(decoded is PresetDecode.Valid)
        assertEquals(0, (decoded as PresetDecode.Valid).skipped)

        // No second quarantine on a later write: the backup still holds the
        // original damaged document.
        assertEquals(null, PresetDocument.quarantineFor(decoded, json))
    }

    @Test fun corruptDecodeStillQuarantines() {
        val raw = "not json at all"
        val decoded = PresetDocument.decodeChecked(raw)
        assertEquals(PresetDecode.Corrupt, decoded)
        assertEquals(raw, PresetDocument.quarantineFor(decoded, raw))
    }

    // 26-F5 (Low): oversized damage cannot be quarantined, so a write must
    // refuse (DECODE) instead of overwriting the presets with no copy.
    @Test fun oversizedCorruptDocumentBlocksReplacement() {
        val oversized = "x".repeat(PresetLimits.MAX_BACKUP_RAW_LENGTH + 1)
        val decoded = PresetDocument.decodeChecked(oversized)
        assertEquals(PresetDecode.Corrupt, decoded)
        assertTrue(PresetDocument.blocksReplacement(decoded, oversized))
        assertEquals(null, PresetDocument.quarantineFor(decoded, oversized))
        assertFalse(PresetDocument.blocksReplacement(PresetDecode.Corrupt, "not json"))
        assertFalse(PresetDocument.blocksReplacement(PresetDecode.Empty, ""))
    }

    // 26-F14 (Low): renaming a missing preset is null (the repository maps
    // it to Failed(DECODE)), never a silent no-op success.
    @Test fun renamingAMissingPresetIsNullNotASilentSuccess() {
        val existing = listOf(preset("v2", id = "keep"))
        assertEquals(null, PresetDocument.renamed(existing, "gone", "New name", 3_000L))
        assertEquals(null, PresetDocument.renamed(emptyList(), "gone", "New name", 3_000L))
    }

    @Test fun renamingAPresentPresetKeepsCircuitAndCreationTime() {
        val other = preset("v9", id = "other")
        val renamed = PresetDocument.renamed(listOf(preset("v2", id = "keep"), other), "keep", "  Lab 2  ", 3_000L)
        assertEquals(2, renamed!!.size)
        assertEquals("keep", renamed[0].id)
        assertEquals("Lab 2", renamed[0].name)
        assertEquals("v2", renamed[0].encoded)
        assertEquals(1_000L, renamed[0].createdAt)
        assertEquals(3_000L, renamed[0].updatedAt)
        assertEquals(other, renamed[1])
    }
}
