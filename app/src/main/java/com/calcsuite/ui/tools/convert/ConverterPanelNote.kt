package com.calcsuite.ui.tools.convert

import androidx.compose.runtime.Composable
import com.calcsuite.ui.components.InfoNote

/**
 * A note that belongs to an interactive converter panel, not to the shared
 * explainer card. Rendering is identical to [InfoNote]; the separate call site
 * keeps the panel/explainer boundary explicit while the note stays visible
 * where the person is using the calculator.
 */
@Composable
internal fun PanelNote(text: String) {
    InfoNote(text)
}
