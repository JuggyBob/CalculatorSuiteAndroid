package com.calcsuite.ui.tools.health

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Finding 21-F7: switching metric/imperial must convert the typed mass
 * instead of silently reinterpreting the same number in the other system.
 * Values cross-checked with exact decimal arithmetic (1 lb = 0.45359237 kg).
 */
class BmiMassConversionTest {

    @Test
    fun kilogramsConvertToPoundsOnSwitchToImperial() {
        assertEquals("154.3236", convertBmiMassText("70", fromMetric = true))
        assertEquals("155.4259", convertBmiMassText("70.5", fromMetric = true))
        assertEquals("155.4259", convertBmiMassText("70,5", fromMetric = true))
    }

    @Test
    fun poundsConvertToKilogramsOnSwitchToMetric() {
        assertEquals("70", convertBmiMassText("154.3236", fromMetric = false))
        assertEquals("99.7903", convertBmiMassText("220", fromMetric = false))
    }

    @Test
    fun roundTripPreservesTheTypedMass() {
        val pounds = convertBmiMassText("70.25", fromMetric = true)
        assertEquals("154.8747", pounds)
        assertEquals("70.25", convertBmiMassText(pounds, fromMetric = false))
    }

    @Test
    fun blankOrUnparseableMassIsLeftUnchanged() {
        assertEquals("", convertBmiMassText("", fromMetric = true))
        assertEquals("-", convertBmiMassText("-", fromMetric = true))
        assertEquals("abc", convertBmiMassText("abc", fromMetric = false))
    }
}
