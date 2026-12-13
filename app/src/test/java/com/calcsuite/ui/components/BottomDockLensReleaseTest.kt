/*
 * Licensed under the PolyForm Noncommercial License 1.0.0.
 * See LICENSES/POLYFORM-NONCOMMERCIAL-1.0.0.txt.
 *
 * This is new code authored after the repository's 3.0.0 licensing boundary.
 */
package com.calcsuite.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure release hit-test for the bottom dock lens (slice 19, findings 19-5/19-6).
 *
 * Finding 19-4 (pre-hold movement) lives in the pointer detector wiring
 * (toleratePreHoldMovement in LiquidGlass.kt, enabled by BottomDock) and needs a
 * device/emulator gesture to exercise; the clamp it relies on at activation is
 * clampedLensCentreX, pinned here.
 */
class BottomDockLensReleaseTest {

    // Three 100px slots in a 300px row; band y=10..74, lens radius (abort margin) 40px,
    // so releases select by x for y in -30..114 and abort outside that band.
    private val slots = listOf(
        Rect(0f, 10f, 100f, 74f),
        Rect(100f, 10f, 200f, 74f),
        Rect(200f, 10f, 300f, 74f),
    )
    private val rowWidthPx = 300f
    private val lensRadiusPx = 40f

    private fun releaseAt(x: Float, y: Float, bounds: List<Rect> = slots): Int =
        lensReleaseIndexAt(Offset(x, y), rowWidthPx, lensRadiusPx, bounds)

    @Test
    fun `19-5 release position wins over the stale last-move position`() {
        // Last move delivered at x=50 (slot 0); the finger lifts at x=250 with no
        // intermediate move. The release must select slot 2, not the stale slot 0.
        assertEquals(2, releaseAt(250f, 42f))
        assertEquals(1, releaseAt(105f, 42f))
        assertEquals(0, releaseAt(50f, 42f))
    }

    @Test
    fun `19-5 release x clamps like the lens so edge flicks keep their slot`() {
        // placeLens clamps the centre into [lensRadius, rowWidth - lensRadius] = [40, 260];
        // a release past either edge therefore still lands on the edge slot.
        assertEquals(2, releaseAt(400f, 42f))
        assertEquals(0, releaseAt(-100f, 42f))
    }

    @Test
    fun `19-6 dragging far off the pill aborts instead of selecting by x`() {
        assertEquals(-1, releaseAt(150f, -260f))
        assertEquals(-1, releaseAt(150f, 300f))
        // Just past the abort margin on either side also aborts.
        assertEquals(-1, releaseAt(150f, -31f))
        assertEquals(-1, releaseAt(150f, 115f))
    }

    @Test
    fun `19-6 releases inside the abort margin still select by x`() {
        // Small excursions above/below the pill keep the lens-focus behaviour,
        // including the exact margin edges (band 10..74 expanded by 40px).
        assertEquals(1, releaseAt(150f, 0f))
        assertEquals(1, releaseAt(150f, 80f))
        assertEquals(1, releaseAt(150f, -30f))
        assertEquals(1, releaseAt(150f, 114f))
        assertEquals(0, releaseAt(50f, -30f))
        assertEquals(2, releaseAt(250f, 114f))
    }

    @Test
    fun `19-6 zero lens radius makes the pill band itself the abort boundary`() {
        assertEquals(
            1,
            lensReleaseIndexAt(Offset(150f, 10f), rowWidthPx, 0f, slots),
        )
        assertEquals(
            1,
            lensReleaseIndexAt(Offset(150f, 74f), rowWidthPx, 0f, slots),
        )
        assertEquals(
            -1,
            lensReleaseIndexAt(Offset(150f, 9f), rowWidthPx, 0f, slots),
        )
        assertEquals(
            -1,
            lensReleaseIndexAt(Offset(150f, 75f), rowWidthPx, 0f, slots),
        )
    }

    @Test
    fun `19-5 no slot under the clamped release x means no selection`() {
        val gapped = listOf(
            Rect(0f, 10f, 100f, 74f),
            Rect(200f, 10f, 300f, 74f),
        )

        assertEquals(-1, releaseAt(150f, 42f, gapped))
        assertEquals(0, releaseAt(50f, 42f, gapped))
        assertEquals(1, releaseAt(250f, 42f, gapped))
        assertEquals(-1, releaseAt(150f, 42f, emptyList()))
    }

    @Test
    fun `19-6 degenerate slots never form the abort band`() {
        val degenerate = listOf(
            Rect(0f, 10f, 0f, 74f),
            Rect(100f, 10f, 200f, 10f),
        )

        assertEquals(-1, releaseAt(150f, 42f, degenerate))
    }

    @Test
    fun `19-4 clamped lens centre follows the activation position`() {
        // The lens centre the detector hands to onStart after tolerated pre-hold
        // movement: inside the row it is the finger x, outside it clamps like the
        // visible lens always has.
        assertEquals(150f, clampedLensCentreX(150f, rowWidthPx, lensRadiusPx), 0.0001f)
        assertEquals(40f, clampedLensCentreX(0f, rowWidthPx, lensRadiusPx), 0.0001f)
        assertEquals(260f, clampedLensCentreX(300f, rowWidthPx, lensRadiusPx), 0.0001f)
        // Degenerate rows (not measured yet) settle on the lens radius, never NaN.
        assertEquals(40f, clampedLensCentreX(150f, 0f, lensRadiusPx), 0.0001f)
        assertEquals(40f, clampedLensCentreX(150f, 60f, lensRadiusPx), 0.0001f)
    }
}
