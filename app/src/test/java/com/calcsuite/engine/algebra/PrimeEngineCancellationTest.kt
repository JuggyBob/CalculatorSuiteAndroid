package com.calcsuite.engine.algebra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

/** The cooperative checks must stop every long-running prime path promptly. */
class PrimeEngineCancellationTest {

    private class Abort : RuntimeException("cancelled")

    private val abort = { throw Abort() }

    @Test(expected = Abort::class)
    fun primalityCheckStopsOnCancel() {
        // Above the small-prime table, so the check reaches the Miller-Rabin
        // rounds where the callback is consulted.
        PrimeEngine.isPrime(BigInteger("1000003"), abort)
    }

    @Test(expected = Abort::class)
    fun factorizationStopsOnCancel() {
        PrimeEngine.factorizeDetailed(BigInteger("1000000007"), abort)
    }

    @Test(expected = Abort::class)
    fun neighbourSearchStopsOnCancel() {
        PrimeEngine.nextPrime(BigInteger("1000003"), abort)
    }

    @Test
    fun defaultCallbackKeepsTheEverydayAnswers() {
        assertEquals(true, PrimeEngine.isPrime(BigInteger("97")).isPrime)
        val factors = PrimeEngine.factorize(BigInteger("360"))
        assertTrue(factors is com.calcsuite.core.CalcResult.Ok)
        assertEquals(
            listOf(
                BigInteger.valueOf(2L), BigInteger.valueOf(2L), BigInteger.valueOf(2L),
                BigInteger.valueOf(3L), BigInteger.valueOf(3L), BigInteger.valueOf(5L),
            ),
            (factors as com.calcsuite.core.CalcResult.Ok).value,
        )
        assertEquals(BigInteger("101"), PrimeEngine.nextPrime(BigInteger("97")).valueOrNull())
        assertEquals(BigInteger("89"), PrimeEngine.previousPrime(BigInteger("97")))
    }
}
