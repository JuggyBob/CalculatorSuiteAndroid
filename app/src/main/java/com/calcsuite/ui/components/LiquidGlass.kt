/*
 * Licensed under the PolyForm Noncommercial License 1.0.0.
 * See LICENSES/POLYFORM-NONCOMMERCIAL-1.0.0.txt.
 *
 * This is new code authored after the repository's 3.0.0 licensing boundary.
 */
package com.calcsuite.ui.components

import android.animation.ValueAnimator
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.calcsuite.ui.theme.GlassColors
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos

/**
 * Shared geometry and falloff for the bottom dock magnification lens.
 *
 * The magnification is a continuous function of distance from the finger rather than a per-item
 * selection. That is what makes neighbouring destinations grow and shrink together as the finger
 * travels, instead of one icon popping while the others stay still.
 */
object LiquidGlassLens {
    /** How long the finger must stay down before the lens takes over from a normal tap. */
    const val ACTIVATION_DELAY_MS = 260L

    /** The largest scale at the centre of the lens. */
    const val MAX_SCALE = 1.26f

    /** How far the lens reaches, in dp. Neighbours inside this radius respond proportionally. */
    const val INFLUENCE_RADIUS_DP = 84f

    /** The visual radius of the glass lens itself, in dp. */
    const val LENS_RADIUS_DP = 40f

    /** How far an item lifts towards the finger at the centre of the lens, in dp. */
    const val LIFT_DP = 2f

    /**
     * A smooth 1-to-0 falloff over [influenceRadiusPx].
     *
     * The cosine curve has a flat top at the centre and a flat tail at the edge, so the lens has no
     * visible seam where its influence ends. Distances beyond the radius clamp to zero.
     */
    fun falloff(distancePx: Float, influenceRadiusPx: Float): Float {
        if (influenceRadiusPx <= 0f) return 0f
        val normalised = (distancePx / influenceRadiusPx).coerceIn(0f, 1f)
        return 0.5f * (1f + cos(PI.toFloat() * normalised))
    }

    /** The scale an item at [distancePx] from the lens centre should have. */
    fun scaleFor(
        distancePx: Float,
        influenceRadiusPx: Float,
        maxScale: Float = MAX_SCALE
    ): Float = 1f + (maxScale - 1f) * falloff(distancePx, influenceRadiusPx)

    /**
     * The destination under the finger when the lens is released.
     *
     * Uses the measured item bounds rather than dividing the bar into equal slots, so it survives
     * different screen widths, densities, spacing and future item counts. A release outside every
     * bound returns null and must not navigate. Both axes are checked, so callers pass positions
     * and bounds in the same coordinate space (usually the dock's local coordinates).
     */
    fun itemIndexAt(position: Offset, itemBounds: List<Rect>): Int? {
        if (itemBounds.isEmpty()) return null
        return itemBounds.indexOfFirst { bounds ->
            position.x >= bounds.left && position.x <= bounds.right &&
                position.y >= bounds.top && position.y <= bounds.bottom
        }.takeIf { it >= 0 }
    }
}

/**
 * Pure horizontal hit test used by [detectLiquidGlassLensGesture] on release.
 *
 * Only the x axis is needed for a dock whose items are laid out in a single row. Degenerate,
 * zero-width slots are ignored because they have no area a finger can land on. Edges are inclusive;
 * where two slots share an edge the earlier slot wins.
 *
 * @return the matching item index, or `-1` when there is no match (empty bounds, outside all
 *   bounds, a negative x before the first slot, or a release in a gap between slots).
 */
fun lensItemIndexAt(x: Float, bounds: List<Rect>): Int {
    if (bounds.isEmpty() || x < 0f) return -1
    return bounds.indexOfFirst { slot ->
        slot.right > slot.left && x >= slot.left && x <= slot.right
    }
}

/**
 * A translucent glass panel: a dark frosted base, a tinted refraction wash, a soft top sheen, a
 * delicate inner rim and a gradient border.
 *
 * Every tint comes from the injected [GlassColors]; nothing is read from a global palette. This
 * keeps the same look in every screen of Calc Suite while letting the theme supply the palette.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    colors: GlassColors,
    cornerRadius: Dp? = null,
    elevation: Dp = 14.dp,
    /**
     * True when the caller has already drawn a blurred capture of the content behind this surface.
     * The panel then uses a lighter body so the real backdrop remains visible instead of being
     * covered by an opaque gradient.
     */
    backdropBlurred: Boolean = false,
    /**
     * True for floating controls that have no captured backdrop but must still match the dock's
     * single-tone glass. It removes the top-lit gradient and sheen while keeping the border,
     * depth and translucency.
     */
    uniformSurface: Boolean = false,
    /**
     * True for content-heavy panels such as a sheet. These need a nearly opaque body: a decorative
     * alpha that lets the page show through makes long labels unreadable.
     */
    contentHeavy: Boolean = false,
    /**
     * A single flat colour for the panel body. When set, the panel draws exactly this colour and
     * skips the vertical body gradient, the accent wash, the top sheen and the bottom inner
     * shadow. The dock uses it so its surface is one tint in every theme instead of a two-tone
     * glass slab.
     */
    flatSurface: Color? = null
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = colors.shadow.copy(alpha = 0.55f),
        spotColor = colors.accent.copy(alpha = 0.20f)
    )
    .clip(shape)
    .drawBehind {
        drawLiquidGlassPanel(
            colors = colors,
            cornerRadiusPx = cornerRadius?.toPx() ?: (size.minDimension / 2f),
            backdropBlurred = backdropBlurred,
            uniformSurface = uniformSurface,
            contentHeavy = contentHeavy,
            flatSurface = flatSurface
        )
    }
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            colors = listOf(
                colors.border.copy(alpha = 0.34f),
                colors.border.copy(alpha = 0.08f),
                colors.accent.copy(alpha = 0.24f),
                colors.border.copy(alpha = 0.06f)
            )
        ),
        shape = shape
    )

/**
 * Draws a real blurred capture of the content behind a floating glass surface.
 *
 * The modifier draws the normal page, records a second copy of the content into a
 * [androidx.compose.ui.graphics.layer.GraphicsLayer], and then draws that copy clipped to [shape]
 * with a [BlurEffect] blur. This is backdrop blur, not foreground blur: the pixels under the glass
 * are sampled from the page itself.
 *
 * [bounds] locates the glass surface inside the composable that draws the page; it is in the same
 * coordinate space as that content. When it is null nothing is drawn (19-27: the old
 * whole-composable fallback washed entire pages for any caller that forgot the rect).
 * Pass the dock's measured rect here to put the blur behind the dock.
 *
 * RenderEffect blur is available from Android 12 (API 31). On older versions this modifier draws a
 * translucent frosted wash from [GlassColors.surface] and [GlassColors.scrim] instead; the glass
 * panel still reads as glass rather than relying on a fake gradient.
 *
 * @param blurRadius blur radius applied to the captured backdrop.
 * @param scrimAlpha uniform shade over the blurred copy, keeping a bright card behind the dock
 *   from reading as a separate pale band.
 * @param updateContent when false the layer keeps its previous capture instead of recording the
 *   page again, which keeps the dock stable during a short transition.
 */
fun Modifier.liquidGlassBackdrop(
    shape: Shape,
    colors: GlassColors,
    blurRadius: Dp = 30.dp,
    scrimAlpha: Float = 0.28f,
    bounds: Rect? = null,
    updateContent: Boolean = true
): Modifier = drawWithCache {
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val layer = if (canBlur) obtainGraphicsLayer() else null
    val effect = if (canBlur) {
        BlurEffect(
            radiusX = blurRadius.toPx(),
            radiusY = blurRadius.toPx(),
            edgeTreatment = TileMode.Clamp
        )
    } else {
        null
    }
    val clip = Path()
    val shade = scrimAlpha.coerceIn(0f, 0.8f)
    var layerHasContent = false

    onDrawWithContent {
        // Draw the page normally first.
        drawContent()

        // 19-27: null bounds draw nothing (Rect.Zero fails the size check).
        val area = bounds ?: Rect.Zero
        if (area.width > 0f && area.height > 0f) {
            clip.reset()
            clip.addOutline(shape.createOutline(area.size, layoutDirection, this))
            clip.translate(area.topLeft)
            clipPath(clip) {
                if (layer != null && effect != null) {
                    // The layer's RenderEffect must stay set until the frame executes: RenderNode
                    // properties are read when the display list runs, not when drawLayer() is
                    // called. Resetting it here would make both copies unblurred.
                    if (updateContent || !layerHasContent) {
                        layer.record {
                            this@onDrawWithContent.drawContent()
                        }
                        layer.renderEffect = effect
                        layerHasContent = true
                    }
                    drawLayer(layer)
                    if (shade > 0f) {
                        drawRect(color = colors.scrim.copy(alpha = shade))
                    }
                } else {
                    // API 30 and below: no real backdrop blur, so use a translucent frosted wash.
                    drawRect(color = colors.surface.copy(alpha = 0.58f))
                    if (shade > 0f) {
                        drawRect(color = colors.scrim.copy(alpha = shade * 0.5f))
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawLiquidGlassPanel(
    colors: GlassColors,
    cornerRadiusPx: Float,
    backdropBlurred: Boolean,
    uniformSurface: Boolean,
    contentHeavy: Boolean,
    flatSurface: Color?
) {
    // A flat panel is exactly one colour: no gradient, sheen or inner shadow may split it into
    // visibly different bands. This is the dock's mode.
    if (flatSurface != null) {
        drawRect(color = flatSurface)
        return
    }

    // The frosted body is deliberately restrained: when a blurred backdrop has already been
    // captured, the body is only a tint over it. At high alpha the gradient covered the page
    // entirely, which made the surface read as a coloured slab rather than glass. Content-heavy
    // panels are the exception: long labels need the sheet to be substantially opaque.
    val bodyTop = when {
        contentHeavy -> 0.94f
        backdropBlurred -> 0.74f
        uniformSurface -> 0.86f
        else -> 0.64f
    }
    val bodyMid = when {
        contentHeavy -> 0.96f
        backdropBlurred -> 0.74f
        uniformSurface -> 0.86f
        else -> 0.72f
    }
    val bodyBottom = when {
        contentHeavy -> 0.98f
        backdropBlurred -> 0.74f
        uniformSurface -> 0.86f
        else -> 0.80f
    }
    val uniformBodyColor = backdropBlurred || uniformSurface
    val topBodyColor = colors.surface
    val bottomBodyColor = if (uniformBodyColor) colors.surface else colors.surfaceStrong
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                topBodyColor.copy(alpha = bodyTop),
                colors.surface.copy(alpha = bodyMid),
                bottomBodyColor.copy(alpha = bodyBottom)
            )
        )
    )

    // A restrained tint wash. On the backdrop-blurred dock it is omitted: a directional
    // highlight was the second source of the pale top band a user could see through the glass.
    if (!uniformBodyColor) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    colors.accent.copy(alpha = if (contentHeavy) 0.04f else 0.10f),
                    Color.Transparent,
                    colors.accent.copy(alpha = if (contentHeavy) 0.02f else 0.05f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
    }

    // The broad specular sheen across the top half. Drawn as an oval so the highlight fades out
    // before the lower edge instead of looking like a flat white stripe. The real backdrop dock
    // deliberately has no top sheen: it must read as one uniform glass colour.
    if (!uniformBodyColor) {
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.highlight.copy(alpha = if (contentHeavy) 0.09f else 0.17f),
                    colors.highlight.copy(alpha = if (contentHeavy) 0.03f else 0.05f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, -size.height * 0.15f),
                radius = size.width * 0.72f
            ),
            topLeft = Offset(-size.width * 0.1f, -size.height * 0.55f),
            size = Size(size.width * 1.2f, size.height * 0.95f)
        )
    }

    // A soft inner shadow along the bottom edge gives the panel thickness without a hard line.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Transparent,
                colors.shadow.copy(alpha = if (uniformBodyColor) 0.16f else 0.20f)
            ),
            startY = size.height * 0.45f,
            endY = size.height
        )
    )

    // The inner rim catches the light just inside the border.
    drawRoundRect(
        color = colors.border.copy(alpha = 0.06f),
        topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
        size = Size(
            (size.width - 2.dp.toPx()).coerceAtLeast(0f),
            (size.height - 2.dp.toPx()).coerceAtLeast(0f)
        ),
        cornerRadius = CornerRadius(
            (cornerRadiusPx - 1.dp.toPx()).coerceAtLeast(0f),
            (cornerRadiusPx - 1.dp.toPx()).coerceAtLeast(0f)
        ),
        style = Stroke(width = 1.dp.toPx())
    )
}

/**
 * Draws the glass lens that follows the finger across the dock: ambient halo, refracting body,
 * inner ring, luminous sweep, specular arc and a cooler caustic.
 *
 * This is the DrawScope helper a dock composable can call from a `Canvas(modifier.matchParentSize())`
 * with the centre and the animated activation progress. The item magnification itself is done by
 * the dock's graphics layers using [LiquidGlassLens.scaleFor]; together they sell the effect.
 *
 * @param center lens centre in this DrawScope's coordinates.
 * @param radiusPx lens radius in pixels (normally [LiquidGlassLens.LENS_RADIUS_DP] converted).
 * @param progress 0f (hidden) to 1f (fully active). Nothing is drawn below 0.001f.
 * @param colors palette supplying the highlight, body, shadow and accent colours.
 */
fun DrawScope.drawLiquidGlassLens(
    center: Offset,
    radiusPx: Float,
    progress: Float,
    colors: GlassColors
) {
    if (progress <= 0.001f) return

    val radius = radiusPx * (0.88f + 0.12f * progress)
    val alpha = progress.coerceIn(0f, 1f)

    // Ambient halo. Kept low so the lens does not read as a glowing button.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                colors.accent.copy(alpha = 0.16f * alpha),
                colors.accent.copy(alpha = 0.05f * alpha),
                Color.Transparent
            ),
            center = center,
            radius = radius * 1.35f
        ),
        radius = radius * 1.35f,
        center = center
    )

    // The glass body. The highlight is offset towards the top left, which makes the surface look
    // curved rather than flat.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                colors.highlight.copy(alpha = 0.18f * alpha),
                colors.surface.copy(alpha = 0.10f * alpha),
                colors.surfaceStrong.copy(alpha = 0.12f * alpha),
                colors.shadow.copy(alpha = 0.30f * alpha)
            ),
            center = Offset(center.x - radius * 0.35f, center.y - radius * 0.40f),
            radius = radius * 1.55f
        ),
        radius = radius,
        center = center
    )

    // A faint inner ring reads as the edge of the refracting element.
    drawCircle(
        color = colors.highlight.copy(alpha = 0.14f * alpha),
        radius = radius * 0.82f,
        center = Offset(center.x + radius * 0.06f, center.y + radius * 0.06f),
        style = Stroke(width = 1.dp.toPx())
    )

    // The luminous edge, with the accent running around it.
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                colors.highlight.copy(alpha = 0.52f * alpha),
                colors.accent.copy(alpha = 0.30f * alpha),
                colors.highlight.copy(alpha = 0.10f * alpha),
                colors.accent.copy(alpha = 0.26f * alpha),
                colors.highlight.copy(alpha = 0.52f * alpha)
            ),
            center = center
        ),
        radius = radius,
        center = center,
        style = Stroke(width = 1.2.dp.toPx())
    )

    // Specular arc on the upper left.
    drawArc(
        color = colors.highlight.copy(alpha = 0.58f * alpha),
        startAngle = 200f,
        sweepAngle = 80f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.94f, center.y - radius * 0.94f),
        size = Size(radius * 1.88f, radius * 1.88f),
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
    )

    // A cooler caustic on the lower right balances the white highlight.
    drawArc(
        color = colors.accent.copy(alpha = 0.40f * alpha),
        startAngle = 20f,
        sweepAngle = 80f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.90f, center.y - radius * 0.90f),
        size = Size(radius * 1.80f, radius * 1.80f),
        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * The high-level lens gesture for a dock composable.
 *
 * Watches the Initial pass and only acts after the 260 ms hold threshold, so an ordinary tap still
 * reaches the normal item underneath. Once active, [onProgress] receives `1f`; on release or
 * cancel it receives `0f`, which a dock can feed into its own `Animatable` to grow and dismiss the
 * lens. On release the finger is hit-tested against [bounds] and the matching index is reported via
 * [onSelect]; a release outside every slot calls [onCancel] so no destination is selected.
 *
 * [bounds] is a lambda so the latest measured slot rects are read, not the first composition's.
 * Supply them in this composable's local coordinates. For a different gesture shape, use the
 * lower-level [detectLiquidGlassLensGesture] overload on [PointerInputScope], which also reports
 * the finger position needed to place the lens.
 */
fun Modifier.detectLiquidGlassLensGesture(
    bounds: () -> List<Rect>,
    onProgress: (Float) -> Unit,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit,
    enabled: Boolean = true
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    val reportCancel = onCancel
    detectLiquidGlassLensGesture(
        onStart = { onProgress(1f) },
        onMove = { /* The dock animates from the activation target; position is read below. */ },
        onRelease = { position ->
            val index = lensItemIndexAt(position.x, bounds())
            if (index >= 0) onSelect(index) else reportCancel()
            onProgress(0f)
        },
        onCancel = {
            reportCancel()
            onProgress(0f)
        }
    )
}

/**
 * Detects the press-and-hold gesture that drives the lens.
 *
 * The detector watches the Initial pass and only consumes events after the hold threshold has been
 * reached. A quick tap therefore reaches the normal navigation items untouched, while a held finger
 * has its movement and final lift consumed, so the item underneath cannot also fire a click.
 *
 * Callbacks receive positions in this [PointerInputScope]'s coordinate space.
 */
suspend fun PointerInputScope.detectLiquidGlassLensGesture(
    activationDelayMs: Long = LiquidGlassLens.ACTIVATION_DELAY_MS,
    onStart: (Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onRelease: (Offset) -> Unit,
    onCancel: () -> Unit,
    /**
     * Called as soon as a finger goes down on the dock, before the hold threshold. The host uses
     * it to pause auto-hide for the whole gesture, including a hold that never releases.
     */
    onPressStart: () -> Unit = {},
    /** Called once when the gesture ends, however it ends. */
    onPressEnd: () -> Unit = {},
    /**
     * When true, movement before the hold threshold is tracked in lastPosition instead of
     * cancelling the gesture, so the lens activates at the finger's current position when the
     * threshold elapses. Hosts with no competing swipe/scroll gesture (the bottom dock) set
     * this; the default keeps the swipe-versus-hold discrimination below.
     */
    toleratePreHoldMovement: Boolean = false,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onPressStart()
        val downPosition = down.position
        var trackedId = down.id
        var lastPosition = downPosition
        var active = false
        var released = false

        try {
            while (true) {
                val elapsed = SystemClock.uptimeMillis() - down.uptimeMillis
                val remaining = activationDelayMs - elapsed
                val event = if (!active && remaining > 0L) {
                    withTimeoutOrNull(remaining) {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                } else {
                    awaitPointerEvent(PointerEventPass.Initial)
                }

                if (event == null) {
                    // The finger has stayed down for the whole threshold: take over the gesture.
                    active = true
                    onStart(lastPosition)
                    continue
                }

                // 19-12: if the tracked finger lifted while another finger
                // remains pressed, adopt that pointer instead of breaking
                // (the finally block would cancel the lens under it).
                val change = event.changes.firstOrNull { it.id == trackedId }
                    ?: event.changes.firstOrNull { it.pressed }?.also { adopted -> trackedId = adopted.id }
                    ?: break
                lastPosition = change.position
                if (!change.pressed) {
                    if (active) {
                        // Only a genuine Up is a release. Injected or partial gesture sources
                        // (for example an AF `ui drag` that pauses for a screencap during the
                        // hold) can deliver a non-pressed change whose event type is not Up.
                        // Consume it so the item cannot also click, but leave `released` false:
                        // `finally` must report a cancel and never navigate before the real UP.
                        change.consume()
                        released = event.type == PointerEventType.Release
                    }
                    break
                }

                if (!active) {
                    // A finger that travels before the threshold is normally a swipe or a
                    // scroll, not a hold: let the normal gesture handling have it. A host that
                    // tolerates pre-hold movement instead keeps tracking above (lastPosition
                    // already holds this position) and activates where the finger now is when
                    // the threshold elapses -- the press-slide-hold pattern.
                    if (!toleratePreHoldMovement &&
                        (change.position - downPosition).getDistance() >
                        viewConfiguration.touchSlop
                    ) {
                        break
                    }
                } else {
                    onMove(change.position)
                    change.consume()
                }
            }
        } finally {
            onPressEnd()
            if (active) {
                // A cancelled gesture (a parent taking over, the window losing focus) must not
                // navigate to whatever happened to be under the finger when it ended.
                if (released) onRelease(lastPosition) else onCancel()
            }
        }
    }
}

/**
 * Whether the system asks apps to avoid motion.
 *
 * The lens still tracks the finger, because that is direct manipulation rather than an animation,
 * but its appearance and dismissal are snapped when animations are switched off.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            !ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }
    }
}
