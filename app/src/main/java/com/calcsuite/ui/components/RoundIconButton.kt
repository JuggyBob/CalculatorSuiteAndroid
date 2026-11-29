package com.calcsuite.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val TouchTargetSize = 48.dp
private val GlyphSize = 22.dp
private const val PressedScale = 0.94f
private const val DisabledAlpha = 0.38f
private const val SurfaceAlpha = 0.9f
private const val BorderAlpha = 0.25f

/**
 * A circular, 48.dp icon button for header bars and in-panel actions.
 *
 * The button is painted exclusively from [MaterialTheme.colorScheme] roles, so
 * it follows the light, dark and AMOLED schemes without ever using a raw
 * accent colour. There is no elevation or tonal overlay: in AMOLED the surface
 * is composited over true black and stays dark, and the icon keeps the
 * scheme's own contrast colours.
 *
 * Press feedback is a short scale-down of the whole circle. Indication is
 * deliberately turned off on the clickable, so there is no unbounded ripple
 * that could spill past the curved edge.
 *
 * @param tinted when true the icon uses `primary`; false uses `onSurfaceVariant`
 *   for neutral actions (copy, history, back).
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    enabled: Boolean = true,
    tinted: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PressedScale else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "RoundIconButtonScale",
    )
    val scheme = MaterialTheme.colorScheme
    val surfaceColor = scheme.surfaceContainerHigh.copy(alpha = SurfaceAlpha)
    val borderColor = scheme.outline.copy(alpha = BorderAlpha)
    val iconTint = if (tinted) scheme.primary else scheme.onSurfaceVariant

    Box(
        modifier = modifier
            // The touch target never drops below the accessibility minimum,
            // even when the host supplies its own size modifier.
            .sizeIn(minWidth = TouchTargetSize, minHeight = TouchTargetSize)
            .clip(CircleShape)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (!enabled) alpha = DisabledAlpha
            }
            .background(surfaceColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(GlyphSize),
            tint = iconTint,
        )
    }
}
