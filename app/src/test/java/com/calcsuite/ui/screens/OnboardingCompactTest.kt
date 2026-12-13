package com.calcsuite.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests for the onboarding compact-layout decision (finding 27-F15).
 *
 * Compact used to depend only on height (< 640dp), so a ~700dp phone at
 * font scale 1.3 kept the tall chrome and page 2's nine category bullets
 * clipped below the footer, unreachable. Large font scales now count as
 * compact too, and the page body is always scrollable.
 */
class OnboardingCompactTest {

    @Test fun tallViewportAtNormalFontScaleIsNotCompact() {
        assertFalse(onboardingIsCompact(screenHeightDp = 700, fontScale = 1f))
        assertFalse(onboardingIsCompact(screenHeightDp = 640, fontScale = 1f))
    }

    @Test fun shortViewportIsCompactAtNormalFontScale() {
        assertTrue(onboardingIsCompact(screenHeightDp = 639, fontScale = 1f))
        assertTrue(onboardingIsCompact(screenHeightDp = 320, fontScale = 1f))
    }

    @Test fun largeFontScaleIsCompactOnMidHeightViewports() {
        // The reported scenario: ~700dp tall at font scale 1.3.
        assertTrue(onboardingIsCompact(screenHeightDp = 700, fontScale = 1.3f))
        assertTrue(onboardingIsCompact(screenHeightDp = 800, fontScale = 1.5f))
    }

    @Test fun fontScaleThresholdIsExclusive() {
        assertFalse(onboardingIsCompact(screenHeightDp = 700, fontScale = 1.15f))
        assertTrue(onboardingIsCompact(screenHeightDp = 700, fontScale = 1.16f))
    }

    @Test fun onboardingUsesFontScaleAndAlwaysScrollablePageBody() {
        val source = File(sourceRoot(), "ui/screens/OnboardingScreen.kt").readText()
        assertTrue("decision must use the pure helper", source.contains("onboardingIsCompact("))
        assertTrue("font scale must come from LocalDensity", source.contains("LocalDensity.current.fontScale"))
        val start = source.indexOf("private fun WelcomePageContent(")
        val end = source.indexOf("Rounded tile holding")
        assertTrue("WelcomePageContent not found", start >= 0)
        assertTrue("WelcomePageContent end not found", end > start)
        val body = source.substring(start, end)
        assertTrue("page body must always scroll", body.contains(".verticalScroll(rememberScrollState())"))
        assertFalse(
            "scrolling must not depend on compact",
            body.contains("if (compact) Modifier.verticalScroll"),
        )
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}
