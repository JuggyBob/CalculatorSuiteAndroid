package com.calcsuite.ui.tools.finance

import com.calcsuite.engine.finance.InterestMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Finding 21-F2: an invalid contribution typed in Compound mode must not
 * block the Simple-mode result once the (Compound-only) contributions
 * panel is hidden.
 */
class InterestContributionGateTest {

    @Test
    fun contributionErrorBlocksCompoundResult() {
        assertTrue(contributionErrorBlocksResult(InterestMode.COMPOUND, hasContributionError = true))
    }

    @Test
    fun contributionErrorDoesNotBlockSimpleResult() {
        assertFalse(contributionErrorBlocksResult(InterestMode.SIMPLE, hasContributionError = true))
    }

    @Test
    fun noContributionErrorBlocksNothing() {
        assertFalse(contributionErrorBlocksResult(InterestMode.COMPOUND, hasContributionError = false))
        assertFalse(contributionErrorBlocksResult(InterestMode.SIMPLE, hasContributionError = false))
    }
}
