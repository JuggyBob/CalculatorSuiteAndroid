package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetLimitsTest {

    @Test fun presetCountLimitIsInclusive() {
        assertEquals(24, PresetLimits.MAX_PRESETS)
        assertTrue(PresetLimits.MAX_PRESETS == 24)
    }

    @Test fun nameLengthLimitIsInclusive() {
        assertEquals(60, PresetLimits.MAX_NAME_LENGTH)
    }

    @Test fun encodedLimitIsInclusiveAndStricterThanTheCircuitLimit() {
        assertTrue(PresetLimits.encodedWithinLimit("x".repeat(PresetLimits.MAX_PRESET_ENCODED_LENGTH)))
        assertFalse(PresetLimits.encodedWithinLimit("x".repeat(PresetLimits.MAX_PRESET_ENCODED_LENGTH + 1)))
        assertTrue(
            "the preset bound is tighter than the autosave bound",
            PresetLimits.MAX_PRESET_ENCODED_LENGTH < CircuitLimits.MAX_ENCODED_LENGTH,
        )
        assertFalse(PresetLimits.encodedWithinLimit("x".repeat(CircuitLimits.MAX_ENCODED_LENGTH)))
    }

    @Test fun jsonLimitIsInclusive() {
        assertTrue(PresetLimits.jsonWithinLimit("x".repeat(PresetLimits.MAX_STORED_JSON_LENGTH)))
        assertFalse(PresetLimits.jsonWithinLimit("x".repeat(PresetLimits.MAX_STORED_JSON_LENGTH + 1)))
    }

    @Test fun backupBoundIsFourTimesTheDocumentBound() {
        assertEquals(
            PresetLimits.MAX_STORED_JSON_LENGTH * 4,
            PresetLimits.MAX_BACKUP_RAW_LENGTH,
        )
    }
}
