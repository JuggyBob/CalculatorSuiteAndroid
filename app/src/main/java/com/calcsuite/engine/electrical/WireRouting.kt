package com.calcsuite.engine.electrical

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A finite-world-coordinate route point. Validation is performed by the codec and integrity pass. */
data class CircuitPoint(val x: Double, val y: Double) {
    val first: Double get() = x
    val second: Double get() = y

    fun toPair(): Pair<Double, Double> = x to y
}

/** How the points of a wire were produced. */
enum class WireRouteMode { AUTO, MANUAL }

/** A complete wire polyline, including both exact terminal anchors. */
data class WireRoute(
    val mode: WireRouteMode,
    val points: List<CircuitPoint>,
)

object WireRouting {
    /** Maximum number of points persisted for one wire. */
    const val MAX_POINTS_PER_WIRE = 64

    /** Maximum number of route points persisted across a circuit. */
    const val MAX_TOTAL_ROUTE_POINTS = 8_000

    /** Clearance used by automatic routing and maintenance intersection checks. */
    const val ROUTE_CLEARANCE = OrthogonalWireRouter.ROUTE_CLEARANCE

    private const val EPSILON = 1e-9

    fun isFinite(point: CircuitPoint): Boolean = point.x.isFinite() && point.y.isFinite()

    fun distance(a: CircuitPoint, b: CircuitPoint): Double = hypot(a.x - b.x, a.y - b.y)

    fun nearestPointOnSegment(point: CircuitPoint, start: CircuitPoint, end: CircuitPoint): CircuitPoint {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0 || !lengthSquared.isFinite()) return start
        val t = ((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared
        val clamped = t.coerceIn(0.0, 1.0)
        return CircuitPoint(start.x + clamped * dx, start.y + clamped * dy)
    }

    /** Euclidean distance from a point to a closed line segment. */
    fun distanceToSegment(point: CircuitPoint, start: CircuitPoint, end: CircuitPoint): Double {
        if (!isFinite(point) || !isFinite(start) || !isFinite(end)) return Double.NaN
        return distance(point, nearestPointOnSegment(point, start, end))
    }

    /** Euclidean distance from a point to a polyline. */
    fun distanceToPolyline(point: CircuitPoint, points: List<CircuitPoint>): Double {
        if (points.isEmpty()) return Double.POSITIVE_INFINITY
        if (points.size == 1) return distance(point, points[0])
        var best = Double.POSITIVE_INFINITY
        for (index in 1 until points.size) {
            val distance = distanceToSegment(point, points[index - 1], points[index])
            if (distance < best) best = distance
        }
        return best
    }

    /** Shortest Euclidean distance between two closed line segments. */
    fun segmentDistance(
        firstStart: CircuitPoint,
        firstEnd: CircuitPoint,
        secondStart: CircuitPoint,
        secondEnd: CircuitPoint,
    ): Double {
        if (segmentsIntersect(firstStart, firstEnd, secondStart, secondEnd)) return 0.0
        return min(
            min(
                distanceToSegment(firstStart, secondStart, secondEnd),
                distanceToSegment(firstEnd, secondStart, secondEnd),
            ),
            min(
                distanceToSegment(secondStart, firstStart, firstEnd),
                distanceToSegment(secondEnd, firstStart, firstEnd),
            ),
        )
    }

    /** True when two closed line segments touch or cross. */
    fun segmentsIntersect(
        firstStart: CircuitPoint,
        firstEnd: CircuitPoint,
        secondStart: CircuitPoint,
        secondEnd: CircuitPoint,
    ): Boolean {
        if (!isFinite(firstStart) || !isFinite(firstEnd) ||
            !isFinite(secondStart) || !isFinite(secondEnd)
        ) {
            return false
        }
        val firstDx = firstEnd.x - firstStart.x
        val firstDy = firstEnd.y - firstStart.y
        val secondDx = secondEnd.x - secondStart.x
        val secondDy = secondEnd.y - secondStart.y
        val denominator = firstDx * secondDy - firstDy * secondDx
        if (denominator != 0.0 && denominator.isFinite()) {
            val startDx = secondStart.x - firstStart.x
            val startDy = secondStart.y - firstStart.y
            val firstT = (startDx * secondDy - startDy * secondDx) / denominator
            val secondT = (startDx * firstDy - startDy * firstDx) / denominator
            return firstT in 0.0..1.0 && secondT in 0.0..1.0
        }

        fun onSegment(point: CircuitPoint, start: CircuitPoint, end: CircuitPoint): Boolean =
            point.x in min(start.x, end.x)..max(start.x, end.x) &&
                point.y in min(start.y, end.y)..max(start.y, end.y) &&
                abs((point.x - start.x) * (end.y - start.y) -
                    (point.y - start.y) * (end.x - start.x)) <= EPSILON

        return onSegment(firstStart, secondStart, secondEnd) ||
            onSegment(firstEnd, secondStart, secondEnd) ||
            onSegment(secondStart, firstStart, firstEnd) ||
            onSegment(secondEnd, firstStart, firstEnd)
    }

    /** True when a segment touches or crosses an AABB expressed as left, top, right, bottom. */
    fun segmentIntersectsBounds(
        start: CircuitPoint,
        end: CircuitPoint,
        bounds: DoubleArray,
    ): Boolean {
        if (bounds.size != 4 || !isFinite(start) || !isFinite(end) ||
            bounds.any { !it.isFinite() } || bounds[0] > bounds[2] || bounds[1] > bounds[3]
        ) {
            return false
        }
        var entering = 0.0
        var leaving = 1.0
        val origins = doubleArrayOf(start.x, start.y)
        val directions = doubleArrayOf(end.x - start.x, end.y - start.y)
        val minimums = doubleArrayOf(bounds[0], bounds[1])
        val maximums = doubleArrayOf(bounds[2], bounds[3])
        for (axis in 0..1) {
            val direction = directions[axis]
            val origin = origins[axis]
            if (direction == 0.0) {
                if (origin < minimums[axis] || origin > maximums[axis]) return false
                continue
            }
            var first = (minimums[axis] - origin) / direction
            var second = (maximums[axis] - origin) / direction
            if (first > second) {
                val swap = first
                first = second
                second = swap
            }
            entering = max(entering, first)
            leaving = min(leaving, second)
            if (entering > leaving) return false
        }
        return true
    }

    fun polylineIntersectsBounds(points: List<CircuitPoint>, bounds: DoubleArray): Boolean {
        if (bounds.size != 4 || bounds.any { !it.isFinite() }) return false
        if (points.size == 1) {
            val point = points[0]
            return point.x in bounds[0]..bounds[2] && point.y in bounds[1]..bounds[3]
        }
        for (index in 1 until points.size) {
            if (segmentIntersectsBounds(points[index - 1], points[index], bounds)) return true
        }
        return false
    }

    fun isOrthogonal(points: List<CircuitPoint>): Boolean {
        for (index in 1 until points.size) {
            val dx = points[index].x - points[index - 1].x
            val dy = points[index].y - points[index - 1].y
            if (dx != 0.0 && dy != 0.0) return false
        }
        return true
    }

    fun pointsWithinPerWireLimit(points: List<CircuitPoint>): Boolean =
        points.size in 2..MAX_POINTS_PER_WIRE && points.all { isFinite(it) }

    fun totalRoutePoints(circuit: Circuit): Int =
        circuit.wires.sumOf { it.route?.points?.size ?: 0 }

    /** Whether replacing one wire's route keeps the whole document within its persistence budget. */
    fun canReplaceRoute(circuit: Circuit, wireId: String, points: List<CircuitPoint>): Boolean {
        if (!pointsWithinPerWireLimit(points)) return false
        val previous = circuit.wire(wireId)?.route?.points?.size ?: 0
        return totalRoutePoints(circuit).toLong() - previous + points.size <= MAX_TOTAL_ROUTE_POINTS
    }
}

/** Point/segment helpers for callers that prefer top-level pure functions. */
fun distanceToSegment(point: CircuitPoint, start: CircuitPoint, end: CircuitPoint): Double =
    WireRouting.distanceToSegment(point, start, end)

fun distanceToPolyline(point: CircuitPoint, points: List<CircuitPoint>): Double =
    WireRouting.distanceToPolyline(point, points)

fun segmentDistance(
    firstStart: CircuitPoint,
    firstEnd: CircuitPoint,
    secondStart: CircuitPoint,
    secondEnd: CircuitPoint,
): Double = WireRouting.segmentDistance(firstStart, firstEnd, secondStart, secondEnd)

/**
 * Converts freely moved bends into an orthogonal polyline while preserving
 * the exact first and last anchors. Diagonal segments continue the previous
 * axis when possible; otherwise horizontal-first is the stable default.
 */
object WirePathOrthogonalizer {
    fun orthogonalize(
        points: List<CircuitPoint>,
        maxPoints: Int = WireRouting.MAX_POINTS_PER_WIRE,
    ): List<CircuitPoint> = orthogonalizeOrNull(points, maxPoints)
        ?: throw IllegalArgumentException("The orthogonal route is invalid or exceeds $maxPoints points")

    /** Nullable variant for editor commands that must reject an edit without mutating the circuit. */
    fun orthogonalizeOrNull(
        points: List<CircuitPoint>,
        maxPoints: Int = WireRouting.MAX_POINTS_PER_WIRE,
    ): List<CircuitPoint>? {
        if (maxPoints < 0 || points.any { !WireRouting.isFinite(it) }) return null
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return listOf(points.first())

        val result = mutableListOf(points.first())
        var previousDirection: Direction? = null
        for (index in 1 until points.size) {
            val current = result.last()
            val next = points[index]
            val dx = next.x - current.x
            val dy = next.y - current.y
            if (dx == 0.0 && dy == 0.0) continue

            if (dx != 0.0 && dy != 0.0) {
                val horizontalFirst = CircuitPoint(next.x, current.y)
                val verticalFirst = CircuitPoint(current.x, next.y)
                val preferred = if (previousDirection == Direction.VERTICAL) verticalFirst else horizontalFirst
                val alternative = if (preferred == verticalFirst) horizontalFirst else verticalFirst
                fun reversesPrevious(candidate: CircuitPoint): Boolean {
                    if (result.size < 2) return false
                    val before = result[result.size - 2]
                    val previousX = current.x - before.x
                    val previousY = current.y - before.y
                    val candidateX = candidate.x - current.x
                    val candidateY = candidate.y - current.y
                    return previousX * candidateX + previousY * candidateY < 0.0
                }
                // Continuing the incoming axis is the stable preference, but
                // never choose a corner that doubles back over the path built
                // so far. This keeps a two-diagonal dogleg from collapsing
                // into an overlapping out-and-back route.
                val corner = when {
                    preferred in result -> alternative
                    reversesPrevious(preferred) && !reversesPrevious(alternative) -> alternative
                    else -> preferred
                }
                appendDistinct(result, corner)
                previousDirection = if (corner.y == next.y) Direction.HORIZONTAL else Direction.VERTICAL
            } else {
                previousDirection = if (dy == 0.0) Direction.HORIZONTAL else Direction.VERTICAL
            }
            appendDistinct(result, next)
        }

        val simplified = simplifyCollinear(result)
        if (simplified.size > maxPoints) return null
        return simplified.ifEmpty { listOf(points.first(), points.last()) }
    }

    private enum class Direction { HORIZONTAL, VERTICAL }

    private fun appendDistinct(points: MutableList<CircuitPoint>, point: CircuitPoint) {
        if (points.lastOrNull() != point) points.add(point)
    }

    private fun simplifyCollinear(points: List<CircuitPoint>): List<CircuitPoint> {
        if (points.size < 3) return points
        val result = mutableListOf(points[0])
        for (index in 1 until points.size) {
            val point = points[index]
            if (result.lastOrNull() == point) continue
            while (result.size >= 2) {
                val before = result[result.size - 2]
                val current = result.last()
                val firstHorizontal = before.y == current.y
                val secondHorizontal = current.y == point.y
                val firstVertical = before.x == current.x
                val secondVertical = current.x == point.x
                if ((firstHorizontal && secondHorizontal) || (firstVertical && secondVertical)) {
                    result.removeAt(result.lastIndex)
                } else {
                    break
                }
            }
            result.add(point)
        }
        return result
    }
}

/** Resolves persisted, stale, manual, and legacy routes against current terminal anchors. */
object WireRouteResolver {
    fun resolveWire(wire: CircuitWire, circuit: Circuit): List<CircuitPoint>? {
        if (wire.from == wire.to) return null
        val from = CircuitGeometry.terminalPoint(circuit, wire.from) ?: return null
        val to = CircuitGeometry.terminalPoint(circuit, wire.to) ?: return null
        val fromPoint = CircuitPoint(from.first, from.second)
        val toPoint = CircuitPoint(to.first, to.second)
        val route = wire.route
        if (route == null) {
            return OrthogonalWireRouter.route(circuit, wire.from, wire.to)?.points
        }
        if (route.points.size !in 2..WireRouting.MAX_POINTS_PER_WIRE ||
            route.points.any { !WireRouting.isFinite(it) }
        ) {
            return if (route.mode == WireRouteMode.AUTO) {
                OrthogonalWireRouter.route(circuit, wire.from, wire.to)?.points
            } else {
                null
            }
        }
        return when (route.mode) {
            WireRouteMode.MANUAL -> {
                val interior = route.points.subList(1, route.points.size - 1)
                WirePathOrthogonalizer.orthogonalizeOrNull(listOf(fromPoint) + interior + toPoint)
            }
            WireRouteMode.AUTO -> {
                if (route.points.first() == fromPoint && route.points.last() == toPoint &&
                    OrthogonalWireRouter.isAutomaticRouteValid(circuit, wire, route.points)
                ) {
                    route.points
                } else {
                    OrthogonalWireRouter.route(circuit, wire.from, wire.to)?.points
                }
            }
        }
    }

    fun resolveAll(circuit: Circuit): Map<String, List<CircuitPoint>> = buildMap {
        for (wire in circuit.wires) {
            resolveWire(wire, circuit)?.let { put(wire.id, it) }
        }
    }
}

/** Route recomputation and exact-anchor maintenance after document edits. */
object WireRouteMaintenance {
    fun routeAllAutomatic(
        circuit: Circuit,
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): Circuit {
        var total = circuit.wires
            .filter { it.route?.mode == WireRouteMode.MANUAL }
            .sumOf { it.route?.points?.size ?: 0 }
        if (total > WireRouting.MAX_TOTAL_ROUTE_POINTS) return circuit
        var changed = false
        val wires = circuit.wires.map { wire ->
            if (wire.route?.mode == WireRouteMode.MANUAL) return@map wire
            val points = OrthogonalWireRouter.route(circuit, wire.from, wire.to, options)?.points
            if (points == null || total + points.size > WireRouting.MAX_TOTAL_ROUTE_POINTS) {
                if (wire.route != null) changed = true
                wire.copy(route = null)
            } else {
                total += points.size
                val route = WireRoute(WireRouteMode.AUTO, points)
                if (wire.route != route) changed = true
                wire.copy(route = route)
            }
        }
        return if (changed) circuit.copy(wires = wires) else circuit
    }

    fun rerouteAttached(
        circuit: Circuit,
        componentId: String,
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): Circuit = updateRoutes(
        circuit,
        circuit.wires
            .filter { it.from.componentId == componentId || it.to.componentId == componentId }
            .map { it.id }
            .toSet(),
        options,
    )

    fun rerouteAfterComponentAdded(
        old: Circuit,
        new: Circuit,
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): Circuit {
        val addedIds = new.components
            .filter { component -> old.components.none { it.id == component.id } }
            .map { it.id }
            .toSet()
        if (addedIds.isEmpty()) return new
        val addedBounds = new.components
            .filter { it.id in addedIds }
            .map { CircuitGeometry.componentBounds(it).inflated(WireRouting.ROUTE_CLEARANCE) }
        val rerouteIds = mutableSetOf<String>()
        for (wire in old.wires) {
            if (wire.route?.mode == WireRouteMode.MANUAL) continue
            val points = WireRouteResolver.resolveWire(wire, old) ?: continue
            if (addedBounds.any { WireRouting.polylineIntersectsBounds(points, it) }) {
                rerouteIds.add(wire.id)
            }
        }
        // Newly introduced wires have no old path to test; route them directly.
        rerouteIds.addAll(new.wires.filter { wire -> old.wires.none { it.id == wire.id } }.map { it.id })
        return updateRoutes(new, rerouteIds, options)
    }

    fun rerouteAfterGeometryChange(
        old: Circuit,
        new: Circuit,
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): Circuit {
        val changed = new.components.mapNotNull { component ->
            val before = old.component(component.id)
            if (before == null || before.x != component.x || before.y != component.y ||
                before.rotationDegrees != component.rotationDegrees
            ) {
                component
            } else {
                null
            }
        }
        if (changed.isEmpty()) return new
        val changedIds = changed.map { it.id }.toSet()
        val changedBounds = changed.map { CircuitGeometry.componentBounds(it).inflated(WireRouting.ROUTE_CLEARANCE) }
        val rerouteIds = mutableSetOf<String>()
        for (wire in old.wires) {
            val attached = wire.from.componentId in changedIds || wire.to.componentId in changedIds
            val intersects = if (wire.route?.mode == WireRouteMode.MANUAL) {
                false
            } else {
                val points = WireRouteResolver.resolveWire(wire, old)
                points != null && changedBounds.any { WireRouting.polylineIntersectsBounds(points, it) }
            }
            if (attached || intersects) rerouteIds.add(wire.id)
        }
        return updateRoutes(new, rerouteIds, options)
    }

    /** Replaces one wire with a fresh automatic route in one document change. */
    fun rerouteWire(
        circuit: Circuit,
        wireId: String,
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): Circuit = updateRoutes(circuit, setOf(wireId), options, forceAutomatic = true)

    /** Switches a wire to MANUAL by materializing its currently resolved points. */
    fun materializeManual(circuit: Circuit, wireId: String): Circuit {
        val wire = circuit.wire(wireId) ?: return circuit
        if (wire.route?.mode == WireRouteMode.MANUAL) return circuit
        val points = resolveWire(wire, circuit) ?: return circuit
        if (!WireRouting.canReplaceRoute(circuit, wireId, points)) return circuit
        val route = WireRoute(WireRouteMode.MANUAL, points)
        return if (route == wire.route) circuit else circuit.copy(
            wires = circuit.wires.map { if (it.id == wireId) it.copy(route = route) else it },
        )
    }

    fun resolveWire(wire: CircuitWire, circuit: Circuit): List<CircuitPoint>? =
        WireRouteResolver.resolveWire(wire, circuit)

    fun resolveAll(circuit: Circuit): Map<String, List<CircuitPoint>> =
        WireRouteResolver.resolveAll(circuit)

    /** Cheap exact-anchor path used only while a component drag is in progress. */
    fun temporaryRoute(wire: CircuitWire, circuit: Circuit): List<CircuitPoint>? {
        if (wire.route?.mode == WireRouteMode.MANUAL) return resolveWire(wire, circuit)
        val from = CircuitGeometry.terminalPoint(circuit, wire.from) ?: return null
        val to = CircuitGeometry.terminalPoint(circuit, wire.to) ?: return null
        val start = CircuitPoint(from.first, from.second)
        val end = CircuitPoint(to.first, to.second)
        return WirePathOrthogonalizer.orthogonalizeOrNull(listOf(start, CircuitPoint(end.x, start.y), end))
    }

    private fun updateRoutes(
        circuit: Circuit,
        ids: Set<String>,
        options: OrthogonalWireRouter.Options,
        forceAutomatic: Boolean = false,
    ): Circuit {
        if (ids.isEmpty()) return circuit
        var total = WireRouting.totalRoutePoints(circuit)
        var changed = false
        val wires = circuit.wires.map { wire ->
            if (wire.id !in ids) return@map wire
            val previousCount = wire.route?.points?.size ?: 0
            val updated = if (forceAutomatic || wire.route?.mode != WireRouteMode.MANUAL) {
                val points = OrthogonalWireRouter.route(circuit, wire.from, wire.to, options)?.points
                if (points != null && total - previousCount + points.size <= WireRouting.MAX_TOTAL_ROUTE_POINTS) {
                    wire.copy(route = WireRoute(WireRouteMode.AUTO, points))
                } else {
                    // An unresolved automatic wire is safer than a persisted
                    // stale/blocked polyline. Null retains AUTO semantics.
                    wire.copy(route = null)
                }
            } else {
                val points = resolveWire(wire, circuit)
                if (points != null && total - previousCount + points.size <= WireRouting.MAX_TOTAL_ROUTE_POINTS) {
                    wire.copy(route = WireRoute(WireRouteMode.MANUAL, points))
                } else {
                    wire
                }
            }
            if (updated != wire) changed = true
            total += (updated.route?.points?.size ?: 0) - previousCount
            updated
        }
        return if (changed) circuit.copy(wires = wires) else circuit
    }
}

private fun DoubleArray.inflated(clearance: Double): DoubleArray = doubleArrayOf(
    this[0] - clearance,
    this[1] - clearance,
    this[2] + clearance,
    this[3] + clearance,
)
