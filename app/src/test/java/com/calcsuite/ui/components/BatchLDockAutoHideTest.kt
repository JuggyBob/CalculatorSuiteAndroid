package com.calcsuite.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch L: 19-12 multi-touch tap-away during a lens hold. */
class BatchLDockAutoHideTest {

    @Test
    fun tapAwayIgnoredWhileGestureActive19_12() {
        val state = DockAutoHideState()
        state.onGestureStart(nowMs = 100)
        state.onTapAway(nowMs = 200)
        assertTrue("bar must stay while the lens gesture is active", state.isVisible)
        state.onGestureEnd(nowMs = 300)
        state.onTapAway(nowMs = 400)
        assertFalse("tap-away hides once the gesture ended", state.isVisible)
    }

    @Test
    fun tapAwayHidesWhenIdle19_12() {
        val state = DockAutoHideState()
        state.onTapAway(nowMs = 100)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }
}
