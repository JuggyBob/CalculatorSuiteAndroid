package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.calcsuite.ui.components.LocalBottomDockState

/**
 * 19-20: hidden-dock bottom inset for the calculator page, in dp. The
 * restore handle's touch box tops out at 8dp host padding + 48dp height
 * = 56dp above the bottom; the panel adds its own 12dp bottom padding,
 * so a 44dp floor here puts the keypad bottom exactly at the handle top
 * (44 + 12 = 56) instead of under its invisible strip.
 */
internal const val CALCULATOR_HIDDEN_DOCK_CLEARANCE_DP = 44f

/** 19-20: calculator bottom inset for a dock state (pure, JVM-testable). */
internal fun calculatorBottomInsetDp(dockVisible: Boolean, dockTopInsetDp: Float): Float =
    if (dockVisible) maxOf(dockTopInsetDp, CALCULATOR_HIDDEN_DOCK_CLEARANCE_DP)
    else CALCULATOR_HIDDEN_DOCK_CLEARANCE_DP

/*
 * Shell integration decisions (wave 1/2, revised 26 Nov 2026):
 * 1. This is the calculator-only first page. The old tool grid, search bar,
 *    favourites/recents, categories and expand/restore bar were removed: those
 *    destinations live in the dock shell (Tools tab) or are intentionally no
 *    longer reachable from here.
 * 2. The old header row (history on the left, the "Calculator" title in the
 *    middle and the AI camera action on the right) is gone. The centred title
 *    sat under the phone's punch-hole camera, and history already exists in the
 *    panel toolbar. AI now lives on the Tools page. Removing the row also lifts
 *    the panel's own toolbar into the space the title used to occupy.
 * 3. The whole page is inset by the top safe area (status bar + display cutout)
 *    so the panel's DEG / fx / history / copy row can sit high without being
 *    covered by the camera. Every root page uses the same top safe inset.
 * 4. The bottom inset comes from LocalBottomDockState (published by the shell
 *    from the dock's measured height + 14.dp offset + 12.dp gap, 19-25).
 *    The shell now publishes an animated inset (19-8), so this page floors
 *    that animated value at 44.dp — the restore-handle clearance (19-20:
 *    44 + the panel's own 12dp = the handle's 56dp touch top) — instead of
 *    animating a second time. No global padding is applied to the
 *    NavHost — the shell's backdrop needs to see the page content underneath
 *    the dock.
 * 5. CalculatorPanel is left untouched. Its rememberSaveable fields therefore
 *    keep their values across dock tab switches, which save/restore destination
 *    state. The panel still receives the history callback.
 */
@Composable
fun MainScreen(
    onOpenHistory: () -> Unit,
    onCycleAngle: () -> Unit,
    onRecord: (String, String) -> Unit,
    // 27-F13: one-shot History expression restore, forwarded to the panel.
    restoreExpression: CalculatorExpressionRestore? = null,
) {
    val dock = LocalBottomDockState.current
    // 19-8: the shell animates topInset; floor at the handle clearance so
    // hiding settles with no second jump when visible flips false.
    val bottomInset = calculatorBottomInsetDp(dock.visible, dock.topInset.value).dp

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            // 19-18: side safe insets (zero in portrait; landscape cutout
            // protection if the portrait lock is ignored on large screens).
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        CalculatorPanel(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = bottomInset),
            containerColor = MaterialTheme.colorScheme.background,
            onCycleAngleMode = onCycleAngle,
            restoreExpression = restoreExpression,
            onRecord = onRecord,
            onOpenHistory = onOpenHistory,
        )
    }
}
