package com.calcsuite.engine.electrical

/** The structural problems found in a circuit document. */
enum class CircuitIntegrityIssueKind {
    COMPONENT_LIMIT,
    WIRE_LIMIT,
    ROUTE_POINT_LIMIT,
    TOTAL_ROUTE_POINT_LIMIT,
    EMPTY_COMPONENT_ID,
    EMPTY_WIRE_ID,
    DUPLICATE_ID,
    NON_FINITE_X,
    NON_FINITE_Y,
    NON_FINITE_ROTATION,
    ROTATION_OUT_OF_RANGE,
    MISSING_COMPONENT,
    INVALID_TERMINAL_INDEX,
    SAME_ENDPOINT,
    ROUTE_TOO_SHORT,
    ROUTE_TOO_LONG,
    ROUTE_NON_FINITE,
    ROUTE_DUPLICATE_POINT,
    MANUAL_ROUTE_NOT_ORTHOGONAL,
}

/** One pure structural validation finding. */
data class CircuitIntegrityIssue(
    val kind: CircuitIntegrityIssueKind,
    val message: String,
    val componentId: String? = null,
    val wireId: String? = null,
    val pointIndex: Int? = null,
)

typealias IntegrityIssue = CircuitIntegrityIssue

/**
 * Validates document identity, terminal references, finite geometry, rotation,
 * and route structure. Electrical value validation belongs to Phase 3.
 */
object CircuitIntegrity {
    fun validate(circuit: Circuit): List<CircuitIntegrityIssue> {
        val issues = mutableListOf<CircuitIntegrityIssue>()
        if (circuit.components.size > CircuitCodec.MAX_COMPONENTS) {
            issues.add(
                CircuitIntegrityIssue(
                    CircuitIntegrityIssueKind.COMPONENT_LIMIT,
                    "The circuit has more than ${CircuitCodec.MAX_COMPONENTS} components.",
                ),
            )
        }
        if (circuit.wires.size > CircuitCodec.MAX_WIRES) {
            issues.add(
                CircuitIntegrityIssue(
                    CircuitIntegrityIssueKind.WIRE_LIMIT,
                    "The circuit has more than ${CircuitCodec.MAX_WIRES} wires.",
                ),
            )
        }

        val ids = mutableMapOf<String, String>()
        for (component in circuit.components) {
            if (component.id.isBlank()) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.EMPTY_COMPONENT_ID,
                        "A component has a blank id.",
                        componentId = component.id,
                    ),
                )
            } else if (ids.put(component.id, "component") != null) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.DUPLICATE_ID,
                        "The id ${component.id} is used more than once.",
                        componentId = component.id,
                    ),
                )
            }
            if (!component.x.isFinite()) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.NON_FINITE_X,
                        "${component.label} has a non-finite x coordinate.",
                        componentId = component.id,
                    ),
                )
            }
            if (!component.y.isFinite()) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.NON_FINITE_Y,
                        "${component.label} has a non-finite y coordinate.",
                        componentId = component.id,
                    ),
                )
            }
            if (!component.rotationDegrees.isFinite()) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.NON_FINITE_ROTATION,
                        "${component.label} has a non-finite rotation.",
                        componentId = component.id,
                    ),
                )
            } else if (component.rotationDegrees < 0.0 || component.rotationDegrees >= 360.0) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.ROTATION_OUT_OF_RANGE,
                        "${component.label} has a rotation outside [0, 360).",
                        componentId = component.id,
                    ),
                )
            }
        }

        var totalRoutePoints = 0L
        for (wire in circuit.wires) {
            if (wire.id.isBlank()) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.EMPTY_WIRE_ID,
                        "A wire has a blank id.",
                        wireId = wire.id,
                    ),
                )
            } else if (ids.put(wire.id, "wire") != null) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.DUPLICATE_ID,
                        "The id ${wire.id} is used more than once.",
                        wireId = wire.id,
                    ),
                )
            }

            validateEndpoint(circuit, wire.from, wire, issues)
            validateEndpoint(circuit, wire.to, wire, issues)
            if (wire.from == wire.to) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.SAME_ENDPOINT,
                        "A wire cannot have the same terminal at both ends.",
                        wireId = wire.id,
                    ),
                )
            }

            val route = wire.route ?: continue
            totalRoutePoints += route.points.size.toLong()
            if (totalRoutePoints > WireRouting.MAX_TOTAL_ROUTE_POINTS) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.TOTAL_ROUTE_POINT_LIMIT,
                        "The circuit has more than ${WireRouting.MAX_TOTAL_ROUTE_POINTS} route points.",
                        wireId = wire.id,
                    ),
                )
            }
            if (route.points.size < 2) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.ROUTE_TOO_SHORT,
                        "A wire route needs at least two points.",
                        wireId = wire.id,
                    ),
                )
            }
            if (route.points.size > WireRouting.MAX_POINTS_PER_WIRE) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.ROUTE_TOO_LONG,
                        "A wire route has more than ${WireRouting.MAX_POINTS_PER_WIRE} points.",
                        wireId = wire.id,
                    ),
                )
            }
            route.points.forEachIndexed { index, point ->
                if (!WireRouting.isFinite(point)) {
                    issues.add(
                        CircuitIntegrityIssue(
                            CircuitIntegrityIssueKind.ROUTE_NON_FINITE,
                            "Route point $index is not finite.",
                            wireId = wire.id,
                            pointIndex = index,
                        ),
                    )
                }
            }
            if (route.points.zipWithNext().any { it.first == it.second }) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.ROUTE_DUPLICATE_POINT,
                        "A wire route contains consecutive duplicate points.",
                        wireId = wire.id,
                    ),
                )
            }
            if (route.mode == WireRouteMode.MANUAL && !WireRouting.isOrthogonal(route.points)) {
                issues.add(
                    CircuitIntegrityIssue(
                        CircuitIntegrityIssueKind.MANUAL_ROUTE_NOT_ORTHOGONAL,
                        "A manual wire route must be orthogonal.",
                        wireId = wire.id,
                    ),
                )
            }
        }
        return issues
    }

    fun isValid(circuit: Circuit): Boolean = validate(circuit).isEmpty()

    private fun validateEndpoint(
        circuit: Circuit,
        endpoint: TerminalRef,
        wire: CircuitWire,
        issues: MutableList<CircuitIntegrityIssue>,
    ) {
        val component = circuit.component(endpoint.componentId)
        if (component == null) {
            issues.add(
                CircuitIntegrityIssue(
                    CircuitIntegrityIssueKind.MISSING_COMPONENT,
                    "Wire ${wire.id} references missing component ${endpoint.componentId}.",
                    componentId = endpoint.componentId,
                    wireId = wire.id,
                ),
            )
        } else if (endpoint.index !in 0 until component.terminalCount) {
            issues.add(
                CircuitIntegrityIssue(
                    CircuitIntegrityIssueKind.INVALID_TERMINAL_INDEX,
                    "Wire ${wire.id} references invalid terminal ${endpoint.index} on ${component.id}.",
                    componentId = component.id,
                    wireId = wire.id,
                ),
            )
        }
    }
}
