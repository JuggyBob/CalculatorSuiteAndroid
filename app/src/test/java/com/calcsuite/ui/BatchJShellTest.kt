package com.calcsuite.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.calcsuite.ui.screens.shouldApplyCalculatorRestore
import com.calcsuite.ui.theme.ThemeMode
import com.calcsuite.ui.theme.windowDarkFor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch J (shell): pure logic extracted from CalcSuiteApp / MainActivity
 * chrome decisions / CalculatorPanel restore consumption. No device needed.
 */
class BatchJShellTest {

    // ---- 19-9: dock overlay tap exclusion ----

    private val dockRect = Rect(100f, 600f, 300f, 700f)

    @Test fun tapInsideDockRectIsExcluded() {
        assertTrue(isDockOverlayTapDown(Offset(200f, 650f), dockRect, inflatePx = 0f))
    }

    @Test fun tapWithinInflatedEdgeIsExcludedButOutsideIsNot() {
        // 24 px inflation around the rect above.
        assertTrue(isDockOverlayTapDown(Offset(76f, 650f), dockRect, inflatePx = 24f))
        assertFalse(isDockOverlayTapDown(Offset(75f, 650f), dockRect, inflatePx = 24f))
        assertTrue(isDockOverlayTapDown(Offset(200f, 724f), dockRect, inflatePx = 24f))
        assertFalse(isDockOverlayTapDown(Offset(200f, 725f), dockRect, inflatePx = 24f))
    }

    @Test fun pageTapAwayFromDockIsNotExcluded() {
        assertFalse(isDockOverlayTapDown(Offset(200f, 300f), dockRect, inflatePx = 24f))
        assertFalse(isDockOverlayTapDown(Offset(20f, 650f), dockRect, inflatePx = 24f))
    }

    @Test fun unmeasuredOrEmptyDockRectExcludesNothing() {
        assertFalse(isDockOverlayTapDown(Offset(200f, 650f), null, inflatePx = 24f))
        assertFalse(
            isDockOverlayTapDown(
                Offset(200f, 650f),
                Rect(100f, 600f, 100f, 600f),
                inflatePx = 24f,
            ),
        )
    }

    // ---- 19-7: same-tool double-tap guard ----

    @Test fun sameToolOnTopIsSuppressed() {
        assertTrue(
            isSameToolDestination(
                currentRoute = Routes.TOOL,
                currentToolId = "convert.temperature",
                targetToolId = "convert.temperature",
            ),
        )
    }

    @Test fun differentToolOrOtherRouteStillNavigates() {
        assertFalse(
            isSameToolDestination(Routes.TOOL, "convert.temperature", "convert.time"),
        )
        assertFalse(
            isSameToolDestination(Routes.TOOLS, null, "convert.temperature"),
        )
        assertFalse(isSameToolDestination(null, null, "convert.temperature"))
        assertFalse(isSameToolDestination(Routes.TOOL, null, "convert.temperature"))
    }

    // ---- 22-10: window chrome darkness ----

    @Test fun windowDarkFollowsSystemOnlyInSystemMode() {
        assertTrue(windowDarkFor(ThemeMode.System, systemDark = true))
        assertFalse(windowDarkFor(ThemeMode.System, systemDark = false))
        assertFalse(windowDarkFor(ThemeMode.Light, systemDark = true))
        assertTrue(windowDarkFor(ThemeMode.Dark, systemDark = false))
        assertTrue(windowDarkFor(ThemeMode.Amoled, systemDark = false))
    }

    // ---- 27-F13: calculator restore consume-once ----

    @Test fun newRestoreNonceAppliesOnce() {
        assertTrue(shouldApplyCalculatorRestore("48*13", nonce = 7L, consumedNonce = 0L))
        assertFalse(shouldApplyCalculatorRestore("48*13", nonce = 7L, consumedNonce = 7L))
        assertTrue(shouldApplyCalculatorRestore("1+1", nonce = 8L, consumedNonce = 7L))
    }

    @Test fun blankOrZeroNonceRestoreNeverApplies() {
        assertFalse(shouldApplyCalculatorRestore("", nonce = 7L, consumedNonce = 0L))
        assertFalse(shouldApplyCalculatorRestore("  ", nonce = 7L, consumedNonce = 0L))
        assertFalse(shouldApplyCalculatorRestore(null, nonce = 7L, consumedNonce = 0L))
        assertFalse(shouldApplyCalculatorRestore("48*13", nonce = 0L, consumedNonce = 0L))
    }
}
