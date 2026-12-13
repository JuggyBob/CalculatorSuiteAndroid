package com.calcsuite.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L (slice 28) Low-pass tests: 28-F14 — the signature pre-check means
 * "same signers", not "any signer overlaps" (a historical certificate of
 * the installed app, or one shared signer of several, no longer passes).
 */
class ApkInstallerSignatureTest {

    private fun sig(vararg bytes: Int) = bytes.map { it.toByte() }.toByteArray()

    @Test fun identicalSignerSetsMatchInAnyOrder() {
        assertTrue(sameSignatureSet(listOf(sig(1), sig(2)), listOf(sig(2), sig(1))))
        assertTrue(sameSignatureSet(listOf(sig(1)), listOf(sig(1))))
        assertTrue(sameSignatureSet(emptyList(), emptyList()))
    }

    @Test fun oneDifferentSignerFailsEvenWhenAnotherMatches() {
        assertFalse(sameSignatureSet(listOf(sig(1), sig(3)), listOf(sig(1), sig(2))))
    }

    @Test fun anExtraHistoricalSignerFails() {
        assertFalse(sameSignatureSet(listOf(sig(1)), listOf(sig(1), sig(2))))
        assertFalse(sameSignatureSet(listOf(sig(1), sig(2)), listOf(sig(1))))
    }

    @Test fun duplicateSignersAreCounted() {
        assertFalse(sameSignatureSet(listOf(sig(1), sig(1)), listOf(sig(1), sig(2))))
    }
}
