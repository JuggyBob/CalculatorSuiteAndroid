package com.calcsuite.engine.electrical

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Where the parts of a circuit are drawn.
 *
 * The drawing uses **world units**: a component is a fixed size in those
 * units, and the picture is scaled by the zoom. The terminals are placed
 * from the component's own position and degree rotation, so a component keeps
 * its connections when it is moved or turned. Positive rotation is clockwise
 * as seen on screen (world Y points the other way from screen Y).
 */
object CircuitGeometry {

    /** How wide a two-terminal part is drawn. */
    const val COMPONENT_WIDTH = 90.0

    /** How tall a two-terminal part is drawn. */
    const val COMPONENT_HEIGHT = 44.0

    /** How far the terminals are from the middle of a two-terminal part. */
    const val TERMINAL_OFFSET = COMPONENT_WIDTH / 2

    /**
     * The editor's positive turn is **clockwise on screen**. World Y grows
     * upwards while screen Y grows downwards, so the matching mathematical
     * angle in world coordinates is the negation of [rotationDegrees]. Every
     * placement (terminals, normals and bounds) uses this one conversion, so
     * wires stay anchored to the same physical ends while a part turns.
     */
    private fun clockwiseWorldTurn(rotationDegrees: Double): Double =
        Math.toRadians(-rotationDegrees)

    /** Width of the specialized ground body. */
    const val GROUND_WIDTH = 40.0

    /** Height of the specialized ground body below its top anchor. */
    const val GROUND_HEIGHT = 30.0

    /**
     * The terminal of a part, in world units.
     *
     * The first terminal is on the left and the second on the right. A ground
     * has its single terminal at the top of its specialized body.
     */
    fun terminalPosition(component: CircuitComponent, index: Int): Pair<Double, Double> {
        val local = when {
            component.terminalCount <= 1 -> 0.0 to 0.0
            index == 0 -> -TERMINAL_OFFSET to 0.0
            else -> TERMINAL_OFFSET to 0.0
        }
        val turn = clockwiseWorldTurn(component.rotationDegrees)
        val x = local.first * cos(turn) - local.second * sin(turn)
        val y = local.first * sin(turn) + local.second * cos(turn)
        return component.x + x to component.y + y
    }

    /** The point of a valid terminal, in world units. */
    fun terminalPoint(circuit: Circuit, terminal: TerminalRef): Pair<Double, Double>? {
        val component = circuit.component(terminal.componentId) ?: return null
        if (terminal.index !in 0 until component.terminalCount) return null
        return terminalPosition(component, terminal.index)
    }

    /** The outward unit normal of a terminal, in world coordinates. */
    fun terminalNormal(component: CircuitComponent, index: Int): CircuitPoint {
        val local = when {
            component.terminalCount <= 1 -> 0.0 to 1.0
            index == 0 -> -1.0 to 0.0
            else -> 1.0 to 0.0
        }
        val turn = clockwiseWorldTurn(component.rotationDegrees)
        val x = local.first * cos(turn) - local.second * sin(turn)
        val y = local.first * sin(turn) + local.second * cos(turn)
        return CircuitPoint(x, y)
    }

    /**
     * The point where a terminal's outward ray leaves its clearance-inflated
     * AABB. This is a geometry helper only; Phase 2's router chooses the actual
     * orthogonal escape candidates.
     */
    fun escapePort(component: CircuitComponent, index: Int, clearance: Double): CircuitPoint {
        require(clearance.isFinite() && clearance >= 0.0) { "clearance must be finite and nonnegative" }
        val anchor = terminalPosition(component, index)
        val normal = terminalNormal(component, index)
        val bounds = componentBounds(component)
        val left = bounds[0] - clearance
        val top = bounds[1] - clearance
        val right = bounds[2] + clearance
        val bottom = bounds[3] + clearance
        var distance = Double.POSITIVE_INFINITY
        if (normal.x > 0.0) distance = min(distance, (right - anchor.first) / normal.x)
        if (normal.x < 0.0) distance = min(distance, (left - anchor.first) / normal.x)
        if (normal.y > 0.0) distance = min(distance, (bottom - anchor.second) / normal.y)
        if (normal.y < 0.0) distance = min(distance, (top - anchor.second) / normal.y)
        if (!distance.isFinite()) return CircuitPoint(anchor.first, anchor.second)
        return CircuitPoint(
            anchor.first + normal.x * max(0.0, distance),
            anchor.second + normal.y * max(0.0, distance),
        )
    }

    /** The AABB of the rotated local symbol/lead rectangle. */
    fun componentBounds(component: CircuitComponent): DoubleArray {
        val halfWidth = if (component.kind == ComponentKind.GROUND) GROUND_WIDTH / 2 else COMPONENT_WIDTH / 2
        val top = if (component.kind == ComponentKind.GROUND) 0.0 else COMPONENT_HEIGHT / 2
        val bottom = if (component.kind == ComponentKind.GROUND) -GROUND_HEIGHT else -COMPONENT_HEIGHT / 2
        val turn = clockwiseWorldTurn(component.rotationDegrees)
        val cosine = cos(turn)
        val sine = sin(turn)
        var left = Double.POSITIVE_INFINITY
        var topWorld = Double.POSITIVE_INFINITY
        var right = Double.NEGATIVE_INFINITY
        var bottomWorld = Double.NEGATIVE_INFINITY
        for (localX in listOf(-halfWidth, halfWidth)) {
            for (localY in listOf(bottom, top)) {
                val x = component.x + localX * cosine - localY * sine
                val y = component.y + localX * sine + localY * cosine
                left = min(left, x)
                topWorld = min(topWorld, y)
                right = max(right, x)
                bottomWorld = max(bottomWorld, y)
            }
        }
        return doubleArrayOf(left, topWorld, right, bottomWorld)
    }

    /** True when a world point is inside a part's rotated AABB. */
    fun hits(component: CircuitComponent, x: Double, y: Double, slack: Double = 8.0): Boolean {
        if (!x.isFinite() || !y.isFinite() || !slack.isFinite()) return false
        val bounds = componentBounds(component)
        return x >= bounds[0] - slack && x <= bounds[2] + slack &&
            y >= bounds[1] - slack && y <= bounds[3] + slack
    }

    /** The part under a world point, the last one added first. */
    fun componentAt(circuit: Circuit, x: Double, y: Double): CircuitComponent? =
        circuit.components.lastOrNull { hits(it, x, y) }

    /** The nearest terminal within a Euclidean world-distance radius. */
    fun terminalAt(
        circuit: Circuit,
        x: Double,
        y: Double,
        distance: Double,
    ): TerminalRef? {
        if (!x.isFinite() || !y.isFinite() || !distance.isFinite() || distance < 0.0) return null
        var found: TerminalRef? = null
        var bestSquared = distance * distance
        if (!bestSquared.isFinite()) bestSquared = Double.MAX_VALUE
        for (component in circuit.components) {
            for (terminal in component.terminals) {
                val point = terminalPosition(component, terminal.index)
                val dx = point.first - x
                val dy = point.second - y
                val squared = dx * dx + dy * dy
                if (squared.isFinite() && (squared < bestSquared ||
                        (found == null && squared == bestSquared))
                ) {
                    bestSquared = squared
                    found = terminal
                }
            }
        }
        return found
    }

    /** The grid the parts snap to. */
    const val GRID = 10.0

    /** A finite point moved onto the grid. Non-finite values are left for integrity validation. */
    fun snap(value: Double): Double = if (value.isFinite()) Math.round(value / GRID) * GRID else value
}
