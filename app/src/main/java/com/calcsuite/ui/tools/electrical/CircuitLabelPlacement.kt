package com.calcsuite.ui.tools.electrical

/**
 * A text box in screen pixels, used by the shared circuit renderer.
 *
 * Deliberately free of Android and Compose types: the collision rules can be
 * exercised by a plain JVM test, and the renderer only has to supply measured
 * rectangles.
 */
data class CircuitLabelBox(
    val key: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val priority: Int,
    val visible: Boolean = true,
) {
    fun shifted(dx: Float, dy: Float): CircuitLabelBox = copy(
        left = left + dx,
        right = right + dx,
        top = top + dy,
        bottom = bottom + dy,
    )

    fun hidden(): CircuitLabelBox = copy(visible = false)

    internal fun overlaps(other: CircuitLabelBox, gap: Float): Boolean =
        left < other.right + gap && other.left < right + gap &&
            top < other.bottom + gap && other.top < bottom + gap
}

/**
 * Shifts this box the minimum amount needed to lie inside a
 * [canvasWidth] x [canvasHeight] canvas, following the rule
 * DiagramPrimitives.clampInside uses for geometry diagrams: the top-left
 * corner is coerced into 0..(canvas - boxSize) per axis. A box wider (or
 * taller) than the canvas is pinned to the canvas origin on that axis, so
 * its start stays visible even though its far end still overflows. A
 * non-positive or non-finite canvas (before first layout) leaves the box
 * untouched.
 */
fun CircuitLabelBox.clampedToCanvas(canvasWidth: Float, canvasHeight: Float): CircuitLabelBox {
    if (canvasWidth <= 0f || canvasHeight <= 0f || !canvasWidth.isFinite() || !canvasHeight.isFinite()) return this
    val maxLeft = (canvasWidth - (right - left)).coerceAtLeast(0f)
    val maxTop = (canvasHeight - (bottom - top)).coerceAtLeast(0f)
    return shifted(left.coerceIn(0f, maxLeft) - left, top.coerceIn(0f, maxTop) - top)
}

/** Component reference designators win over numeric readouts when space is tight. */
const val CIRCUIT_LABEL_NAME_PRIORITY = 0
const val CIRCUIT_LABEL_VALUE_PRIORITY = 1

/**
 * Resolves overlaps between on-canvas labels without changing any values.
 *
 * Boxes are considered in priority order so a component name always wins over
 * a V/A/W readout. A colliding label is first stacked just below its natural
 * position, then just above it, for a few steps. If every candidate still
 * collides, only that label is hidden; its value is never rewritten.
 */
fun resolveCircuitLabelBoxes(
    boxes: List<CircuitLabelBox>,
    gap: Float = 2f,
    maxSteps: Int = 4,
    canvasWidth: Float? = null,
    canvasHeight: Float? = null,
): List<CircuitLabelBox> {
    val clampWidth = canvasWidth?.takeIf { it > 0f && it.isFinite() }
    val clampHeight = canvasHeight?.takeIf { it > 0f && it.isFinite() }
    fun clamped(box: CircuitLabelBox): CircuitLabelBox =
        if (clampWidth != null && clampHeight != null) box.clampedToCanvas(clampWidth, clampHeight) else box
    val placed = ArrayList<CircuitLabelBox>(boxes.size)
    for (box in boxes.sortedWith(compareBy({ it.priority }, { it.key }))) {
        // Clamp the natural position first, then re-clamp every stacked
        // candidate, so relocation near an edge cannot push a label back
        // off-canvas and the overlap test sees the box that will be drawn.
        val natural = clamped(box)
        val step = maxOf(1f, natural.bottom - natural.top + gap)
        // Names must stay visible even in a dense cluster; readouts may be
        // dropped once a few nearby stack positions are exhausted.
        val attempts = if (box.priority == CIRCUIT_LABEL_NAME_PRIORITY) maxSteps * 2 else maxSteps
        var chosen: CircuitLabelBox? = null
        for (attempt in 0..attempts) {
            val candidate = clamped(
                when {
                    attempt == 0 -> natural
                    attempt % 2 == 1 -> natural.shifted(0f, step * ((attempt + 1) / 2))
                    else -> natural.shifted(0f, -step * (attempt / 2))
                }
            )
            if (placed.none { it.visible && it.overlaps(candidate, gap) }) {
                chosen = candidate
                break
            }
        }
        // The fallback position is the clamped natural box: the renderer
        // draws a name even when the resolver gives up on it, so it must
        // still start inside the canvas rather than at the raw position.
        placed.add(chosen ?: natural.hidden())
    }
    return placed
}
