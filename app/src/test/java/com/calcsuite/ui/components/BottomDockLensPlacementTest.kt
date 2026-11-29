/*
 * Licensed under the PolyForm Noncommercial License 1.0.0.
 * See LICENSES/POLYFORM-NONCOMMERCIAL-1.0.0.txt.
 *
 * This is new code authored after the repository's 3.0.0 licensing boundary.
 */
package com.calcsuite.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure geometry for the bottom dock's glass lens. No Compose UI test is needed: the dock passes
 * its measured height (pixels) into [lensVerticalPlacement] from the drawing scope.
 */
class BottomDockLensPlacementTest {

    @Test
    fun `lens is centred on the default dock instead of the higher icon box`() {
        // 76 dp bar and a 40 dp lens radius at density 1. The old icon-based centre was 30 px,
        // leaving 10 px above the top edge against 6 px inside the bottom edge.
        val placement = lensVerticalPlacement(dockHeightPx = 76f, lensRadiusPx = 40f)

        assertEquals(38f, placement.centreYPx, 0.0001f)
        assertEquals(2f, placement.topOverhangPx, 0.0001f)
        assertEquals(2f, placement.bottomOverhangPx, 0.0001f)
    }

    @Test
    fun `overhang is equal at every density`() {
        for (density in listOf(1f, 1.5f, 2f, 2.75f, 3.5f)) {
            val placement = lensVerticalPlacement(
                dockHeightPx = 76f * density,
                lensRadiusPx = 40f * density,
            )

            assertEquals(
                "centre at density $density",
                38f * density,
                placement.centreYPx,
                0.0001f,
            )
            assertEquals(
                "top overhang at density $density",
                placement.topOverhangPx,
                placement.bottomOverhangPx,
                0.0001f,
            )
        }
    }

    @Test
    fun `overhang stays equal when insets or a larger font grow the bar`() {
        for (height in listOf(76f, 84f, 96f, 240f)) {
            val placement = lensVerticalPlacement(dockHeightPx = height, lensRadiusPx = 40f)

            assertEquals("centre for height $height", height / 2f, placement.centreYPx, 0.0001f)
            assertEquals(
                "symmetry for height $height",
                placement.topOverhangPx,
                placement.bottomOverhangPx,
                0.0001f,
            )
        }
    }

    @Test
    fun `a lens that fits is inset evenly and has no overhang`() {
        val placement = lensVerticalPlacement(dockHeightPx = 120f, lensRadiusPx = 40f)

        assertEquals(60f, placement.centreYPx, 0.0001f)
        assertEquals(0f, placement.topOverhangPx, 0.0001f)
        assertEquals(0f, placement.bottomOverhangPx, 0.0001f)
    }

    @Test
    fun `degenerate sizes stay finite and symmetric`() {
        val zeroHeight = lensVerticalPlacement(dockHeightPx = 0f, lensRadiusPx = 40f)
        assertEquals(0f, zeroHeight.centreYPx, 0.0001f)
        assertEquals(40f, zeroHeight.topOverhangPx, 0.0001f)
        assertEquals(40f, zeroHeight.bottomOverhangPx, 0.0001f)

        val zeroRadius = lensVerticalPlacement(dockHeightPx = 76f, lensRadiusPx = 0f)
        assertEquals(38f, zeroRadius.centreYPx, 0.0001f)
        assertEquals(0f, zeroRadius.topOverhangPx, 0.0001f)
        assertEquals(0f, zeroRadius.bottomOverhangPx, 0.0001f)
    }
}
