package com.calcsuite.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The tokens a translucent glass surface is painted from.
 *
 * The roles are kept apart, in the same spirit as IronPulse's layered glass
 * palette: one body for the panel, a stronger body for nested panels, a rim,
 * a sheen, a shadow and a scrim. That lets the drawing code stay the same in
 * every theme with no theme conditional inside it. None of these is a fixed
 * ARGB value — every role is derived from the active [ColorScheme].
 */
@Immutable
data class GlassColors(
    val surface: Color,
    val surfaceStrong: Color,
    val border: Color,
    val highlight: Color,
    val shadow: Color,
    val scrim: Color,
    val accent: Color,
)

/**
 * The glass tokens for [scheme], with no dependency on composition.
 *
 * AMOLED safety: alpha glass over true black stays black. Compositing
 * `surface.copy(alpha = ...)` over a black background cannot lift it to grey,
 * and no elevation/tonal overlay is applied here — adding one is exactly what
 * would tint a black panel. `CalcSuiteTheme` also switches tonal elevation off
 * in AMOLED, so neither layer of the glass raises true black.
 */
fun glassColorsFor(scheme: ColorScheme): GlassColors {
    // The backdrop scrim sits behind a floating glass surface. A black scrim under a light
    // theme darkened the whole dock; in a light scheme the wash has to be light too.
    val dark = scheme.background.luminance() < 0.5f
    return GlassColors(
        surface = scheme.surface.copy(alpha = 0.72f),
        surfaceStrong = scheme.surfaceContainerHigh.copy(alpha = 0.86f),
        border = scheme.outline.copy(alpha = 0.38f),
        highlight = scheme.onSurface.copy(alpha = 0.10f),
        shadow = Color.Black.copy(alpha = 0.35f),
        scrim = if (dark) {
            Color.Black.copy(alpha = 0.28f)
        } else {
            scheme.surface.copy(alpha = 0.55f)
        },
        accent = scheme.primary,
    )
}

/** The glass tokens for the current Material theme. */
@Composable
fun rememberGlassColors(): GlassColors {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) { glassColorsFor(scheme) }
}
