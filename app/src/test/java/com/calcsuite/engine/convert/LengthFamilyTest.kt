package com.calcsuite.engine.convert

import com.calcsuite.engine.convert.families.LengthFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

private fun assertExact(expected: String, actual: BigDecimal) {
    assertEquals("expected $expected but was $actual", 0, actual.compareTo(BigDecimal(expected)))
}

private fun assertClose(expected: String, actual: BigDecimal, tol: String) {
    assertTrue("expected $expected \u00b1 $tol but was $actual", (actual - BigDecimal(expected)).abs() < BigDecimal(tol))
}

class LengthFamilyTest {

    @Test
    fun oneInchIsExactlyTwentyFivePointFourMillimetres() {
        assertExact("25.4", LengthFamily.convert(BigDecimal.ONE, "in", "mm").valueOrNull()!!)
    }

    @Test
    fun twelveInchesIsOneFoot() {
        assertExact("1", LengthFamily.convert(BigDecimal("12"), "in", "ft").valueOrNull()!!)
    }

    @Test
    fun oneFootAndOneYardAreExact() {
        assertExact("0.3048", LengthFamily.convert(BigDecimal.ONE, "ft", "m").valueOrNull()!!)
        assertExact("0.9144", LengthFamily.convert(BigDecimal.ONE, "yd", "m").valueOrNull()!!)
    }

    @Test
    fun oneMileIsExactly1609Point344Metres() {
        assertExact("1609.344", LengthFamily.convert(BigDecimal.ONE, "mi", "m").valueOrNull()!!)
    }

    @Test
    fun oneNauticalMileIsExactly1852Metres() {
        assertExact("1852", LengthFamily.convert(BigDecimal.ONE, "nmi", "m").valueOrNull()!!)
    }

    @Test
    fun oneKilometreIsOneThousandMetres() {
        assertExact("1000", LengthFamily.convert(BigDecimal.ONE, "km", "m").valueOrNull()!!)
    }

    @Test
    fun oneAstronomicalUnitIsExact() {
        assertExact("149597870700", LengthFamily.convert(BigDecimal.ONE, "au", "m").valueOrNull()!!)
    }

    @Test
    fun oneLightYearIsExact() {
        assertExact("9460730472580800", LengthFamily.convert(BigDecimal.ONE, "ly", "m").valueOrNull()!!)
    }

    @Test
    fun oneParsecIs648000OverPiAstronomicalUnits() {
        // 648000/pi * 149597870700 = 30856775814913672.789... m (not rounded to ...673).
        assertClose("30856775814913672.789", LengthFamily.convert(BigDecimal.ONE, "pc", "m").valueOrNull()!!, "0.001")
    }

    @Test
    fun oneAngstromIsATenthOfANanometre() {
        assertExact("0.1", LengthFamily.convert(BigDecimal.ONE, "angstrom", "nm").valueOrNull()!!)
        assertExact("0.0000000001", LengthFamily.convert(BigDecimal.ONE, "angstrom", "m").valueOrNull()!!)
    }

    @Test
    fun onePicometreAndOneDecimetre() {
        assertExact("0.001", LengthFamily.convert(BigDecimal.ONE, "pm", "nm").valueOrNull()!!)
        assertExact("10", LengthFamily.convert(BigDecimal.ONE, "dm", "cm").valueOrNull()!!)
    }

    @Test
    fun negativeLengthIsLinear() {
        assertExact("-1000", LengthFamily.convert(BigDecimal("-1"), "km", "m").valueOrNull()!!)
    }

    @Test
    fun zeroStaysZero() {
        assertEquals(0, LengthFamily.convert(BigDecimal.ZERO, "mi", "km").valueOrNull()!!.signum())
    }

    @Test
    fun roundTripMiles() {
        val there = LengthFamily.convert(BigDecimal("70"), "mi", "m").valueOrNull()!!
        val back = LengthFamily.convert(there, "m", "mi").valueOrNull()!!
        assertClose("70", back, "1e-12")
    }

    @Test
    fun unknownUnitIsRejected() {
        assertTrue(LengthFamily.convert(BigDecimal.ONE, "m", "furlong") is com.calcsuite.core.CalcResult.Err)
    }
}
