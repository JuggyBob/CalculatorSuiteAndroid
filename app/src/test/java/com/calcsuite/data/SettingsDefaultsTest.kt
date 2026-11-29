package com.calcsuite.data

import org.junit.Assert.assertFalse
import org.junit.Test

/** Defaults that must remain safe for existing installs and fresh installs. */
class SettingsDefaultsTest {

    @Test
    fun startupUpdateCheckIsOptIn() {
        assertFalse(Settings().checkOnStart)
        assertFalse(Settings.DEFAULT.checkOnStart)
    }

    @Test
    fun completingOnboardingDoesNotEnableStartupChecks() {
        val settings = Settings(onboardingComplete = true)
        assertFalse(settings.checkOnStart)
    }
}
