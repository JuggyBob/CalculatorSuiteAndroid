package com.calcsuite.ui.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two channel buttons and the GitHub star card only ever pass the app's
 * own constants, but the guard is kept strict on purpose: a future caller must
 * not be able to turn a crafted string into an ACTION_VIEW intent. Surrounding
 * whitespace is the one and only normalisation performed before the exact,
 * case-sensitive match.
 */
class SupportLinksTest {

    @Test
    fun exactMainAndCodingUrlsAreAccepted() {
        assertTrue(isAllowedSupportUrl(MAIN_CHANNEL_URL))
        assertTrue(isAllowedSupportUrl(CODING_CHANNEL_URL))
        assertTrue(isAllowedSupportUrl("https://youtube.com/@juggybob"))
        assertTrue(isAllowedSupportUrl("https://youtube.com/@juggycode"))
    }

    @Test
    fun exactGitHubRepoUrlIsAccepted() {
        assertEquals("https://github.com/JuggyBob/CalculatorSuiteAndroid", GITHUB_REPO_URL)
        assertTrue(isAllowedSupportUrl(GITHUB_REPO_URL))
        assertTrue(isAllowedSupportUrl("https://github.com/JuggyBob/CalculatorSuiteAndroid"))
        assertTrue(isAllowedSupportUrl("  $GITHUB_REPO_URL  "))
    }

    @Test
    fun githubLookalikesAreRejected() {
        assertFalse(isAllowedSupportUrl("http://github.com/JuggyBob/CalculatorSuiteAndroid"))
        assertFalse(isAllowedSupportUrl("https://www.github.com/JuggyBob/CalculatorSuiteAndroid"))
        assertFalse(isAllowedSupportUrl("https://github.com/juggybob/CalculatorSuiteAndroid"))
        assertFalse(isAllowedSupportUrl("https://github.com/JuggyBob/CalculatorSuiteAndroid2"))
        assertFalse(isAllowedSupportUrl("https://github.com/JuggyBob/OtherRepo"))
        assertFalse(isAllowedSupportUrl("$GITHUB_REPO_URL/"))
        assertFalse(isAllowedSupportUrl("$GITHUB_REPO_URL?tab=stars"))
        assertFalse(isAllowedSupportUrl("https://github.com.evil.example/JuggyBob/CalculatorSuiteAndroid"))
    }

    @Test
    fun surroundingWhitespaceIsTrimmedBeforeTheExactMatch() {
        assertTrue(isAllowedSupportUrl("  $MAIN_CHANNEL_URL  "))
        assertTrue(isAllowedSupportUrl("\t${CODING_CHANNEL_URL}\n"))
        // Only the edges are trimmed: inner whitespace is not accepted.
        assertFalse(isAllowedSupportUrl("https:// youtube.com/@juggybob"))
    }

    @Test
    fun httpSchemeIsRejected() {
        assertFalse(isAllowedSupportUrl("http://youtube.com/@juggybob"))
        assertFalse(isAllowedSupportUrl("http://youtube.com/@juggycode"))
    }

    @Test
    fun wwwHostIsRejected() {
        assertFalse(isAllowedSupportUrl("https://www.youtube.com/@juggybob"))
        assertFalse(isAllowedSupportUrl("https://www.youtube.com/@juggycode"))
    }

    @Test
    fun otherChannelsAndLookalikeHostsAreRejected() {
        assertFalse(isAllowedSupportUrl("https://youtube.com/@other"))
        assertFalse(isAllowedSupportUrl("https://youtube.com/@juggybob2"))
        assertFalse(isAllowedSupportUrl("https://youtube.com.evil.example/@juggybob"))
        assertFalse(isAllowedSupportUrl("https://evil.example/youtube.com/@juggybob"))
    }

    @Test
    fun shortYouTuBeLinkIsRejected() {
        assertFalse(isAllowedSupportUrl("https://youtu.be/juggybob"))
        assertFalse(isAllowedSupportUrl("https://www.youtu.be/@juggybob"))
    }

    @Test
    fun nonWebSchemesAreRejected() {
        assertFalse(isAllowedSupportUrl("javascript:alert(1)"))
        assertFalse(isAllowedSupportUrl("intent://youtube.com/@juggybob#Intent;scheme=evil;end"))
    }

    @Test
    fun extraQueryFragmentOrPathIsRejected() {
        assertFalse(isAllowedSupportUrl("$MAIN_CHANNEL_URL?feature=share"))
        assertFalse(isAllowedSupportUrl("$MAIN_CHANNEL_URL#videos"))
        assertFalse(isAllowedSupportUrl("$MAIN_CHANNEL_URL/"))
        assertFalse(isAllowedSupportUrl("$MAIN_CHANNEL_URL/videos"))
    }

    @Test
    fun caseChangesAreRejected() {
        assertFalse(isAllowedSupportUrl("HTTPS://youtube.com/@juggybob"))
        assertFalse(isAllowedSupportUrl("https://YOUTUBE.com/@juggybob"))
        assertFalse(isAllowedSupportUrl("https://youtube.com/@JuggyBob"))
    }

    @Test
    fun emptyAndWhitespaceOnlyUrlsAreRejected() {
        assertFalse(isAllowedSupportUrl(""))
        assertFalse(isAllowedSupportUrl(" "))
        assertFalse(isAllowedSupportUrl("   \t\n  "))
    }
}
