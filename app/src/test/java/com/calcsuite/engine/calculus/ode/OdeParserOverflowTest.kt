package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertTrue
import org.junit.Test

/** An overflowing derivative order must be reported, not wrapped to first order. */
class OdeParserOverflowTest {

    @Test fun overflowingDerivativeOrderIsAnError() {
        for (equation in listOf(
            "d2147483648y/dx = 2y",
            "d99999999999999999999y/dx = 2y",
            "d9999999999y/dx = 2y",
        )) {
            val result = OdeParser.parse(equation)
            assertTrue("'$equation' must be rejected but was $result", result is CalcResult.Err)
            val message = (result as CalcResult.Err).error.message
            assertTrue("the error must explain the limit: $message", message.contains("order"))
        }
    }

    @Test fun ordinaryDerivativeNotationsStillWork() {
        assertTrue(OdeParser.parse("dy/dx = 2y") is CalcResult.Ok)
        assertTrue(OdeParser.parse("d2y/dx2 + y = x") is CalcResult.Ok)
        assertTrue(OdeParser.parse("y′ + y = x") is CalcResult.Ok)
    }
}
