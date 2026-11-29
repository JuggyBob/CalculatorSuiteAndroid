package com.calcsuite.engine.algebra.inequality

import com.calcsuite.core.Rat
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Out-of-range decimal literals must be rejected, not turned into zero. */
class InequalityDecimalRangeTest {

    @Test fun outOfRangeExponentIsRejectedByTheParser() {
        // Used to decode as Rat.ZERO, so this solved as 0*x < 1 (all reals).
        val message = try {
            InequalityParser.parse("1e10001*x < 1", expectedVariables = 1)
            throw AssertionError("the literal must be rejected, not read as zero")
        } catch (e: InequalityParseException) {
            e.message ?: ""
        }
        assertTrue("the error names the number: $message", message.contains("not a number"))
    }

    @Test fun negativeOutOfRangeExponentIsRejectedToo() {
        val message = try {
            InequalityParser.parse("1e-10001*x < 1", expectedVariables = 1)
            throw AssertionError("the literal must be rejected")
        } catch (e: InequalityParseException) {
            e.message ?: ""
        }
        assertTrue(message.contains("not a number"))
    }

    @Test fun ratBoundaryStillAcceptsOrdinaryScientificNotation() {
        assertNotNull(Rat.ofDecimalOrNull("1e10000"))
        assertNull(Rat.ofDecimalOrNull("1e10001"))
        assertNull(Rat.ofDecimalOrNull("1e-10001"))
        assertNull(Rat.ofDecimalOrNull("0." + "0".repeat(Rat.MAX_DECIMAL_SCALE + 1) + "1"))
        assertNotNull(Rat.ofDecimalOrNull("0.5"))
    }
}
