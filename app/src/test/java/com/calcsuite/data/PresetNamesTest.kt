package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetNamesTest {

    private val tool = "other.electrical_circuits"
    private val otherTool = "algebra.example"

    private fun preset(id: String, name: String, toolId: String = tool) = CircuitPreset(
        id = id,
        toolId = toolId,
        name = name,
        encoded = "v2",
        createdAt = 1L,
        updatedAt = 1L,
    )

    @Test fun trimsAndCollapsesWhitespace() {
        val result = PresetNames.validate("  Lab    bench  ", emptyList(), tool)
        assertTrue(result is PresetNameResult.Valid)
        assertEquals("Lab bench", (result as PresetNameResult.Valid).name)
    }

    @Test fun blankAndOverlongNamesAreRejected() {
        assertTrue(PresetNames.validate("     ", emptyList(), tool) is PresetNameResult.Blank)
        assertTrue(
            PresetNames.validate("x".repeat(PresetLimits.MAX_NAME_LENGTH + 1), emptyList(), tool)
                is PresetNameResult.TooLong,
        )
        assertTrue(
            PresetNames.validate("x".repeat(PresetLimits.MAX_NAME_LENGTH), emptyList(), tool)
                is PresetNameResult.Valid,
        )
    }

    @Test fun controlCharactersAreRejectedBeforeWhitespaceCollapsing() {
        for (name in listOf("Lab\nBench", "Lab\rBench", "Lab\tBench", "Lab\u0000Bench")) {
            assertTrue(
                name,
                PresetNames.validate(name, emptyList(), tool) is PresetNameResult.HasControlChar,
            )
        }
    }

    @Test fun duplicatesAreCaseInsensitiveAndScopedByTool() {
        val existing = listOf(preset("1", "Lab"))
        assertTrue(PresetNames.validate("  lab  ", existing, tool) is PresetNameResult.Duplicate)
        assertTrue(PresetNames.validate("LAB", existing, tool) is PresetNameResult.Duplicate)
        assertTrue(PresetNames.validate("Lab", existing, otherTool) is PresetNameResult.Valid)
    }

    @Test fun renameExcludesItsOwnRecord() {
        val existing = listOf(preset("1", "Lab"), preset("2", "Bench"))
        val result = PresetNames.validate("Lab", existing, tool, excludingId = "1")
        assertTrue(result is PresetNameResult.Valid)
        assertTrue(PresetNames.validate("lab", existing, tool, excludingId = "2") is PresetNameResult.Duplicate)
    }

    @Test fun overwriteKeepsTheSameNameValid() {
        val existing = listOf(preset("1", "Lab"))
        assertTrue(
            PresetNames.validate("Lab", existing, tool, excludingId = "1") is PresetNameResult.Valid,
        )
    }
}
