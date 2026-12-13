package com.calcsuite.engine.algebra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.math.BigDecimal

/** Precision guards for the shared root helpers. */
class AlgebraSupportTest {

    @Test
    fun bigSqrtKeepsAllDigitsForATinyValue() {
        // An absolute stop tolerance fires after one Newton step here, while
        // the root still has only about 32 correct digits.
        val root = BigDecimal("1.414213562373095048801688724209698E-30")
        val value = root.multiply(root)
        val result = bigSqrt(value)
        assertNotNull(result)
        assertEquals("square root lost digits: $result", 0, result!!.compareTo(root))
    }

    // ---- overflow-scale products (finding 03-1) -----------------------------

    @Test
    fun bigNthRootKeepsMantissaWhenProductOverflowsDoubleFinding03_1() {
        // 9^1000 overflows Double; the old exponent-only seed was 1 instead of 9.
        val result = bigNthRoot(BigDecimal("9").pow(1000), 1000)
        assertNotNull(result)
        assertEquals("1000th root of 9^1000: $result", 0, result!!.compareTo(BigDecimal("9")))
    }

    @Test
    fun bigNthRootOfLargePowerWithOverflowFinding03_1() {
        val result = bigNthRoot(BigDecimal("9999").pow(100), 100)
        assertNotNull(result)
        assertEquals("100th root of 9999^100: $result", 0, result!!.compareTo(BigDecimal("9999")))
    }

    @Test
    fun bigNthRootKeepsMantissaWhenProductUnderflowsDoubleFinding03_1() {
        // 0.0011^1000 underflows Double to zero; the seed must keep the mantissa.
        val result = bigNthRoot(BigDecimal("0.0011").pow(1000), 1000)
        assertNotNull(result)
        assertEquals("1000th root of 0.0011^1000: $result", 0, result!!.compareTo(BigDecimal("0.0011")))
    }

    @Test
    fun bigNthRootKeepsAllDigitsForATinyValue() {
        val root = BigDecimal("1.259921049894873164767210607278228E-20")
        val value = root.multiply(root).multiply(root)
        val result = bigNthRoot(value, 3)
        assertNotNull(result)
        assertEquals("cube root lost digits: $result", 0, result!!.compareTo(root))
    }
}
