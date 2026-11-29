package com.calcsuite.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The state of the persistent bottom dock.
 *
 * @property visible Whether the dock is shown at all.
 * @property attached Whether the dock is attached to the navigation host
 * rather than floating over it.
 * @property topInset The measured content/navigation gap the dock must clear.
 * This is measured from the dock's real layout (including font scale and any
 * added actions) and supplied by the dock's owner — callers never hardcode a
 * number, because a fixed value breaks as soon as the dock changes size. The
 * default is only the fallback used before a dock has published a measurement.
 */
@Immutable
data class BottomDockState(
    val visible: Boolean = true,
    val attached: Boolean = true,
    val topInset: Dp = 92.dp,
)

/** The dock state available to composables below the dock's provider. */
val LocalBottomDockState = compositionLocalOf { BottomDockState() }

/** Remembers dock state that is derived from its inputs. */
@Composable
fun rememberBottomDockState(
    visible: Boolean,
    attached: Boolean,
    topInset: Dp,
): BottomDockState = remember(visible, attached, topInset) {
    BottomDockState(
        visible = visible,
        attached = attached,
        topInset = topInset,
    )
}
