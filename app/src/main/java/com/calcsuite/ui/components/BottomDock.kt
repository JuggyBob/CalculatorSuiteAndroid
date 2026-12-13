package com.calcsuite.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calcsuite.R
import com.calcsuite.ui.theme.rememberGlassColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/*
 * Glass comes from the port in ui/components/LiquidGlass.kt: liquidGlass(shape, colors),
 * drawLiquidGlassLens(center, radiusPx, progress, colors) and the x-only release hit test
 * lensItemIndexAt(x, bounds). The lens itself is the focus: a release a little above or below
 * the pill still selects the page the lens is over, but releasing more than a lens radius off
 * the pill band is a drag-off abort and selects nothing (see lensReleaseIndexAt).
 *
 * The dock uses the port's low-level PointerInputScope detector, not its high-level Modifier
 * wrapper: only the low-level overload reports the finger position needed to place the lens and
 * to drive the per-icon magnification falloff. It also reports press start/end, which the host
 * uses to pause auto-hide for the whole gesture. The dock passes
 * toleratePreHoldMovement = true: it has no scroll parent to protect, so a press that slides
 * to another slot and then holds still activates the lens there instead of dying silently.
 *
 * Slot bounds are captured with boundsInParent() on the item slots, whose direct parent is the
 * Row that owns the pointerInput. Both the bounds and the detector's Offset are therefore in
 * that same Row-local coordinate space.
 *
 * The bar is a single flat tint (flatSurface) instead of the layered glass gradient: the old
 * light-top / dark-bottom body read as two colours. The lens is drawn by a sibling Canvas outside
 * the bar's clip, so it can rise above the rounded border instead of being cut off.
 *
 * liquidGlassBackdrop is deliberately NOT applied here: the host applies the 30.dp / scrim
 * backdrop to the page content underneath the dock, not to the bar itself.
 */

/** One destination in the bottom dock. */
@Immutable
data class DockItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String,
    val testTag: String,
)

private const val LensMaxScale = 1.26f
private val LensInfluenceRadius = 84.dp
private val LensRadius = 40.dp
private val LensLift = 2.dp
private const val MotionMillis = 200
private val DockShape = RoundedCornerShape(28.dp)
private val DockMinHeight = 76.dp
private val DockIconSize = 48.dp
private val DockIconGlyph = 28.dp
private val DockVerticalPadding = 6.dp

/**
 * Where the glass lens sits vertically, in pixels, measured from the dock's top edge.
 *
 * [topOverhangPx] and [bottomOverhangPx] are how far the full-radius lens extends past the
 * corresponding edge (zero when it is inset). They are equal by construction: the lens is
 * centred on the dock, so when its diameter exceeds a short bar it overhangs both edges by the
 * same amount instead of riding up over the top only.
 */
internal data class LensVerticalPlacement(
    val centreYPx: Float,
    val topOverhangPx: Float,
    val bottomOverhangPx: Float,
)

/**
 * Centre the lens on the dock, not on the icon box.
 *
 * The icon sits high in the slot because its label is underneath it (6 dp padding plus half of
 * the 48 dp icon box), which used to leave the glass 8 dp above centre: 10 dp past the top edge
 * against only 6 dp inside the bottom edge. Half the *measured* dock height keeps the glass
 * centred when a larger font grows the labels, when insets change the bar's height, and at every
 * density. The activation animation scales the radius around this fixed centre; it never moves
 * the centre itself.
 */
internal fun lensVerticalPlacement(
    dockHeightPx: Float,
    lensRadiusPx: Float,
): LensVerticalPlacement {
    val centreYPx = dockHeightPx * 0.5f
    val bottomEdgePx = dockHeightPx - centreYPx
    return LensVerticalPlacement(
        centreYPx = centreYPx,
        topOverhangPx = (lensRadiusPx - centreYPx).coerceAtLeast(0f),
        bottomOverhangPx = (lensRadiusPx - bottomEdgePx).coerceAtLeast(0f),
    )
}

/** Cosine falloff: flat at the lens centre, flat where the influence ends. */
private fun lensFalloff(distancePx: Float, radiusPx: Float): Float {
    if (radiusPx <= 0f) return 0f
    val normalised = (distancePx / radiusPx).coerceIn(0f, 1f)
    return 0.5f * (1f + cos(PI.toFloat() * normalised))
}

/** Clamp a lens centre x so the lens stays fully inside the row horizontally. */
internal fun clampedLensCentreX(positionX: Float, rowWidthPx: Float, lensRadiusPx: Float): Float {
    val maxCentre = (rowWidthPx - lensRadiusPx).coerceAtLeast(lensRadiusPx)
    return positionX.coerceIn(lensRadiusPx, maxCentre)
}

/**
 * Which slot a lens release selects (findings 19-5/19-6), or -1 for no selection.
 *
 * The release position itself is hit-tested, never the last move position: the release x is
 * clamped exactly as clampedLensCentreX clamps the visible lens, then matched against the
 * slots by x alone (see lensItemIndexAt in LiquidGlass.kt). Vertically, a release more than
 * one lens radius above the topmost or below the bottommost slot is a drag-off abort and
 * selects nothing; smaller excursions above/below the pill keep the lens-focus behaviour.
 * Degenerate (zero-width or zero-height) slots never form the abort band.
 */
internal fun lensReleaseIndexAt(
    releasePosition: Offset,
    rowWidthPx: Float,
    lensRadiusPx: Float,
    bounds: List<Rect>,
): Int {
    val usable = bounds.filter { it.right > it.left && it.bottom > it.top }
    if (usable.isEmpty()) return -1
    val marginPx = lensRadiusPx.coerceAtLeast(0f)
    val bandTopPx = usable.minOf { it.top }
    val bandBottomPx = usable.maxOf { it.bottom }
    if (releasePosition.y < bandTopPx - marginPx ||
        releasePosition.y > bandBottomPx + marginPx
    ) {
        return -1
    }
    val centreX = clampedLensCentreX(releasePosition.x, rowWidthPx, lensRadiusPx)
    return lensItemIndexAt(centreX, bounds)
}

/** System "animator duration scale" of zero means the user asked for no motion. */
@Composable
private fun rememberDockReducedMotion(): Boolean {
    val context = LocalContext.current
    // minSdk is 26, where areAnimatorsEnabled() is available without a guard.
    return remember(context) { !ValueAnimator.areAnimatorsEnabled() }
}

/**
 * The app's floating, IronPulse-style dock.
 *
 * Three equally wide items sit in one flat, accent-tinted rounded surface. The selected item has
 * a large accent circle centred exactly on its icon, with the icon in pure white (dark/AMOLED) or
 * pure black (light). Quick taps select through [selectable] and never wait for the lens; a press
 * held for the detector's activation delay brings up the glass lens, which magnifies nearby icons
 * as it follows the finger. The destination changes exactly once, on release, from the release
 * position clamped as the lens centre; a cancelled gesture, or a release dragged more than a
 * lens radius off the pill, does nothing.
 *
 * Hosts own visibility and auto-hide; this composable never hides itself. [onGestureStart] is
 * called on every press and [onGestureEnd] when it ends, so the host can keep the bar open while
 * the user holds or drags it.
 */
@Composable
fun BottomDockBar(
    items: List<DockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onGestureStart: () -> Unit = {},
    onGestureEnd: () -> Unit = {},
) {
    val glass = rememberGlassColors()
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val reducedMotion = rememberDockReducedMotion()

    // The pointerInput block lives for the life of the dock; read the latest callbacks on use.
    val latestOnSelect = rememberUpdatedState(onSelect)
    val latestGestureStart = rememberUpdatedState(onGestureStart)
    val latestGestureEnd = rememberUpdatedState(onGestureEnd)

    val safeSelected = if (items.isEmpty()) -1 else selectedIndex.coerceIn(0, items.lastIndex)

    var lensActive by remember { mutableStateOf(false) }
    val lensX = remember { mutableFloatStateOf(0f) }
    val rowWidthPx = remember { mutableFloatStateOf(0f) }
    var itemBounds by remember { mutableStateOf<List<Rect>>(emptyList()) }
    // Read at gesture time so the detector never captures the first composition's slot rects.
    val bounds: () -> List<Rect> = { itemBounds }

    val lensProgress by animateFloatAsState(
        targetValue = if (lensActive) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap<Float>()
        } else {
            tween<Float>(MotionMillis, easing = FastOutSlowInEasing)
        },
        label = "bottom_dock_lens_progress",
    )

    val influenceRadiusPx = with(density) { LensInfluenceRadius.toPx() }
    val lensRadiusPx = with(density) { LensRadius.toPx() }
    val lensLiftPx = with(density) { LensLift.toPx() }

    val dark = scheme.background.luminance() < 0.5f
    val iconTint = if (dark) Color.White else Color.Black
    // One flat tint, slightly lifted towards the user's accent. It stays translucent
    // enough for the blurred page behind it to read as liquid glass, without the old
    // light-top/dark-bottom gradient returning.
    val dockTint = lerp(
        scheme.surface,
        scheme.primary,
        if (dark) 0.10f else 0.06f,
    ).copy(alpha = 0.90f)

    // Keep the lens fully inside the row horizontally so its centre and the magnified icon stay
    // aligned, while the vertical overflow above the pill is deliberately allowed.
    fun placeLens(position: Offset) {
        lensX.floatValue = clampedLensCentreX(position.x, rowWidthPx.floatValue, lensRadiusPx)
    }

    fun dismissLens() {
        lensActive = false
    }

    Box(
        modifier = modifier
            .testTag("bottom_dock")
            .fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DockMinHeight)
                .liquidGlass(
                    shape = DockShape,
                    colors = glass,
                    flatSurface = dockTint,
                )
                .padding(horizontal = 6.dp, vertical = DockVerticalPadding),
        ) {
            // One highlight for the whole bar, drawn behind the icons. It slides between the
            // equal-width slots with a spring, so switching pages moves the circle instead of
            // fading one out and another in. Its centre is the slot centre, exactly under the
            // centred icon, and its size matches the icon box.
            BoxWithConstraints(modifier = Modifier.matchParentSize()) {
                if (safeSelected >= 0) {
                    val slotWidth = maxWidth / items.size.coerceAtLeast(1)
                    val targetX = slotWidth * safeSelected +
                        (slotWidth - DockIconSize) / 2f
                    // A smooth slide, not a bounce. The secondary circle follows with a longer
                    // tween and a lower alpha, so it trails behind the main highlight while the
                    // selection moves and settles underneath it.
                    val highlightX by animateDpAsState(
                        targetValue = targetX,
                        animationSpec = if (reducedMotion) {
                            snap()
                        } else {
                            tween(durationMillis = 240, easing = FastOutSlowInEasing)
                        },
                        label = "bottom_dock_highlight_x",
                    )
                    val trailX by animateDpAsState(
                        targetValue = targetX,
                        animationSpec = if (reducedMotion) {
                            snap()
                        } else {
                            tween(durationMillis = 380, easing = FastOutSlowInEasing)
                        },
                        label = "bottom_dock_highlight_trail",
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = trailX)
                            .size(DockIconSize)
                            .background(glass.accent.copy(alpha = 0.08f), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = highlightX)
                            .size(DockIconSize)
                            .background(glass.accent.copy(alpha = 0.18f), CircleShape),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        rowWidthPx.floatValue = coordinates.size.width.toFloat()
                    }
                    .pointerInput(items.size) {
                        if (items.isEmpty()) return@pointerInput
                        // Low-level detector: the high-level Modifier overload reports progress
                        // only and cannot place the lens. This one consumes only after the 260 ms
                        // hold, so quick taps still reach the items' selectable below.
                        detectLiquidGlassLensGesture(
                            onPressStart = { latestGestureStart.value() },
                            onPressEnd = { latestGestureEnd.value() },
                            // No scroll parent here: slide-then-hold must activate the lens at
                            // the slid-to slot, not cancel silently (finding 19-4).
                            toleratePreHoldMovement = true,
                            onStart = { position ->
                                placeLens(position)
                                lensActive = true
                            },
                            onMove = { position ->
                                placeLens(position)
                                lensActive = true
                            },
                            onRelease = { position ->
                                // Hit-test the release itself (findings 19-5/19-6): a fast
                                // flick can lift well past the last move event, so place the
                                // lens from the up position first. Releasing more than a lens
                                // radius off the pill band aborts (drag-off-to-cancel); a
                                // smaller excursion still selects the page the lens shows.
                                placeLens(position)
                                val index = lensReleaseIndexAt(
                                    releasePosition = position,
                                    rowWidthPx = rowWidthPx.floatValue,
                                    lensRadiusPx = lensRadiusPx,
                                    bounds = bounds(),
                                )
                                dismissLens()
                                if (index in items.indices) {
                                    latestOnSelect.value(index)
                                }
                            },
                            onCancel = { dismissLens() },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == safeSelected
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                        animationSpec = if (reducedMotion) {
                            snap<Color>()
                        } else {
                            tween<Color>(MotionMillis, easing = FastOutSlowInEasing)
                        },
                        label = "bottom_dock_label_${item.id}",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            // Layout slot only: the magnification lives on the icon's
                            // graphicsLayer, so these measured bounds never grow into a
                            // neighbour's hit region.
                            .onGloballyPositioned { coordinates ->
                                val rect = coordinates.boundsInParent()
                                if (rect.width > 0f && rect.height > 0f) {
                                    val updated = itemBounds.toMutableList()
                                    while (updated.size <= index) updated.add(Rect.Zero)
                                    updated[index] = rect
                                    itemBounds = updated.take(items.size)
                                }
                            }
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { latestOnSelect.value(index) },
                            )
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(DockIconSize)
                                .graphicsLayer {
                                    val progress = lensProgress
                                    if (progress > 0.001f) {
                                        val itemRect = itemBounds.getOrNull(index)
                                        val centre = if (itemRect != null) {
                                            (itemRect.left + itemRect.right) / 2f
                                        } else {
                                            0f
                                        }
                                        val falloff = lensFalloff(
                                            distancePx = abs(centre - lensX.floatValue),
                                            radiusPx = influenceRadiusPx,
                                        )
                                        val scale = 1f + (LensMaxScale - 1f) * falloff * progress
                                        scaleX = scale
                                        scaleY = scale
                                        translationY = -lensLiftPx * falloff * progress
                                    } else {
                                        scaleX = 1f
                                        scaleY = 1f
                                        translationY = 0f
                                    }
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                // The icon is decoration: selectable() merges it
                                // with the label Text below, so a description here
                                // made TalkBack announce the name twice.
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(DockIconGlyph),
                            )
                        }
                        Text(
                            text = item.label,
                            color = labelColor,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            // 19-24: long locales at large font scales
                            // ellipsise visibly instead of hard-clipping.
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Drawn after the bar and outside its clipped glass node, so the lens can rise above the
        // pill's border. It has no pointerInput, so taps still reach the items and the detector.
        Canvas(modifier = Modifier.matchParentSize()) {
            val progress = lensProgress
            if (progress > 0.001f) {
                val maxCentreX = (size.width - lensRadiusPx).coerceAtLeast(lensRadiusPx)
                val centreX = lensX.floatValue.coerceIn(lensRadiusPx, maxCentreX)
                // matchParentSize() makes this canvas exactly the dock's size, so the measured
                // height is the bar height at this density and font scale (including any growth
                // from a larger label). Centring here, rather than at the icon's higher centre,
                // splits the overhang evenly between the top and bottom edges.
                val centreY = lensVerticalPlacement(size.height, lensRadiusPx).centreYPx
                drawLiquidGlassLens(
                    center = Offset(centreX, centreY),
                    radiusPx = lensRadiusPx,
                    progress = progress,
                    colors = glass,
                )
            }
        }
    }
}

/**
 * The thin glass handle that brings a hidden dock back.
 *
 * The 48.dp box is the touch target; the visible affordance is a short glass capsule with an up
 * arrow above it. The host owns when to show this handle — it simply calls [onClick].
 */
@Composable
fun DockRestoreHandle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = rememberGlassColors()
    val latestOnClick = rememberUpdatedState(onClick)
    val restoreHandleCd = stringResource(R.string.dock_restore_show_bar_cd)

    Box(
        modifier = modifier
            .testTag("dock_restore_handle")
            .width(76.dp)
            .heightIn(min = 48.dp)
            .clickable(
                onClick = { latestOnClick.value() },
                role = Role.Button,
            )
            // Compose maps the click and the description to separate nodes otherwise:
            // the clickable parent stays unnamed and TalkBack sees a labelled child.
            // Replacing the inner semantics with one node gives the handle a single
            // accessible name and a real click action.
            .clearAndSetSemantics {
                contentDescription = restoreHandleCd
                role = Role.Button
                onClick {
                    latestOnClick.value()
                    true
                }
            },
        // Keep the 48.dp touch target, but seat the affordance at its bottom:
        // the 6.dp capsule sits at the very bottom, with the chevron 2.dp above it.
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = glass.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(6.dp)
                    .liquidGlass(shape = RoundedCornerShape(3.dp), colors = glass)
                    .background(glass.surfaceStrong, RoundedCornerShape(3.dp)),
            )
        }
    }
}
