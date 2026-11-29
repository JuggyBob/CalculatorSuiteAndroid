package com.calcsuite.engine.electrical

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic obstacle-aware routing on a compressed orthogonal (Hanan) grid.
 *
 * Component bounds are hard obstacles. The only portions of a route permitted
 * inside an owner's inflated bounds are its orthogonal terminal escape stubs.
 * Existing wires deliberately do not participate in the graph: crossings do
 * not become electrical nodes.
 */
object OrthogonalWireRouter {
    const val ROUTE_CLEARANCE = 16.0
    const val BEND_PENALTY = 24.0
    const val MAX_GRAPH_NODES = 20_000
    const val MAX_SEARCH_STATES = 80_000
    const val DEFAULT_ENDPOINT_ENVELOPE_MARGIN = 160.0

    private const val EPSILON = 1e-9

    /** Budgets and deterministic tie-break controls for one routing attempt. */
    data class Options(
        val clearance: Double = ROUTE_CLEARANCE,
        val bendPenalty: Double = BEND_PENALTY,
        val endpointEnvelopeMargin: Double = DEFAULT_ENDPOINT_ENVELOPE_MARGIN,
        val maxGraphNodes: Int = MAX_GRAPH_NODES,
        val maxSearchStates: Int = MAX_SEARCH_STATES,
        val tieBreakVariant: Int = 0,
        /**
         * If two legal, non-overlapping bodies have overlapping clearance
         * regions, retry with progressively smaller clearances. Every attempt
         * still rejects any segment that enters a raw component body.
         */
        val allowClearanceFallback: Boolean = true,
    )

    /**
     * Routes one wire, or returns null when no provably clear route fits the
     * budgets. A failure never falls back to a line known to cross a component.
     */
    fun route(
        circuit: Circuit,
        from: TerminalRef,
        to: TerminalRef,
        options: Options = Options(),
    ): WireRoute? {
        if (from == to || !options.isUsable()) return null
        for (clearance in clearanceSequence(options)) {
            val attempt = if (clearance == options.clearance) options else options.copy(clearance = clearance)
            val result = routeOnce(circuit, from, to, attempt)
            if (result != null) return result
        }
        return null
    }

    private fun routeOnce(
        circuit: Circuit,
        from: TerminalRef,
        to: TerminalRef,
        options: Options,
    ): WireRoute? {
        val fromComponent = circuit.component(from.componentId) ?: return null
        val toComponent = circuit.component(to.componentId) ?: return null
        if (from.index !in 0 until fromComponent.terminalCount ||
            to.index !in 0 until toComponent.terminalCount
        ) {
            return null
        }
        if (!fromComponent.x.isFinite() || !fromComponent.y.isFinite() ||
            !toComponent.x.isFinite() || !toComponent.y.isFinite() ||
            !fromComponent.rotationDegrees.isFinite() ||
            !toComponent.rotationDegrees.isFinite()
        ) {
            return null
        }

        val obstacles = circuit.components.map { component ->
            val raw = CircuitGeometry.componentBounds(component)
            val left = raw[0] - options.clearance
            val top = raw[1] - options.clearance
            val right = raw[2] + options.clearance
            val bottom = raw[3] + options.clearance
            if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
                return null
            }
            Obstacle(component.id, left, top, right, bottom)
        }
        if (circuit.components.any {
                !it.x.isFinite() || !it.y.isFinite() || !it.rotationDegrees.isFinite()
            }
        ) {
            return null
        }

        val startEscapes = escapeCandidates(fromComponent, from.index, obstacles, options.clearance)
        val endEscapes = escapeCandidates(toComponent, to.index, obstacles, options.clearance)
        if (startEscapes.isEmpty() || endEscapes.isEmpty()) return null

        val allPorts = startEscapes.map { it.port } + endEscapes.map { it.port }
        val envelope = envelopeOf(allPorts, options.endpointEnvelopeMargin)
        val localObstacles = obstacles.filter { it.intersects(envelope) }

        // The local graph is clipped to its endpoint envelope, so obstacles
        // outside that envelope cannot be crossed by a local result. If it
        // cannot find a path, retry once with the complete obstacle set.
        val points = routeWithObstacles(localObstacles, startEscapes, endEscapes, envelope, options)
            ?: routeWithObstacles(obstacles, startEscapes, endEscapes, null, options)
            ?: return null

        if (points.size !in 2..WireRouting.MAX_POINTS_PER_WIRE ||
            points.first() != startEscapes.first().points.first() ||
            points.last() != endEscapes.first().points.first() ||
            !WireRouting.isOrthogonal(points) ||
            !isAutomaticRouteValidOnce(circuit, CircuitWire("validation", from, to), points, options.clearance)
        ) {
            return null
        }
        return WireRoute(WireRouteMode.AUTO, points)
    }

    /**
     * Structural and obstacle validation used before a stored AUTO route is
     * reused. A route produced by the clearance fallback is still valid, so
     * the same strict-first sequence is used here.
     */
    fun isAutomaticRouteValid(
        circuit: Circuit,
        wire: CircuitWire,
        points: List<CircuitPoint>,
        clearance: Double = ROUTE_CLEARANCE,
    ): Boolean {
        if (!clearance.isFinite() || clearance < 0.0) return false
        val options = Options(clearance = clearance)
        return clearanceSequence(options).any { attempt ->
            isAutomaticRouteValidOnce(circuit, wire, points, attempt)
        }
    }

    private fun isAutomaticRouteValidOnce(
        circuit: Circuit,
        wire: CircuitWire,
        points: List<CircuitPoint>,
        clearance: Double,
    ): Boolean {
        if (!clearance.isFinite() || clearance < 0.0) return false
        if (wire.from == wire.to || points.size !in 2..WireRouting.MAX_POINTS_PER_WIRE) return false
        if (points.any { !WireRouting.isFinite(it) } || !WireRouting.isOrthogonal(points)) return false
        if (points.zipWithNext().any { it.first == it.second }) return false
        val fromComponent = circuit.component(wire.from.componentId) ?: return false
        val toComponent = circuit.component(wire.to.componentId) ?: return false
        if (wire.from.index !in 0 until fromComponent.terminalCount ||
            wire.to.index !in 0 until toComponent.terminalCount
        ) {
            return false
        }
        val fromAnchor = CircuitGeometry.terminalPoint(circuit, wire.from) ?: return false
        val toAnchor = CircuitGeometry.terminalPoint(circuit, wire.to) ?: return false
        if (points.first() != CircuitPoint(fromAnchor.first, fromAnchor.second) ||
            points.last() != CircuitPoint(toAnchor.first, toAnchor.second)
        ) {
            return false
        }
        if (circuit.components.any {
                !it.x.isFinite() || !it.y.isFinite() || !it.rotationDegrees.isFinite()
            }
        ) {
            return false
        }

        val obstacles = circuit.components.map { component ->
            val bounds = CircuitGeometry.componentBounds(component)
            Obstacle(
                component.id,
                bounds[0] - clearance,
                bounds[1] - clearance,
                bounds[2] + clearance,
                bounds[3] + clearance,
            )
        }
        if (obstacles.any { !it.isFinite() }) return false

        val allowedByOwner = mutableMapOf<String, MutableList<Segment>>()
        for (endpoint in listOf(wire.from, wire.to)) {
            val component = circuit.component(endpoint.componentId) ?: return false
            val escapes = escapeCandidates(component, endpoint.index, obstacles, clearance)
            if (escapes.isEmpty()) return false
            allowedByOwner.getOrPut(component.id) { mutableListOf() }.addAll(
                escapes.flatMap { escape -> escape.points.zipWithNext().map { Segment(it.first, it.second) } },
            )
        }

        for ((start, end) in points.zipWithNext()) {
            val segment = Segment(start, end)
            for (obstacle in obstacles) {
                val inside = segment.interiorPortion(obstacle) ?: continue
                val allowed = allowedByOwner[obstacle.componentId] ?: return false
                if (allowed.none { it.covers(inside) }) return false
            }
        }
        return true
    }

    private fun routeWithObstacles(
        obstacles: List<Obstacle>,
        starts: List<Escape>,
        ends: List<Escape>,
        envelope: Bounds?,
        options: Options,
    ): List<CircuitPoint>? {
        val ports = starts.map { it.port } + ends.map { it.port }
        val graph = buildGraph(obstacles, ports, envelope, options) ?: return null
        var best: CandidateRoute? = null

        for (start in starts) {
            val startNode = graph.index[start.port] ?: continue
            for (end in ends) {
                val endNode = graph.index[end.port] ?: continue
                val search = search(graph, startNode, endNode, options) ?: continue
                val graphPoints = search.nodeIndices.map { graph.nodes[it].point }
                val combined = simplify(
                    start.points + graphPoints + end.points.asReversed(),
                )
                if (combined.size !in 2..WireRouting.MAX_POINTS_PER_WIRE) continue
                val cost = pathCost(combined, options.bendPenalty)
                if (!cost.isFinite()) continue
                val candidate = CandidateRoute(combined, cost)
                if (best == null || candidate.compareTo(best, options.tieBreakVariant) < 0) {
                    best = candidate
                }
            }
        }
        return best?.points
    }

    private fun buildGraph(
        sourceObstacles: List<Obstacle>,
        ports: List<CircuitPoint>,
        envelope: Bounds?,
        options: Options,
    ): Graph? {
        val nodeBudget = options.maxGraphNodes.coerceAtMost(MAX_GRAPH_NODES)
        if (nodeBudget <= 0) return null
        var obstacles = sourceObstacles
        repeat(2) {
            val channels = channelsFor(obstacles, ports, envelope)
            val nodeCount = channels.first.size.toLong() * channels.second.size.toLong()
            if (nodeCount <= nodeBudget) {
                return graphFromChannels(obstacles, channels.first, channels.second, envelope, options)
            }
            val merged = mergeOverlapping(obstacles)
            if (merged.size == obstacles.size) return null
            obstacles = merged
        }
        return null
    }

    private fun graphFromChannels(
        obstacles: List<Obstacle>,
        xs: List<Double>,
        ys: List<Double>,
        envelope: Bounds?,
        options: Options,
    ): Graph? {
        val xCount = xs.size
        val yCount = ys.size
        if (xCount == 0 || yCount == 0) return null
        val indexAtGrid = IntArray(xCount * yCount) { -1 }
        val nodes = ArrayList<Node>(xCount * yCount)
        val rows = Array(yCount) { mutableListOf<Int>() }
        val columns = Array(xCount) { mutableListOf<Int>() }

        for (yIndex in ys.indices) {
            for (xIndex in xs.indices) {
                val point = CircuitPoint(xs[xIndex], ys[yIndex])
                if (obstacles.any { it.containsInterior(point) }) continue
                if (envelope != null && !envelope.contains(point)) continue
                val index = nodes.size
                indexAtGrid[yIndex * xCount + xIndex] = index
                nodes.add(Node(index, point))
                rows[yIndex].add(index)
                columns[xIndex].add(index)
            }
        }
        if (nodes.isEmpty()) return null

        fun connect(first: Node, second: Node, direction: Direction) {
            if (!segmentIsClear(first.point, second.point, obstacles, envelope)) return
            first.edges.add(Edge(second.index, direction))
            second.edges.add(Edge(first.index, direction))
        }

        for (row in rows) {
            for (position in 1 until row.size) {
                connect(nodes[row[position - 1]], nodes[row[position]], Direction.HORIZONTAL)
            }
        }
        for (column in columns) {
            for (position in 1 until column.size) {
                connect(nodes[column[position - 1]], nodes[column[position]], Direction.VERTICAL)
            }
        }

        val variant = options.tieBreakVariant.mod(2)
        for (node in nodes) {
            node.edges.sortWith(
                compareBy<Edge> { edge ->
                    val base = if (edge.direction == Direction.HORIZONTAL) 0 else 1
                    (base + variant) % 2
                }.thenBy { nodes[it.to].point.x }.thenBy { nodes[it.to].point.y }.thenBy { it.to },
            )
        }
        val index = HashMap<CircuitPoint, Int>(nodes.size * 2)
        for (node in nodes) index[node.point] = node.index
        return Graph(nodes, index)
    }

    private fun channelsFor(
        obstacles: List<Obstacle>,
        ports: List<CircuitPoint>,
        envelope: Bounds?,
    ): Pair<List<Double>, List<Double>> {
        val xChannels = sortedSetOf<Double>()
        val yChannels = sortedSetOf<Double>()
        fun addX(value: Double) {
            if (!value.isFinite()) return
            if (envelope == null || value in envelope.left..envelope.right) xChannels.add(value)
        }
        fun addY(value: Double) {
            if (!value.isFinite()) return
            if (envelope == null || value in envelope.top..envelope.bottom) yChannels.add(value)
        }
        for (port in ports) {
            addX(port.x)
            addY(port.y)
        }
        if (envelope != null) {
            addX(envelope.left)
            addX(envelope.right)
            addY(envelope.top)
            addY(envelope.bottom)
        }
        for (obstacle in obstacles) {
            if (envelope != null && !obstacle.intersects(envelope)) continue
            addX(if (envelope == null) obstacle.left else max(obstacle.left, envelope.left))
            addX(if (envelope == null) obstacle.right else min(obstacle.right, envelope.right))
            addY(if (envelope == null) obstacle.top else max(obstacle.top, envelope.top))
            addY(if (envelope == null) obstacle.bottom else min(obstacle.bottom, envelope.bottom))
        }
        return xChannels.toList() to yChannels.toList()
    }

    private fun search(
        graph: Graph,
        startNode: Int,
        endNode: Int,
        options: Options,
    ): SearchPath? {
        if (startNode == endNode) return SearchPath(listOf(startNode), 0.0)
        val stateBudget = options.maxSearchStates.coerceAtMost(MAX_SEARCH_STATES)
        if (stateBudget <= 0) return null
        val stateCount = graph.nodes.size * Direction.entries.size
        val distances = DoubleArray(stateCount) { Double.POSITIVE_INFINITY }
        val parents = IntArray(stateCount) { -1 }
        val startState = startNode * Direction.entries.size + Direction.START.ordinal
        distances[startState] = 0.0
        val queue = PriorityQueue<QueueEntry>(64) { first, second ->
            val byF = first.estimated.compareTo(second.estimated)
            if (byF != 0) return@PriorityQueue byF
            val firstTie = if (options.tieBreakVariant.mod(2) == 0) first.state else -first.state
            val secondTie = if (options.tieBreakVariant.mod(2) == 0) second.state else -second.state
            val byTie = firstTie.compareTo(secondTie)
            if (byTie != 0) byTie else first.sequence.compareTo(second.sequence)
        }
        var sequence = 0
        queue.add(QueueEntry(startState, 0.0, heuristic(graph.nodes[startNode].point, graph.nodes[endNode].point), sequence++))
        var expanded = 0

        while (queue.isNotEmpty()) {
            val entry = queue.poll()
            if (entry.cost != distances[entry.state]) continue
            if (expanded >= stateBudget) return null
            expanded++
            val nodeIndex = entry.state / Direction.entries.size
            val incoming = Direction.entries[entry.state % Direction.entries.size]
            if (nodeIndex == endNode) {
                val path = mutableListOf(nodeIndex)
                var parent = parents[entry.state]
                while (parent != -1) {
                    path.add(parent / Direction.entries.size)
                    parent = parents[parent]
                }
                path.reverse()
                return SearchPath(path, entry.cost)
            }
            val node = graph.nodes[nodeIndex]
            for (edge in node.edges) {
                val target = graph.nodes[edge.to]
                val length = distance(node.point, target.point)
                if (!length.isFinite()) continue
                val turn = if (incoming != Direction.START && incoming != edge.direction) options.bendPenalty else 0.0
                val nextCost = entry.cost + length + turn
                if (!nextCost.isFinite()) continue
                val nextState = edge.to * Direction.entries.size + edge.direction.ordinal
                if (nextCost >= distances[nextState]) continue
                distances[nextState] = nextCost
                parents[nextState] = entry.state
                val estimate = nextCost + heuristic(target.point, graph.nodes[endNode].point)
                if (!estimate.isFinite()) continue
                queue.add(QueueEntry(nextState, nextCost, estimate, sequence++))
            }
        }
        return null
    }

    private fun escapeCandidates(
        component: CircuitComponent,
        terminalIndex: Int,
        obstacles: List<Obstacle>,
        clearance: Double,
    ): List<Escape> {
        val anchorPair = CircuitGeometry.terminalPosition(component, terminalIndex)
        val anchor = CircuitPoint(anchorPair.first, anchorPair.second)
        val port = CircuitGeometry.escapePort(component, terminalIndex, clearance)
        if (!WireRouting.isFinite(anchor) || !WireRouting.isFinite(port)) return emptyList()
        val raw = listOf(
            listOf(anchor, CircuitPoint(port.x, anchor.y), port),
            listOf(anchor, CircuitPoint(anchor.x, port.y), port),
        )
        return raw.map { simplify(it) }.distinct().filter { escape ->
            val owner = obstacles.firstOrNull { it.componentId == component.id } ?: return@filter false
            escape.zipWithNext().all { (start, end) ->
                val segment = Segment(start, end)
                obstacles.all { obstacle ->
                    obstacle.componentId == owner.componentId || segment.interiorPortion(obstacle) == null
                }
            }
        }.map { Escape(it, port) }
    }

    private fun segmentIsClear(
        start: CircuitPoint,
        end: CircuitPoint,
        obstacles: List<Obstacle>,
        envelope: Bounds?,
    ): Boolean {
        if (envelope != null && (!envelope.contains(start) || !envelope.contains(end))) return false
        return obstacles.all { Segment(start, end).interiorPortion(it) == null }
    }

    private fun mergeOverlapping(source: List<Obstacle>): List<Obstacle> {
        if (source.size < 2) return source
        val merged = source.sortedWith(
            compareBy<Obstacle> { it.left }.thenBy { it.top }.thenBy { it.right }.thenBy { it.bottom },
        ).toMutableList()
        var changed = true
        while (changed) {
            changed = false
            outer@ for (first in merged.indices) {
                for (second in merged.lastIndex downTo first + 1) {
                    val a = merged[first]
                    val b = merged[second]
                    if (!a.overlapsInterior(b)) continue
                    merged[first] = Obstacle(
                        componentId = null,
                        left = min(a.left, b.left),
                        top = min(a.top, b.top),
                        right = max(a.right, b.right),
                        bottom = max(a.bottom, b.bottom),
                    )
                    merged.removeAt(second)
                    changed = true
                    break@outer
                }
            }
        }
        return merged
    }

    private fun envelopeOf(points: List<CircuitPoint>, margin: Double): Bounds {
        var left = Double.POSITIVE_INFINITY
        var top = Double.POSITIVE_INFINITY
        var right = Double.NEGATIVE_INFINITY
        var bottom = Double.NEGATIVE_INFINITY
        for (point in points) {
            left = min(left, point.x)
            top = min(top, point.y)
            right = max(right, point.x)
            bottom = max(bottom, point.y)
        }
        return Bounds(left - margin, top - margin, right + margin, bottom + margin)
    }

    private fun simplify(points: List<CircuitPoint>): List<CircuitPoint> {
        if (points.isEmpty()) return emptyList()
        val distinct = mutableListOf(points.first())
        for (point in points.drop(1)) if (point != distinct.last()) distinct.add(point)
        if (distinct.size < 3) return distinct
        val result = mutableListOf(distinct.first())
        for (point in distinct.drop(1)) {
            while (result.size >= 2) {
                val before = result[result.size - 2]
                val current = result.last()
                val horizontal = before.y == current.y && current.y == point.y
                val vertical = before.x == current.x && current.x == point.x
                if (horizontal || vertical) result.removeAt(result.lastIndex) else break
            }
            result.add(point)
        }
        return result
    }

    private fun pathCost(points: List<CircuitPoint>, bendPenalty: Double): Double {
        var cost = 0.0
        var previous: Direction? = null
        for ((start, end) in points.zipWithNext()) {
            cost += distance(start, end)
            val direction = when {
                start.y == end.y -> Direction.HORIZONTAL
                start.x == end.x -> Direction.VERTICAL
                else -> return Double.POSITIVE_INFINITY
            }
            if (previous != null && previous != direction) cost += bendPenalty
            previous = direction
        }
        return cost
    }

    private fun distance(first: CircuitPoint, second: CircuitPoint): Double =
        hypot(second.x - first.x, second.y - first.y)

    private fun heuristic(start: CircuitPoint, end: CircuitPoint): Double =
        abs(end.x - start.x) + abs(end.y - start.y)

    private fun clearanceSequence(options: Options): List<Double> {
        val requested = options.clearance
        if (!options.allowClearanceFallback || requested <= 0.0) return listOf(requested)
        return listOf(
            requested,
            requested / 2.0,
            requested / 4.0,
            requested / 8.0,
            0.0,
        ).distinct()
    }

    private fun Options.isUsable(): Boolean =
        clearance.isFinite() && clearance >= 0.0 &&
            bendPenalty.isFinite() && bendPenalty >= 0.0 &&
            endpointEnvelopeMargin.isFinite() && endpointEnvelopeMargin >= 0.0 &&
            maxGraphNodes >= 0 && maxSearchStates >= 0

    private data class Obstacle(
        val componentId: String?,
        val left: Double,
        val top: Double,
        val right: Double,
        val bottom: Double,
    ) {
        fun isFinite(): Boolean = left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()

        fun containsInterior(point: CircuitPoint): Boolean =
            point.x > left + EPSILON && point.x < right - EPSILON &&
                point.y > top + EPSILON && point.y < bottom - EPSILON

        fun intersects(bounds: Bounds): Boolean =
            left <= bounds.right + EPSILON && right >= bounds.left - EPSILON &&
                top <= bounds.bottom + EPSILON && bottom >= bounds.top - EPSILON

        fun overlapsInterior(other: Obstacle): Boolean =
            left < other.right - EPSILON && right > other.left + EPSILON &&
                top < other.bottom - EPSILON && bottom > other.top + EPSILON
    }

    private data class Bounds(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        fun contains(point: CircuitPoint): Boolean =
            point.x in left..right && point.y in top..bottom
    }

    private data class Segment(val start: CircuitPoint, val end: CircuitPoint) {
        /** The closed chord portion strictly inside a rectangle, if non-empty. */
        fun interiorPortion(obstacle: Obstacle): Segment? {
            val dx = end.x - start.x
            val dy = end.y - start.y
            // Rotated terminals can differ by ~1e-14 in one axis. Such a
            // channel is effectively a point/zero-length segment and must not
            // be misclassified as a diagonal (and therefore blocked).
            if (abs(dx) <= EPSILON && abs(dy) <= EPSILON) return null
            if (abs(dy) <= EPSILON && abs(dx) > EPSILON) {
                val y = start.y
                if (y <= obstacle.top + EPSILON || y >= obstacle.bottom - EPSILON) return null
                val first = max(min(start.x, end.x), obstacle.left)
                val second = min(max(start.x, end.x), obstacle.right)
                if (second <= first + EPSILON) return null
                return Segment(CircuitPoint(first, y), CircuitPoint(second, y))
            }
            if (abs(dx) <= EPSILON && abs(dy) > EPSILON) {
                val x = start.x
                if (x <= obstacle.left + EPSILON || x >= obstacle.right - EPSILON) return null
                val first = max(min(start.y, end.y), obstacle.top)
                val second = min(max(start.y, end.y), obstacle.bottom)
                if (second <= first + EPSILON) return null
                return Segment(CircuitPoint(x, first), CircuitPoint(x, second))
            }
            // Router segments are orthogonal. Reject a diagonal rather than
            // guessing whether a small part of it is safe.
            return if (start == end) null else this
        }

        fun covers(other: Segment): Boolean {
            val horizontal = abs(start.y - end.y) <= EPSILON && abs(other.start.y - other.end.y) <= EPSILON
            val vertical = abs(start.x - end.x) <= EPSILON && abs(other.start.x - other.end.x) <= EPSILON
            if (horizontal && abs(start.y - other.start.y) <= EPSILON) {
                return min(start.x, end.x) <= min(other.start.x, other.end.x) + EPSILON &&
                    max(start.x, end.x) >= max(other.start.x, other.end.x) - EPSILON
            }
            if (vertical && abs(start.x - other.start.x) <= EPSILON) {
                return min(start.y, end.y) <= min(other.start.y, other.end.y) + EPSILON &&
                    max(start.y, end.y) >= max(other.start.y, other.end.y) - EPSILON
            }
            return false
        }
    }

    private data class Escape(val points: List<CircuitPoint>, val port: CircuitPoint)
    private data class Node(val index: Int, val point: CircuitPoint, val edges: MutableList<Edge> = mutableListOf())
    private data class Edge(val to: Int, val direction: Direction)
    private data class Graph(val nodes: List<Node>, val index: Map<CircuitPoint, Int>)
    private data class SearchPath(val nodeIndices: List<Int>, val cost: Double)
    private data class CandidateRoute(val points: List<CircuitPoint>, val cost: Double)
    private data class QueueEntry(val state: Int, val cost: Double, val estimated: Double, val sequence: Int)

    private enum class Direction { START, HORIZONTAL, VERTICAL }

    private fun CandidateRoute.compareTo(other: CandidateRoute, variant: Int): Int {
        val byCost = cost.compareTo(other.cost)
        if (byCost != 0) return byCost
        val bySize = points.size.compareTo(other.points.size)
        if (bySize != 0) return bySize
        for (index in points.indices) {
            val byX = points[index].x.compareTo(other.points[index].x)
            if (byX != 0) return if (variant.mod(2) == 0) byX else -byX
            val byY = points[index].y.compareTo(other.points[index].y)
            if (byY != 0) return if (variant.mod(2) == 0) byY else -byY
        }
        return 0
    }
}

/** Descriptive alias for callers that do not nest option construction. */
typealias OrthogonalRouteOptions = OrthogonalWireRouter.Options
