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
): List<CircuitLabelBox> {
    val placed = ArrayList<CircuitLabelBox>(boxes.size)
    for (box in boxes.sortedWith(compareBy({ it.priority }, { it.key }))) {
        val step = maxOf(1f, box.bottom - box.top + gap)
        // Names must stay visible even in a dense cluster; readouts may be
        // dropped once a few nearby stack positions are exhausted.
        val attempts = if (box.priority == CIRCUIT_LABEL_NAME_PRIORITY) maxSteps * 2 else maxSteps
        var chosen: CircuitLabelBox? = null
        for (attempt in 0..attempts) {
            val candidate = when {
                attempt == 0 -> box
                attempt % 2 == 1 -> box.shifted(0f, step * ((attempt + 1) / 2))
                else -> box.shifted(0f, -step * (attempt / 2))
            }
            if (placed.none { it.visible && it.overlaps(candidate, gap) }) {
                chosen = candidate
                break
            }
        }
        placed.add(chosen ?: box.hidden())
    }
    return placed
}
