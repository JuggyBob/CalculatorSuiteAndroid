package com.calcsuite.ui.components

/**
 * Pure state machine for the bottom dock's auto-hide behaviour.
 *
 * No Android/Compose types, no coroutines and no timers: the host owns the clock and feeds it
 * in through [onTick] and the event methods (one periodic tick source is enough).
 *
 * Visibility invariant: the thin restore handle is shown exactly when the bar is hidden, so it
 * is always available as the way back. There is intentionally no method that hides the handle.
 *
 * Route awareness: this class deliberately does not know about navigation. [forceHide] is the
 * host's way of saying "a sub-screen is open" — it hides the bar, keeps the handle, and clears
 * [canShow] so stray [onInteraction]/[onHandleClicked] calls cannot resurrect the bar. Only
 * [forceShow], called by the host when it is back on a root page, clears that gate.
 */
class DockAutoHideState(
    private val hideAfterMs: Long = 3_000,
    private val rehideAfterMs: Long = 3_000,
    initiallyVisible: Boolean = true,
) {
    /** Whether the dock bar is currently visible. */
    var isVisible: Boolean = initiallyVisible
        private set

    /** True whenever the bar is hidden; the handle itself is never hidden by this machine. */
    var isHandleVisible: Boolean = !initiallyVisible
        private set

    /**
     * Gate set to false by [forceHide] and restored by [forceShow]. While false, interaction
     * events still reset the idle timer but do not show the bar: the root decides when to show.
     * Exposed publicly so the host can read (or drive) the gate directly.
     */
    var canShow: Boolean = true

    private var lastInteractionMs: Long = 0L
    private var gestureActive: Boolean = false
    private var shownByHandle: Boolean = false
    private var lastTickMs: Long? = null
    private var anchorOnNextTick: Boolean = false

    /**
     * Advances the idle timer. A bar that is visible, not in a gesture and idle for at least
     * the applicable timeout slides down. [rehideAfterMs] applies when the bar was brought back
     * by [onHandleClicked]; [hideAfterMs] applies otherwise. Both use this single timer.
     * Ticks with a clock earlier than the previous tick are ignored (backwards clock).
     */
    fun onTick(nowMs: Long) {
        val previousTick = lastTickMs
        if (previousTick != null && nowMs < previousTick) return
        lastTickMs = nowMs

        // forceShow() has no timestamp; its fresh idle window starts at the next tick.
        if (anchorOnNextTick) {
            lastInteractionMs = nowMs
            anchorOnNextTick = false
        }
        if (!isVisible || gestureActive || nowMs < lastInteractionMs) return

        val limit = if (shownByHandle) rehideAfterMs else hideAfterMs
        if (nowMs - lastInteractionMs >= limit) hide()
    }

    /** Taps, lens drag start/end and dock scrolling: show (when allowed) and reset the timer. */
    fun onInteraction(nowMs: Long) {
        noteTime(nowMs)
        if (canShow) show(fromHandle = false)
    }

    /** Press/drag on the dock: auto-hide is paused for the whole gesture. */
    fun onGestureStart(nowMs: Long) {
        noteTime(nowMs)
        gestureActive = true
    }

    /** Release/cancel: resume the idle timer from the gesture end. */
    fun onGestureEnd(nowMs: Long) {
        noteTime(nowMs)
        gestureActive = false
    }

    /**
     * A tap away from the dock hides the bar immediately and leaves the handle visible.
     * 19-12: ignored while a lens gesture is active — a second-finger page
     * tap during the hold must not hide the bar (or clear [gestureActive])
     * out from under the still-active detector.
     */
    fun onTapAway(nowMs: Long) {
        noteTime(nowMs)
        if (gestureActive) return
        hide()
    }

    /** The restore handle brings the bar back using the rehide timeout. */
    fun onHandleClicked(nowMs: Long) {
        noteTime(nowMs)
        if (canShow) show(fromHandle = true)
    }

    /** Sub-screen/root: hide the bar, keep the handle, and block interaction-driven shows. */
    fun forceHide() {
        canShow = false
        shownByHandle = false
        hide()
    }

    /** Root page only (the caller decides that): clear the gate and show the bar. */
    fun forceShow() {
        canShow = true
        anchorOnNextTick = true
        show(fromHandle = false)
    }

    private fun noteTime(nowMs: Long) {
        lastInteractionMs = nowMs
        anchorOnNextTick = false
    }

    private fun show(fromHandle: Boolean) {
        shownByHandle = fromHandle
        isVisible = true
        isHandleVisible = false
    }

    private fun hide() {
        isVisible = false
        isHandleVisible = true
    }
}
