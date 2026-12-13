package com.calcsuite.ui

import com.calcsuite.ui.components.toolScaffoldSubtitleMaxLines
import com.calcsuite.ui.screens.calculatorBottomInsetDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Batch L shell/component Low findings (slices 19/22/27). */
class BatchLShellTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun source(path: String): String = File(sourceRoot(), path).readText()

    // 19-10: dock policy honours the IME.
    @Test
    fun dockHiddenWhileImeVisible19_10() {
        assertFalse(dockRouteShown("main", settingsSubpage = false, toolsSearchActive = false, imeVisible = true))
        assertFalse(dockRouteShown("tools", settingsSubpage = false, toolsSearchActive = false, imeVisible = true))
        assertTrue(dockRouteShown("main", settingsSubpage = false, toolsSearchActive = false, imeVisible = false))
        assertFalse(dockRouteShown("tools", settingsSubpage = false, toolsSearchActive = true, imeVisible = false))
        assertFalse(dockRouteShown("tool/area", settingsSubpage = false, toolsSearchActive = false, imeVisible = false))
    }

    // 19-25: dock inset = height + 14 offset + 12 gap; fallback matches at 76dp.
    @Test
    fun dockTopInsetArithmetic19_25() {
        assertEquals(102f, dockTopInsetDp(76f), 0f)
        assertEquals(dockTopInsetDp(76f), DOCK_TOP_INSET_FALLBACK_DP, 0f)
        assertEquals(114f, dockTopInsetDp(88f), 0f)
    }

    // 19-20: calculator hidden-dock floor clears the restore handle top.
    @Test
    fun calculatorBottomInsetFloor19_20() {
        assertEquals(44f, calculatorBottomInsetDp(dockVisible = false, dockTopInsetDp = 0f), 0f)
        assertEquals(102f, calculatorBottomInsetDp(dockVisible = true, dockTopInsetDp = 102f), 0f)
        assertEquals(44f, calculatorBottomInsetDp(dockVisible = true, dockTopInsetDp = 10f), 0f)
    }

    // 19-21: subtitle line budget.
    @Test
    fun subtitleMaxLines19_21() {
        assertEquals(2, toolScaffoldSubtitleMaxLines(fontScale = 1.0f, titleMaxLines = 1))
        assertEquals(2, toolScaffoldSubtitleMaxLines(fontScale = 1.29f, titleMaxLines = 1))
        assertEquals(1, toolScaffoldSubtitleMaxLines(fontScale = 1.3f, titleMaxLines = 1))
        assertEquals(1, toolScaffoldSubtitleMaxLines(fontScale = 1.0f, titleMaxLines = 2))
    }

    @Test
    fun shellSeams19_13_14_15_18_27F18_22_19() {
        val app = source("ui/CalcSuiteApp.kt")
        // 19-13 handle enter delayed past the bar exit.
        assertTrue(app.contains("delayMillis = 200"))
        // 19-14 backdrop kept while publishedDockVisible (exit in flight).
        assertTrue(app.contains("publishedDockVisible && it.width"))
        // 19-15 banner below the top safe inset.
        val banner = app.indexOf("common_history_corrupt")
        assertTrue(banner >= 0)
        assertTrue(app.substring(maxOf(0, banner - 1200), banner).contains("safeDrawing"))
        // 27-F18 canonical favourite id.
        assertTrue(app.contains("favorite = tool.id in favorites"))
        // 22-19 recreate only on a saved language write.
        assertTrue(app.contains("SettingsSaveResult.Saved"))
        // 19-18 side insets on the calculator root.
        val main = source("ui/screens/MainScreen.kt")
        assertTrue(main.contains("WindowInsetsSides.Horizontal"))
        // 19-11/19-23 expandable panel saveable + announced state.
        val scaffolding = source("ui/components/Scaffolding.kt")
        assertTrue(scaffolding.contains("rememberSaveable(title)"))
        assertTrue(scaffolding.contains("onClickLabel = expandClickLabel"))
        // 19-24 dock label ellipsis.
        assertTrue(source("ui/components/BottomDock.kt").contains("overflow = TextOverflow.Ellipsis"))
        // 19-27 null backdrop bounds draw nothing.
        assertTrue(source("ui/components/LiquidGlass.kt").contains("bounds ?: Rect.Zero"))
    }
}
