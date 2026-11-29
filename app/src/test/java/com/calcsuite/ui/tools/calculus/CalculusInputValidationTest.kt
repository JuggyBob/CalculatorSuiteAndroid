package com.calcsuite.ui.tools.calculus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A malformed field must be rejected, never replaced by a zero or a default:
 * a replacement would make the displayed result answer a different problem.
 */
class CalculusInputValidationTest {

    @Test fun finiteDoubleRejectsMalformedAndNonFiniteText() {
        assertEquals(1.5, CalculusInputValidation.finiteDouble("1,5")!!, 0.0)
        assertEquals(-2.0, CalculusInputValidation.finiteDouble("  -2  ")!!, 0.0)
        for (bad in listOf("", "   ", "nope", "1,nope", "NaN", "Infinity", "-Infinity")) {
            assertNull("'$bad' must be rejected", CalculusInputValidation.finiteDouble(bad))
        }
    }

    @Test fun boundedIntRejectsMalformedAndOutOfRangeValues() {
        assertEquals(3, CalculusInputValidation.boundedInt("3", 0, 60))
        assertNull(CalculusInputValidation.boundedInt("61", 0, 60))
        assertNull(CalculusInputValidation.boundedInt("-1", 0, 60))
        assertNull(CalculusInputValidation.boundedInt("4294967297", 0, 60))
        assertNull(CalculusInputValidation.boundedInt("abc", 0, 60))
    }

    @Test fun doubleListRejectsTheWholeListWhenOneTokenIsBad() {
        assertEquals(listOf(0.0, 1.0, 0.0), CalculusInputValidation.finiteDoubleList("0, 1, 0"))
        assertNull("0,nope,1 must not become 0,0,1", CalculusInputValidation.finiteDoubleList("0,nope,1"))
        assertNull(CalculusInputValidation.finiteDoubleList("1,NaN"))
        assertNull(CalculusInputValidation.finiteDoubleList(""))
    }

    @Test fun pairsRejectOddLengthsAndBadTokens() {
        val pairs = CalculusInputValidation.finiteDoublePairs("0, 1, 0, 1")
        assertEquals(2, pairs!!.size)
        assertEquals(0.0, pairs[0][0], 0.0)
        assertEquals(1.0, pairs[0][1], 0.0)
        assertNull("a trailing value must not be dropped", CalculusInputValidation.finiteDoublePairs("0, 1, 2"))
        assertNull(CalculusInputValidation.finiteDoublePairs("0, nope"))
    }

    @Test fun oversizedPastedListsAreRejectedBeforeSplitting() {
        val huge = "1,".repeat(CalculusInputValidation.MAX_LIST_TEXT_LENGTH)
        assertNull(CalculusInputValidation.finiteDoubleList(huge))
        assertNull(CalculusInputValidation.finiteDoublePairs(huge))
    }

    @Test fun scientificAndSignedValuesKeepTheirValue() {
        assertEquals(1e-3, CalculusInputValidation.finiteDouble("1e-3")!!, 1e-15)
        assertEquals(4.0, CalculusInputValidation.finiteDouble("+4")!!, 0.0)
        assertTrue(CalculusInputValidation.finiteDouble("1e309") == null)
    }
}
