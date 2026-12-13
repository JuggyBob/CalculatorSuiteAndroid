package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.ok

/**
 * How the circuit stands.
 *
 * The four states are told apart, because they need different things from
 * the user: something to add, something to finish, something to correct, and
 * something that cannot be solved as it stands.
 */
enum class CircuitState {
    /** Nothing has been placed yet. */
    EMPTY,

    /** There is a circuit, but it is not finished. */
    INCOMPLETE,

    /** The circuit cannot be worked out as it is. */
    INVALID,

    /** The circuit is finished and has been solved. */
    SOLVED,
}

/**
 * What is wrong with the circuit, and what to do about it.
 *
 * @param state how the circuit stands.
 * @param message what is wrong, in the words of somebody looking at it.
 * @param suggestion what to do about it.
 * @param componentId the part the problem is in, when there is one.
 * @param solution the answer, when the circuit could be solved.
 */
data class CircuitAssessment(
    val state: CircuitState,
    val message: String? = null,
    val suggestion: String? = null,
    val componentId: String? = null,
    val solution: DcSolution? = null,
    val explanation: CircuitExplanation? = null,
    /** Additive localization carrier; [message] stays the canonical English fallback. */
    val messageL10n: EngineErrorMessage? = null,
) {
    /** True when the circuit can be worked out. */
    val isSolved: Boolean get() = state == CircuitState.SOLVED && solution != null
}

/**
 * Looks at a circuit and says whether it can be worked out.
 *
 * The checks are in the order a person would make them: limits and document
 * integrity, wiring, reference, component values, meter wiring, and finally
 * the DC equations. Open capacitors and voltmeters still need both terminals
 * connected before their voltage can be measured.
 */
object CircuitValidator {

    /** The assessment of a circuit. */
    fun assess(circuit: Circuit): CircuitAssessment {
        // Preserve the established limit messages before doing any topology or
        // route work, however the circuit was made.
        if (circuit.components.size > CircuitCodec.MAX_COMPONENTS) {
            return oversized(
                "This circuit has more than ${CircuitCodec.MAX_COMPONENTS} parts. " +
                    "Break it into smaller circuits.",
                EngineErrorMessage(
                    EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT,
                    listOf(CircuitCodec.MAX_COMPONENTS.toString()),
                ),
            )
        }
        if (circuit.wires.size > CircuitCodec.MAX_WIRES) {
            return oversized(
                "This circuit has more than ${CircuitCodec.MAX_WIRES} wires. " +
                    "Break it into smaller circuits.",
                EngineErrorMessage(
                    EngineErrorKeysElectrical.CIRCUIT_WIRES_LIMIT,
                    listOf(CircuitCodec.MAX_WIRES.toString()),
                ),
            )
        }

        val integrityIssues = CircuitIntegrity.validate(circuit)
        // Missing references and invalid terminal indices are presented by the
        // established broken-wire check below, preserving its INCOMPLETE state
        // and message. All other structural failures are invalid documents.
        val structuralIssue = integrityIssues.firstOrNull {
            it.kind != CircuitIntegrityIssueKind.MISSING_COMPONENT &&
                it.kind != CircuitIntegrityIssueKind.INVALID_TERMINAL_INDEX &&
                it.kind != CircuitIntegrityIssueKind.COMPONENT_LIMIT &&
                it.kind != CircuitIntegrityIssueKind.WIRE_LIMIT
        }
        if (structuralIssue != null) return integrityAssessment(circuit, structuralIssue)

        if (circuit.components.isEmpty()) {
            return CircuitAssessment(
                state = CircuitState.EMPTY,
                message = "The circuit is empty.",
                messageL10n = EngineErrorMessage(EngineErrorKeysElectrical.VALIDATOR_CIRCUIT_EMPTY),
                suggestion = "Put a source and a part on the canvas to begin.",
            )
        }
        val topology = CircuitTopology(circuit)

        // A wire that does not end on a terminal.
        val broken = topology.brokenWires()
        if (broken.isNotEmpty()) {
            return CircuitAssessment(
                state = CircuitState.INCOMPLETE,
                message = "A wire does not end on a terminal.",
                messageL10n = EngineErrorMessage(EngineErrorKeysElectrical.VALIDATOR_WIRE_BROKEN),
                suggestion = "Finish the wire or delete it.",
            )
        }

        // A part with a terminal that joins nothing.
        val dangling = topology.danglingTerminals()
        if (dangling.isNotEmpty()) {
            val first = dangling.first()
            val label = circuit.component(first.componentId)?.label ?: "a part"
            return CircuitAssessment(
                state = CircuitState.INCOMPLETE,
                message = "$label is not joined to anything on one side.",
                messageL10n = EngineErrorMessage(
                    EngineErrorKeysElectrical.VALIDATOR_DANGLING,
                    listOf(label),
                ),
                suggestion = "Wire $label to the rest of the circuit, or delete it.",
                componentId = first.componentId,
            )
        }

        // A ground is needed so that the voltages have a reference.
        if (topology.groundNode == null) {
            return CircuitAssessment(
                state = CircuitState.INCOMPLETE,
                message = "The circuit has no ground.",
                messageL10n = EngineErrorMessage(EngineErrorKeysElectrical.VALIDATOR_NO_GROUND),
                suggestion = "Add a ground, so that the voltages have something to be " +
                    "measured against.",
            )
        }

        // Required values, finite numbers, positivity, and optional ratings use
        // exactly the same mathematical rules as a direct DcSolver call.
        for (component in circuit.components) {
            val issue = CircuitValueValidator.issue(component) ?: continue
            return valueAssessment(issue)
        }

        val badlyWiredMeter = badlyWiredMeter(circuit, topology)
        if (badlyWiredMeter != null) return meterAssessment(badlyWiredMeter)

        // Now the equations themselves.
        return when (val solved = DcSolver.solve(circuit)) {
            is CalcResult.Err -> CircuitAssessment(
                state = CircuitState.INVALID,
                message = solved.error.message,
                // The solver's carrier travels with its English message.
                messageL10n = solved.error.l10n,
                suggestion = suggestionFor(solved.error.kind),
            )
            is CalcResult.Ok -> CircuitAssessment(
                state = CircuitState.SOLVED,
                solution = solved.value,
                explanation = CircuitExplainer.explain(circuit, solved.value, topology),
            )
        }
    }

    /** The established wording for a missing or invalid component value. */
    private fun valueAssessment(issue: CircuitValueIssue): CircuitAssessment {
        val label = issue.label
        val state = if (issue.missing) CircuitState.INCOMPLETE else CircuitState.INVALID
        val message: String
        val key: String
        val suggestion: String
        when (issue.property) {
            CircuitValueProperty.RESISTANCE -> {
                if (issue.missing) {
                    message = "$label has no resistance yet."
                    key = EngineErrorKeysElectrical.VALIDATOR_NO_RESISTANCE
                    suggestion = "Give $label a resistance."
                } else if (!issue.finite) {
                    message = "The resistance of $label must be a positive number."
                    key = EngineErrorKeysElectrical.CIRCUIT_RESISTANCE_NUMBER
                    suggestion = "Use a finite resistance greater than zero."
                } else {
                    message = "The resistance of $label must be greater than zero."
                    key = EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE
                    suggestion = "A part of zero resistance is a wire, not a resistor."
                }
            }
            CircuitValueProperty.VOLTAGE -> {
                if (issue.missing) {
                    message = "$label has no voltage yet."
                    key = EngineErrorKeysElectrical.VALIDATOR_NO_VOLTAGE
                    suggestion = "Give $label a voltage."
                } else {
                    message = "The voltage of $label must be a number."
                    key = EngineErrorKeysElectrical.CIRCUIT_VOLTAGE_NUMBER
                    suggestion = "Use a finite voltage; either sign is allowed."
                }
            }
            CircuitValueProperty.CURRENT -> {
                if (issue.missing) {
                    message = "$label has no current yet."
                    key = EngineErrorKeysElectrical.VALIDATOR_NO_CURRENT
                    suggestion = "Give $label a current."
                } else {
                    message = "The current of $label must be a number."
                    key = EngineErrorKeysElectrical.CIRCUIT_CURRENT_NUMBER
                    suggestion = "Use a finite current; either sign is allowed."
                }
            }
            CircuitValueProperty.CAPACITANCE -> {
                if (issue.missing) {
                    message = "$label has no capacitance yet."
                    key = EngineErrorKeysElectrical.VALIDATOR_NO_CAPACITANCE
                    suggestion = "Give $label a capacitance in farads."
                } else if (!issue.finite) {
                    message = "The capacitance of $label must be a positive number."
                    key = EngineErrorKeysElectrical.CIRCUIT_CAPACITANCE_NUMBER
                    suggestion = "Use a finite capacitance greater than zero."
                } else {
                    message = "The capacitance of $label must be greater than zero."
                    key = EngineErrorKeysElectrical.COMPONENT_CAPACITANCE_POSITIVE
                    suggestion = "A capacitor must have a capacitance greater than zero."
                }
            }
            CircuitValueProperty.INDUCTANCE -> {
                if (issue.missing) {
                    message = "$label has no inductance yet."
                    key = EngineErrorKeysElectrical.VALIDATOR_NO_INDUCTANCE
                    suggestion = "Give $label an inductance in henries."
                } else if (!issue.finite) {
                    message = "The inductance of $label must be a positive number."
                    key = EngineErrorKeysElectrical.CIRCUIT_INDUCTANCE_NUMBER
                    suggestion = "Use a finite inductance greater than zero."
                } else {
                    message = "The inductance of $label must be greater than zero."
                    key = EngineErrorKeysElectrical.COMPONENT_INDUCTANCE_POSITIVE
                    suggestion = "An inductor must have an inductance greater than zero."
                }
            }
            CircuitValueProperty.POWER_RATING -> {
                if (!issue.finite) {
                    message = "The power rating of $label must be a finite number."
                    key = EngineErrorKeysElectrical.COMPONENT_POWER_RATING_FINITE
                    suggestion = "Use a finite power rating, or leave it blank."
                } else {
                    message = "The power rating of $label cannot be negative."
                    key = EngineErrorKeysElectrical.COMPONENT_POWER_RATING_NONNEGATIVE
                    suggestion = "Use a power rating of zero or more, or leave it blank."
                }
            }
        }
        return CircuitAssessment(
            state = state,
            message = message,
            messageL10n = EngineErrorMessage(key, listOf(label)),
            suggestion = suggestion,
            componentId = issue.componentId,
        )
    }

    /** A structural or route failure from the shared integrity pass. */
    private fun integrityAssessment(circuit: Circuit, issue: CircuitIntegrityIssue): CircuitAssessment {
        val componentLabel = issue.componentId?.let { circuit.component(it)?.label } ?: issue.componentId.orEmpty()
        val key: String
        val args: List<Any>
        when (issue.kind) {
            CircuitIntegrityIssueKind.COMPONENT_LIMIT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT
                args = listOf(CircuitCodec.MAX_COMPONENTS.toString())
            }
            CircuitIntegrityIssueKind.WIRE_LIMIT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_WIRES_LIMIT
                args = listOf(CircuitCodec.MAX_WIRES.toString())
            }
            CircuitIntegrityIssueKind.ROUTE_POINT_LIMIT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROUTE_POINT_LIMIT
                args = listOf(WireRouting.MAX_POINTS_PER_WIRE.toString())
            }
            CircuitIntegrityIssueKind.TOTAL_ROUTE_POINT_LIMIT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_TOTAL_ROUTE_POINT_LIMIT
                args = listOf(WireRouting.MAX_TOTAL_ROUTE_POINTS.toString())
            }
            CircuitIntegrityIssueKind.EMPTY_COMPONENT_ID -> {
                key = EngineErrorKeysElectrical.CIRCUIT_COMPONENT_ID_REQUIRED
                args = emptyList()
            }
            CircuitIntegrityIssueKind.EMPTY_WIRE_ID -> {
                key = EngineErrorKeysElectrical.CIRCUIT_WIRE_ID_REQUIRED
                args = emptyList()
            }
            CircuitIntegrityIssueKind.DUPLICATE_ID -> {
                key = EngineErrorKeysElectrical.CIRCUIT_DUPLICATE_ID
                args = listOf(issue.componentId ?: issue.wireId.orEmpty())
            }
            CircuitIntegrityIssueKind.NON_FINITE_X,
            CircuitIntegrityIssueKind.NON_FINITE_Y,
            -> {
                key = EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_POSITION
                args = listOf(
                    componentLabel.ifEmpty { "A component" },
                    if (issue.kind == CircuitIntegrityIssueKind.NON_FINITE_X) "x" else "y",
                )
            }
            CircuitIntegrityIssueKind.NON_FINITE_ROTATION -> {
                key = EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_ROTATION
                args = listOf(componentLabel.ifEmpty { "A component" })
            }
            CircuitIntegrityIssueKind.ROTATION_OUT_OF_RANGE -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROTATION_OUT_OF_RANGE
                args = listOf(componentLabel.ifEmpty { "A component" })
            }
            CircuitIntegrityIssueKind.MISSING_COMPONENT,
            CircuitIntegrityIssueKind.INVALID_TERMINAL_INDEX,
            -> {
                key = EngineErrorKeysElectrical.VALIDATOR_WIRE_BROKEN
                args = emptyList()
            }
            CircuitIntegrityIssueKind.SAME_ENDPOINT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_SAME_ENDPOINT
                args = emptyList()
            }
            CircuitIntegrityIssueKind.ROUTE_TOO_SHORT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROUTE_TOO_SHORT
                args = emptyList()
            }
            CircuitIntegrityIssueKind.ROUTE_TOO_LONG -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROUTE_POINT_LIMIT
                args = listOf(WireRouting.MAX_POINTS_PER_WIRE.toString())
            }
            CircuitIntegrityIssueKind.ROUTE_NON_FINITE -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROUTE_NON_FINITE
                args = listOf((issue.pointIndex ?: 0).toString())
            }
            CircuitIntegrityIssueKind.ROUTE_DUPLICATE_POINT -> {
                key = EngineErrorKeysElectrical.CIRCUIT_ROUTE_DUPLICATE_POINT
                args = emptyList()
            }
            CircuitIntegrityIssueKind.MANUAL_ROUTE_NOT_ORTHOGONAL -> {
                key = EngineErrorKeysElectrical.CIRCUIT_MANUAL_ROUTE_NOT_ORTHOGONAL
                args = emptyList()
            }
        }
        val message = issue.message
        return CircuitAssessment(
            state = CircuitState.INVALID,
            message = message,
            messageL10n = EngineErrorMessage(key, args),
            suggestion = "Check component and wire identities, terminal references, " +
                "finite geometry, and wire route points.",
            componentId = issue.componentId,
        )
    }

    /** The first meter whose wiring cannot measure the intended quantity. */
    private fun badlyWiredMeter(circuit: Circuit, topology: CircuitTopology): CircuitComponent? {
        for (component in circuit.components) {
            when (component.kind) {
                ComponentKind.AMMETER -> {
                    val terminals = component.terminals
                    if (terminals.size != 2) continue
                    val a = topology.nodeOf(terminals[0]) ?: continue
                    val b = topology.nodeOf(terminals[1]) ?: continue
                    if (a == b) continue // The solver reports the singular ideal-short branch.
                    val shunted = circuit.components.any { other ->
                        other.id != component.id && other.terminalCount == 2 &&
                            other.dcBehavior != DcBehavior.OPEN &&
                            other.dcBehavior != DcBehavior.REFERENCE &&
                            joinsSameNodes(other, a, b, topology)
                    }
                    if (shunted) return component
                }
                ComponentKind.VOLTMETER -> {
                    val terminals = component.terminals
                    if (terminals.size != 2) continue
                    val a = topology.nodeOf(terminals[0]) ?: continue
                    val b = topology.nodeOf(terminals[1]) ?: continue
                    if (!hasVoltageMeasurementPath(circuit, topology, component, a, b)) return component
                }
                else -> Unit
            }
        }
        return null
    }

    private fun joinsSameNodes(
        component: CircuitComponent,
        a: Int,
        b: Int,
        topology: CircuitTopology,
    ): Boolean {
        val terminals = component.terminals
        if (terminals.size != 2) return false
        val first = topology.nodeOf(terminals[0]) ?: return false
        val second = topology.nodeOf(terminals[1]) ?: return false
        return (first == a && second == b) || (first == b && second == a)
    }

    /**
     * A voltmeter may sit directly across a component or across a resistive
     * subnetwork. A meter inserted in the only source-containing path is a
     * series open circuit, not a voltage measurement.
     */
    private fun hasVoltageMeasurementPath(
        circuit: Circuit,
        topology: CircuitTopology,
        meter: CircuitComponent,
        start: Int,
        target: Int,
    ): Boolean {
        val directlyAcross = circuit.components.any { other ->
            other.id != meter.id && other.kind != ComponentKind.AMMETER &&
                other.kind != ComponentKind.VOLTMETER &&
                joinsSameNodes(other, start, target, topology)
        }
        if (directlyAcross) return true

        val adjacency = mutableMapOf<Int, MutableList<Pair<Int, Boolean>>>()
        for (component in circuit.components) {
            if (component.id == meter.id || component.terminalCount != 2) continue
            val resistive = component.dcBehavior == DcBehavior.RESISTIVE
            if (!resistive && component.dcBehavior != DcBehavior.IDEAL_SHORT) continue
            val terminals = component.terminals
            val a = topology.nodeOf(terminals[0]) ?: continue
            val b = topology.nodeOf(terminals[1]) ?: continue
            if (a == b) continue
            adjacency.getOrPut(a) { mutableListOf() }.add(b to resistive)
            adjacency.getOrPut(b) { mutableListOf() }.add(a to resistive)
        }
        val queue = ArrayDeque<Pair<Int, Boolean>>()
        val visited = mutableSetOf<Pair<Int, Boolean>>()
        queue.addLast(start to false)
        visited.add(start to false)
        while (queue.isNotEmpty()) {
            val (node, passedResistance) = queue.removeFirst()
            if (node == target && passedResistance) return true
            for ((next, resistive) in adjacency[node].orEmpty()) {
                val state = next to (passedResistance || resistive)
                if (visited.add(state)) queue.addLast(state)
            }
        }
        return false
    }

    private fun meterAssessment(component: CircuitComponent): CircuitAssessment = when (component.kind) {
        ComponentKind.AMMETER -> CircuitAssessment(
            state = CircuitState.INVALID,
            message = "${component.label} is wired in parallel. An ammeter must be connected in series.",
            messageL10n = EngineErrorMessage(
                EngineErrorKeysElectrical.VALIDATOR_AMMETER_SERIES,
                listOf(component.label),
            ),
            suggestion = "Move ${component.label} so all of the branch current passes through it.",
            componentId = component.id,
        )
        ComponentKind.VOLTMETER -> CircuitAssessment(
            state = CircuitState.INVALID,
            message = "${component.label} is not connected in parallel with the voltage to measure.",
            messageL10n = EngineErrorMessage(
                EngineErrorKeysElectrical.VALIDATOR_VOLTMETER_PARALLEL,
                listOf(component.label),
            ),
            suggestion = "Connect ${component.label} across the component or resistive subnetwork.",
            componentId = component.id,
        )
        else -> error("only meters can fail meter wiring")
    }

    /** The answer for a circuit too big to work out. */
    private fun oversized(message: String, carrier: EngineErrorMessage) = CircuitAssessment(
        state = CircuitState.INVALID,
        message = message,
        messageL10n = carrier,
        suggestion = "Break the circuit into smaller circuits.",
    )

    /** What to suggest for a failure. */
    private fun suggestionFor(kind: ErrorKind): String = when (kind) {
        ErrorKind.Insufficient ->
            "The circuit needs more information before it can be worked out."
        ErrorKind.Inconsistent ->
            "Check the sources: two of them may be asking for different voltages at the " +
                "same pair of points."
        ErrorKind.Overflow ->
            "Use component values within a range the solver can represent reliably."
        else ->
            "Check that every part is joined to the ground, and that the values make sense."
    }
}
