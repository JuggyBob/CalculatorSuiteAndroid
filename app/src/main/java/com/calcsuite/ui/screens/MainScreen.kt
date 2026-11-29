package com.calcsuite.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.calcsuite.ui.components.LocalBottomDockState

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
 *    from the dock's measured height + 12.dp). It is animated with a 200 ms
 *    tween to 28.dp when the bar hides, leaving a small clearance for the
 *    restore handle instead of a layout jump. No global padding is applied to
 *    the NavHost — the shell's backdrop needs to see the page content
 *    underneath the dock.
 * 5. CalculatorPanel is left untouched. Its rememberSaveable fields therefore
 *    keep their values across dock tab switches, which save/restore destination
 *    state. The panel still receives the history callback.
 */
@Composable
fun MainScreen(
    onOpenHistory: () -> Unit,
    onCycleAngle: () -> Unit,
    onRecord: (String, String) -> Unit,
) {
    val dock = LocalBottomDockState.current
    val bottomInset by animateDpAsState(
        targetValue = if (dock.visible) dock.topInset else 28.dp,
        animationSpec = tween(200),
        label = "calculatorDockInset",
    )

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    ) {
        CalculatorPanel(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = bottomInset),
            containerColor = MaterialTheme.colorScheme.background,
            onCycleAngleMode = onCycleAngle,
            onRecord = onRecord,
            onOpenHistory = onOpenHistory,
        )
    }
}
