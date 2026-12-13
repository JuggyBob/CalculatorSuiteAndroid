package com.calcsuite.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 25-F23: each provider has its own model preference key, so switching
 * provider can never offer the previous provider's model to the new one.
 */
class AiConfigModelTest {

    @Test fun everyProviderHasItsOwnModelKey() {
        val names = AiProvider.entries.map { AiConfigState.modelKeyName(it.id) }
        assertEquals(names.size, names.toSet().size)
        for (name in names) {
            assertTrue("key must be namespaced: $name", name.startsWith("ai_model_"))
        }
    }

    @Test fun theSettingsProjectionKeepsTheResolvedModel() {
        val settings = AiConfigState.settings(
            providerId = AiProvider.ANTHROPIC.id,
            model = "some-model",
            credential = null,
        )
        assertEquals(AiProvider.ANTHROPIC, settings.provider)
        assertEquals("some-model", settings.model)
        assertFalse(settings.hasKey)
    }
}