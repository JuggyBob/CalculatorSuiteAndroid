package com.calcsuite.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules that decide whether a published release is newer than the app that
 * is installed.
 */
class AppVersionTest {

    @Test fun anOlderInstalledVersionIsOlder() {
        val installed = AppVersion.parse("3.0.1")!!
        val latest = AppVersion.parse("3.0.2")!!
        assertTrue("3.0.2 is newer than 3.0.1", latest.isNewerThan(installed))
        assertFalse("3.0.1 is not newer than 3.0.2", installed.isNewerThan(latest))
    }

    @Test fun theSameVersionIsNotNewer() {
        val installed = AppVersion.parse("3.0.1")!!
        val latest = AppVersion.parse("3.0.1")!!
        assertFalse("the same version is not newer", latest.isNewerThan(installed))
    }

    @Test fun aNewerInstalledVersionIsNeverOfferedADowngrade() {
        val installed = AppVersion.parse("3.1.0")!!
        val release = AppVersion.parse("3.0.2")!!
        assertFalse("an older release is not newer", release.isNewerThan(installed))
    }

    @Test fun aLeadingVIsAllowed() {
        val tagged = AppVersion.parse("v3.0.2")
        assertNotNull("a tag with a v is a version", tagged)
        assertEquals("the v is not part of the version", "3.0.2", tagged!!.text)
        assertTrue("v3.0.2 is newer than 3.0.1", tagged.isNewerThan(AppVersion.parse("3.0.1")!!))
    }

    @Test fun multiDigitPartsAreComparedAsNumbers() {
        // As text, "9" is larger than "10". As versions, it is not.
        val nine = AppVersion.parse("0.0.9")!!
        val ten = AppVersion.parse("0.0.10")!!
        assertTrue("0.0.10 is newer than 0.0.9", ten.isNewerThan(nine))
        assertFalse("0.0.9 is not newer than 0.0.10", nine.isNewerThan(ten))
    }

    @Test fun aMissingPartCountsAsZero() {
        val three = AppVersion.parse("3")!!
        val threeZero = AppVersion.parse("3.0")!!
        assertFalse("3 and 3.0 are the same version", threeZero.isNewerThan(three))
        assertFalse("3 and 3.0 are the same version", three.isNewerThan(threeZero))
    }

    @Test fun aMalformedVersionIsNotAVersion() {
        assertNull("an empty text is not a version", AppVersion.parse(""))
        assertNull("letters are not a version", AppVersion.parse("three"))
        assertNull("a missing part is not a version", AppVersion.parse("3..1"))
        assertNull("a part with letters is not a version", AppVersion.parse("3.0.x"))
        assertNull("a version with only a v is not a version", AppVersion.parse("v"))
    }

    @Test fun aPreReleaseIsOlderThanTheFinishedVersion() {
        val beta = AppVersion.parse("3.1.0-beta1")!!
        val finished = AppVersion.parse("3.1.0")!!
        assertTrue("the finished version is newer", finished.isNewerThan(beta))
        assertFalse("the pre-release is not newer", beta.isNewerThan(finished))
    }

    @Test fun preReleasePartsAreComparedAsNumbers() {
        val first = AppVersion.parse("3.1.0-rc.2")!!
        val second = AppVersion.parse("3.1.0-rc.10")!!
        assertTrue("rc.10 is newer than rc.2", second.isNewerThan(first))
    }

    // 28-F3 (Low): word segments compare in alpha/numeric runs, so a
    // trailing number inside the word is compared as a number — beta10 is
    // newer than beta2 instead of sorting before it as plain text (the
    // former pin asserted the lexical bug).
    @Test fun preReleaseWordsWithTrailingNumbersCompareNaturally() {
        val beta2 = AppVersion.parse("3.1.0-beta2")!!
        val beta10 = AppVersion.parse("3.1.0-beta10")!!
        assertTrue("beta10 is newer than beta2", beta10.isNewerThan(beta2))
        assertTrue("beta2 is older than beta10", beta2 < beta10)
        val alpha = AppVersion.parse("3.1.0-alpha")!!
        val alpha1 = AppVersion.parse("3.1.0-alpha1")!!
        assertTrue("alpha1 is newer than alpha", alpha1.isNewerThan(alpha))
        // A leading-zero spelling of the same run compares equal.
        assertEquals(0, AppVersion.parse("3.1.0-beta02")!!.compareTo(beta2))
    }

    // 28-F3 (Low): digit runs inside a word segment are normalised in the
    // suppression key too, so beta02 and beta2 are the same release.
    @Test fun canonicalKeyNormalisesDigitRunsInsidePreReleaseWords() {
        assertEquals(
            AppVersion.parse("4.1.0-beta2")!!.canonicalKey(),
            AppVersion.parse("4.1.0-beta02")!!.canonicalKey(),
        )
        assertEquals("4.1-beta10", AppVersion.parse("4.1.0-beta10")!!.canonicalKey())
    }

    @Test fun aVersionWithTextKeepsItsText() {
        val version = AppVersion.parse("3.0.1")!!
        assertEquals("the version reads as itself", "3.0.1", version.text)
    }

    // 28-F2: the pre-release suffix survives into the displayed text, so a
    // beta never displays as the finished version of the same number.
    @Test fun preReleaseSuffixIsKeptInText() {
        assertEquals("4.1.0-beta2", AppVersion.parse("4.1.0-beta2")!!.text)
        assertEquals("4.1.0-beta2", AppVersion.parse("v4.1.0-beta2")!!.text)
        assertEquals("3.1.0-rc.2", AppVersion.parse("3.1.0-rc.2")!!.text)
    }

    // 28-F2: leading zeros are canonicalised in the displayed text.
    @Test fun leadingZerosAreCanonicalisedInText() {
        assertEquals("4.0.1", AppVersion.parse("04.00.01")!!.text)
        assertEquals("4.0.1-beta.1", AppVersion.parse("v04.0.1-beta.1+build.7")!!.text)
    }

    // 28-F2: one suppression identity per version, however it was written,
    // with the pre-release suffix kept so beta and final never collide.
    @Test fun canonicalKeyTrimsTrailingZeroParts() {
        assertEquals("3", AppVersion.parse("3.0")!!.canonicalKey())
        assertEquals("3", AppVersion.parse("3.0.0")!!.canonicalKey())
        assertEquals("3", AppVersion.parse("03.00.0")!!.canonicalKey())
        assertEquals("0", AppVersion.parse("0.0.0")!!.canonicalKey())
        assertEquals("3.0.3", AppVersion.parse("3.0.3")!!.canonicalKey())
        assertEquals("3.0.3", AppVersion.parse("v3.0.3+build.7")!!.canonicalKey())
    }

    @Test fun canonicalKeyKeepsPreReleaseDistinctFromFinal() {
        assertEquals("4.1-beta1", AppVersion.parse("4.1.0-beta1")!!.canonicalKey())
        assertEquals("4.1", AppVersion.parse("4.1.0")!!.canonicalKey())
        assertFalse(
            AppVersion.parse("4.1.0-beta1")!!.canonicalKey() ==
                AppVersion.parse("4.1.0")!!.canonicalKey(),
        )
        assertEquals(
            AppVersion.parse("4.1.0-rc.2")!!.canonicalKey(),
            AppVersion.parse("4.1.0-rc.02")!!.canonicalKey(),
        )
    }
}
