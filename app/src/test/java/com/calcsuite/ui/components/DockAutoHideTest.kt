package com.calcsuite.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM-only tests for the dock auto-hide state machine (no Android/Compose dependencies). */
class DockAutoHideTest {

    @Test
    fun exactBoundaryHidesAndOneMsBeforeDoesNot() {
        val state = DockAutoHideState()
        state.onInteraction(1_000L)

        state.onTick(3_999L) // idle 2999 ms
        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)

        state.onTick(4_000L) // idle exactly 3000 ms
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }

    @Test
    fun interactionResetsIdleTimer() {
        val state = DockAutoHideState()
        state.onInteraction(0L)
        state.onTick(2_999L)
        assertTrue(state.isVisible)

        state.onInteraction(3_000L)
        state.onTick(5_999L) // idle 2999 ms since the interaction
        assertTrue(state.isVisible)
        state.onTick(6_000L) // idle 3000 ms
        assertFalse(state.isVisible)
    }

    @Test
    fun repeatedTicksAreIdempotent() {
        val state = DockAutoHideState()
        state.onInteraction(0L)
        state.onTick(3_000L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)

        repeat(5) { offset -> state.onTick(9_000L + offset) }
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)

        state.onInteraction(10_000L)
        state.onInteraction(10_001L)
        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)
    }

    @Test
    fun backwardsClockDoesNotHide() {
        val state = DockAutoHideState()
        state.onInteraction(10_000L)

        state.onTick(10_100L)
        assertTrue(state.isVisible)
        state.onTick(9_000L) // earlier than the previous tick: ignored
        assertTrue(state.isVisible)

        state.onInteraction(20_000L)
        state.onTick(19_999L) // earlier than the last interaction: cannot hide
        assertTrue(state.isVisible)

        state.onTick(23_000L) // forward clock, 3000 ms since 20_000
        assertFalse(state.isVisible)
    }

    @Test
    fun gesturePausesHideAndTimerRestartsOnGestureEnd() {
        val state = DockAutoHideState()
        state.onGestureStart(0L)
        state.onTick(10_000L)
        assertTrue(state.isVisible) // never hide mid-gesture

        state.onGestureEnd(10_000L)
        state.onTick(12_999L)
        assertTrue(state.isVisible)
        state.onTick(13_000L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }

    @Test
    fun tapAwayHidesImmediatelyAndKeepsHandle() {
        val state = DockAutoHideState()
        state.onInteraction(0L)
        state.onTapAway(100L)

        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
        state.onTick(10_000L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }

    @Test
    fun tapAwayIgnoredDuringGestureButHidesAfterItEnds() {
        // 19-12: a second-finger page tap during a lens hold must not hide the
        // bar or disturb the active gesture; tap-away hides once it has ended.
        val state = DockAutoHideState()
        state.onGestureStart(0L)
        state.onTapAway(50L)

        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)
        state.onGestureEnd(100L)
        state.onTapAway(150L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }

    @Test
    fun handleClickShowsBarThenRehidesAfterRehideTimeout() {
        val state = DockAutoHideState()
        state.onInteraction(0L)
        state.onTick(3_000L)
        assertTrue(state.isHandleVisible)

        state.onHandleClicked(5_000L)
        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)

        state.onTick(7_999L)
        assertTrue(state.isVisible)
        state.onTick(8_000L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
    }

    @Test
    fun customRehideTimeoutAppliesOnlyToHandleShownBar() {
        val state = DockAutoHideState(hideAfterMs = 5_000, rehideAfterMs = 1_000)
        state.onInteraction(0L)
        state.onTick(4_999L)
        assertTrue(state.isVisible)
        state.onTick(5_000L)
        assertFalse(state.isVisible)

        state.onHandleClicked(6_000L)
        state.onTick(6_999L)
        assertTrue(state.isVisible)
        state.onTick(7_000L)
        assertFalse(state.isVisible)
    }

    @Test
    fun forceHideBlocksInteractionsUntilForceShow() {
        val state = DockAutoHideState()
        state.forceHide()
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)
        assertFalse(state.canShow)

        state.onInteraction(1_000L)
        state.onHandleClicked(2_000L)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)

        state.forceShow()
        assertTrue(state.canShow)
        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)

        state.onTick(3_000L) // fresh window anchored at the next tick, no immediate re-hide
        assertTrue(state.isVisible)
        state.onInteraction(3_000L)
        state.onTick(6_000L)
        assertFalse(state.isVisible)
    }

    @Test
    fun initiallyHiddenStartsWithHandleVisible() {
        val state = DockAutoHideState(initiallyVisible = false)
        assertFalse(state.isVisible)
        assertTrue(state.isHandleVisible)

        state.onInteraction(100L)
        assertTrue(state.isVisible)
        assertFalse(state.isHandleVisible)
    }
}
