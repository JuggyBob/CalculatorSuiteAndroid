package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

/** The capped reader stops promptly when the caller signals cancellation. */
class RateLimitsCancellationTest {

    @Test fun cancellationStopsReadingEarly() {
        val text = "x".repeat(RateLimits.MAX_RESPONSE_CHARS)
        var reads = 0
        val result = RateLimits.readTextCapped(StringReader(text), RateLimits.MAX_RESPONSE_CHARS) {
            reads++ >= 1
        }
        assertTrue("must stop well before the cap", result.length < RateLimits.MAX_RESPONSE_CHARS)
        assertTrue("must have read something", result.isNotEmpty())
    }

    @Test fun withoutCancellationTheCapIsStillHonoured() {
        val result = RateLimits.readTextCapped(StringReader("a".repeat(20)), 7)
        assertEquals("aaaaaaa", result)
    }
}
