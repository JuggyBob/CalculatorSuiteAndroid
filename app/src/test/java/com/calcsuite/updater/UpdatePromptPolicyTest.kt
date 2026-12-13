package com.calcsuite.updater

import com.calcsuite.ui.update.UpdateUiState
import com.calcsuite.updater.UpdatePromptPolicy.UpdatePromptState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests of the pure rules behind the automatic check and its prompt. */
class UpdatePromptPolicyTest {

    private val none = emptySet<String>()

    @Test
    fun newerReleasePrompts() {
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "v3.0.3",
                suppressedTags = none,
                state = UpdatePromptState.Available,
            ),
        )
        // A release with no installable package is still worth announcing.
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "3.1.0",
                suppressedTags = none,
                state = UpdatePromptState.NoPackage,
            ),
        )
        // Even a stale UpToDate state must not hide a newer cached release.
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "3.0.3",
                suppressedTags = none,
                state = UpdatePromptState.UpToDate,
            ),
        )
    }

    @Test
    fun sameOrOlderReleaseDoesNotPrompt() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.3",
                latestTag = "v3.0.3",
                suppressedTags = none,
                state = UpdatePromptState.Available,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.3",
                latestTag = "3.0.2",
                suppressedTags = none,
                state = UpdatePromptState.Available,
            ),
        )
    }

    @Test
    fun suppressedTagStaysSilent() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "v3.0.3",
                suppressedTags = setOf("v3.0.3"),
                state = UpdatePromptState.Available,
            ),
        )
    }

    @Test
    fun newerTagAfterSuppressionPromptsAgain() {
        val suppressed = UpdatePromptPolicy.suppressionAfterCancel(
            tag = "v3.0.3", version = AppVersion.parse("v3.0.3"), suppressedTags = none,
        )
        assertEquals(setOf("v3.0.3", "3.0.3"), suppressed)
        assertFalse(
            UpdatePromptPolicy.shouldPrompt("3.0.2", "v3.0.3", suppressed, UpdatePromptState.Available),
        )
        assertTrue(
            UpdatePromptPolicy.shouldPrompt("3.0.3", "v3.0.4", suppressed, UpdatePromptState.Available),
        )
    }

    @Test
    fun releaseKeyNormalizesTagAndVersion() {
        assertEquals(
            "3.0.3",
            UpdatePromptPolicy.releaseKey("v3.0.3", AppVersion.parse("v3.0.3")),
        )
        assertEquals(
            "3.0.3",
            UpdatePromptPolicy.releaseKey("v3.0.3+build.7", AppVersion.parse("3.0.3")),
        )
        assertEquals("3.0.3", UpdatePromptPolicy.releaseKey("v3.0.3", null))
        assertEquals("nightly", UpdatePromptPolicy.releaseKey(" nightly ", null))
        assertNull(UpdatePromptPolicy.releaseKey("  ", null))
    }

    @Test
    fun cancelSuppressionStoresTagAndNormalizedVersion() {
        val suppressed = UpdatePromptPolicy.suppressionAfterCancel(
            tag = "v3.0.3",
            version = AppVersion.parse("v3.0.3"),
            suppressedTags = none,
        )
        assertEquals(setOf("v3.0.3", "3.0.3"), suppressed)
        assertEquals(
            suppressed,
            UpdatePromptPolicy.suppressionAfterCancel(
                tag = "v3.0.3",
                version = AppVersion.parse("3.0.3"),
                suppressedTags = suppressed,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "v3.0.3",
                suppressedTags = suppressed,
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0.3"),
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "v3.0.4",
                suppressedTags = suppressed,
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0.4"),
            ),
        )
    }

    @Test
    fun legacyRawTagSuppressionMatchesNormalizedLatestTag() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "3.0.3",
                suppressedTags = setOf("v3.0.3"),
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0.3"),
            ),
        )
    }

    @Test
    fun normalizedVersionSuppressionMatchesDifferentRawTag() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "release-42",
                suppressedTags = setOf("3.0.3"),
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0.3"),
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "3.0.2",
                latestTag = "release-42",
                suppressedTags = none,
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0.3"),
            ),
        )
    }

    @Test
    fun cancelSuppressionCanAddOneNormalizedIdentity() {
        val existing = setOf("3.0.2")
        assertEquals(
            existing + "3.0.3",
            UpdatePromptPolicy.suppressionAfterCancel(" 3.0.3 ", null, existing),
        )
        assertEquals(
            existing,
            UpdatePromptPolicy.suppressionAfterCancel("3.0.2", null, existing),
        )
    }

    @Test
    fun cancelSuppressionIgnoresBlankIdentity() {
        assertEquals(none, UpdatePromptPolicy.suppressionAfterCancel("  ", null, none))
        val existing = setOf("v3.0.2")
        assertEquals(
            existing,
            UpdatePromptPolicy.suppressionAfterCancel(null, null, existing),
        )
    }

    @Test
    fun shouldAutoCheckIsDueWhenNeverChecked() {
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(null, 10_000L))
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(0L, 10_000L))
    }

    @Test
    fun shouldAutoCheckRespectsThreeHourThrottle() {
        val last = 10_000L
        val interval = UpdatePromptPolicy.AUTO_CHECK_INTERVAL_MS
        assertEquals(3L * 60L * 60L * 1000L, interval)
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(last, last + interval - 1))
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(last, last + interval / 2))
    }

    @Test
    fun shouldAutoCheckIsDueAtExactBoundary() {
        val last = 10_000L
        val interval = UpdatePromptPolicy.AUTO_CHECK_INTERVAL_MS
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(last, last + interval))
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(last, last + interval + 1))
    }

    @Test
    fun shouldAutoCheckIsDueWhenClockMovesBackwards() {
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(10_000L, 5_000L))
    }

    @Test
    fun emptyAndNullInputsAreSafe() {
        assertFalse(UpdatePromptPolicy.shouldPrompt(null, null, none, UpdatePromptState.Available))
        assertFalse(UpdatePromptPolicy.shouldPrompt("", "", none, UpdatePromptState.Available))
        assertFalse(UpdatePromptPolicy.shouldPrompt("3.0.2", null, none, UpdatePromptState.Available))
        assertFalse(UpdatePromptPolicy.shouldPrompt("not a version", "v3.0.3", none, UpdatePromptState.Available))
        assertFalse(UpdatePromptPolicy.shouldPrompt("3.0.2", "not a version", none, UpdatePromptState.Available))
        assertFalse(UpdatePromptPolicy.shouldPrompt("3.0.2", "v3.0.3", none, UpdatePromptState.Inert))
    }


    // 28-F10 (Low): the dialogStateFor tests that pinned the deleted
    // synthesis rule were removed with the function.

    // 28-F2: equivalent spellings of one version share a suppression key.
    @Test
    fun releaseKeyUnifiesEquivalentSpellings() {
        assertEquals("3", UpdatePromptPolicy.releaseKey("v3.0", null))
        assertEquals("3", UpdatePromptPolicy.releaseKey("3.0.0", AppVersion.parse("3.0.0")))
        assertEquals(
            UpdatePromptPolicy.releaseKey("v3.0", null),
            UpdatePromptPolicy.releaseKey("03.00.0", AppVersion.parse("03.00.0")),
        )
    }

    // 28-F2: suppressing a beta must not suppress its finished release,
    // and suppressing the finished release must not suppress the beta.
    @Test
    fun betaAndFinalSuppressionStayIsolated() {
        val betaSuppression = UpdatePromptPolicy.suppressionAfterCancel(
            tag = "v4.1.0-beta1",
            version = AppVersion.parse("v4.1.0-beta1"),
            suppressedTags = none,
        )
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "4.0.0",
                latestTag = "v4.1.0",
                suppressedTags = betaSuppression,
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("4.1.0"),
            ),
        )
        val finalSuppression = UpdatePromptPolicy.suppressionAfterCancel(
            tag = "v4.1.0",
            version = AppVersion.parse("v4.1.0"),
            suppressedTags = none,
        )
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "4.0.0",
                latestTag = "v4.1.0-beta1",
                suppressedTags = finalSuppression,
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("4.1.0-beta1"),
            ),
        )
    }

    // 28-F2 scenario C: a legacy stored "3.0.0" still suppresses "v3.0".
    @Test
    fun legacySuppressedSpellingSuppressesEquivalentVersion() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                installedVersion = "2.0.0",
                latestTag = "v3.0",
                suppressedTags = setOf("3.0.0"),
                state = UpdatePromptState.Available,
                latestVersion = AppVersion.parse("3.0"),
            ),
        )
    }
}
