package com.calcsuite.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests of process eligibility and session-only startup dismissal. */
class StartupUpdatePolicyTest {

    @Test
    fun startupCheckRequiresEveryCondition() {
        assertFalse(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = false,
                online = true,
                alreadyDone = false,
                stateIsIdle = true,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = false,
                alreadyDone = false,
                stateIsIdle = true,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = true,
                stateIsIdle = true,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = false,
                stateIsIdle = false,
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = false,
                stateIsIdle = true,
            ),
        )
    }

    @Test
    fun oneAttemptPerProcessCoversSlowAndFailedChecks() {
        var alreadyDone = false
        assertTrue(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = alreadyDone,
                stateIsIdle = true,
            ),
        )
        alreadyDone = true
        assertFalse(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = alreadyDone,
                stateIsIdle = true,
            ),
        )
    }

    @Test
    fun recentThreeHourThrottleNeverSkipsStartupCheck() {
        val now = 50_000L
        val lastAutoCheck = now - 1_000L
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(lastAutoCheck, now))
        assertTrue(
            UpdatePromptPolicy.shouldRunStartupCheck(
                enabled = true,
                online = true,
                alreadyDone = false,
                stateIsIdle = true,
            ),
        )
    }

    @Test
    fun cancelDismissesOnlyTheSameReleaseForThisProcess() {
        assertTrue(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                eligible = true,
                releaseKey = "3.1.1",
                dismissedStartupKey = null,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                eligible = true,
                releaseKey = "3.1.1",
                dismissedStartupKey = "3.1.1",
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                eligible = true,
                releaseKey = "3.1.2",
                dismissedStartupKey = "3.1.1",
            ),
        )
    }

    @Test
    fun missingIdentityOrIneligibleStateNeverPrompts() {
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                eligible = true,
                releaseKey = null,
                dismissedStartupKey = null,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                eligible = false,
                releaseKey = "3.1.1",
                dismissedStartupKey = null,
            ),
        )
    }
}
