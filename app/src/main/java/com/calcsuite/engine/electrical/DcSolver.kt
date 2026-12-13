package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.util.Locale

/**
 * What one component is doing.
 *
 * @param componentId the component this is about.
 * @param voltage the voltage across the component, from the first terminal to
 *   the second.
 * @param current the current through the component, from the first terminal
 *   to the second. A negative value means the current runs the other way.
 * @param power the power the component absorbs, in watts. A negative value
 *   means the component delivers power.
 * @param nodeA the node of the first terminal.
 * @param nodeB the node of the second terminal, when it has one.
 */
data class ComponentResult(
    val componentId: String,
    val voltage: Double,
    val current: Double,
    val power: Double,
    val nodeA: Int?,
    val nodeB: Int?,
)

/**
 * The answer of the DC solver.
 *
 * @param nodeVoltages the voltage of every node, against the ground.
 * @param components what every component is doing.
 * @param sourceCurrents the current each source delivers, in amperes.
 * @param totalSourceCurrent the current the sources deliver together.
 * @param totalPowerSupplied the power the sources deliver together.
 * @param totalPowerDissipated the power the passive parts take in.
 * @param equivalentResistance the resistance the source sees, when there is
 *   exactly one source and the circuit has a well defined answer.
 */
data class DcSolution(
    val nodeVoltages: Map<Int, Double>,
    val components: Map<String, ComponentResult>,
    val sourceCurrents: Map<String, Double>,
    val totalSourceCurrent: Double,
    val totalPowerSupplied: Double,
    val totalPowerDissipated: Double,
    val equivalentResistance: Double?,
    /** The residual of the power balance, which should be zero. */
    val powerBalance: Double,
)

/**
 * The DC solver.
 *
 * The circuit is solved by **modified nodal analysis**: one equation for the
 * current balance at every node, and one equation for the voltage of every
 * ideal voltage source and closed switch. The unknowns are the node voltages
 * and the currents through those branches.
 *
 * Components are stamped by their static DC behavior, not by a list of special
 * cases. Consequently capacitors and voltmeters are open, inductors and
 * ammeters are ideal shorts, and lamps use the same conductance stamp as
 * resistors. A single component-id map owns every constrained branch column.
 *
 * The system is solved by Gaussian elimination with partial pivoting. Missing
 * values, singular systems, and numeric overflow are reported as errors rather
 * than returning NaN or infinity.
 */
object DcSolver {

    /** The largest circuit the solver will take. */
    const val MAX_COMPONENTS = 200

    /**
     * Solves the circuit.
     *
     * The errors say what is wrong with the circuit in the words of somebody
     * who is looking at it for the first time.
     */
    fun solve(circuit: Circuit): CalcResult<DcSolution> {
        if (circuit.components.size > MAX_COMPONENTS) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "This circuit has more than $MAX_COMPONENTS parts. Break it into smaller circuits.",
                EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT,
                MAX_COMPONENTS.toString(),
            )
        }
        if (circuit.wires.size > CircuitCodec.MAX_WIRES) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "This circuit has more than ${CircuitCodec.MAX_WIRES} wires. " +
                    "Break it into smaller circuits.",
                EngineErrorKeysElectrical.CIRCUIT_WIRES_LIMIT,
                CircuitCodec.MAX_WIRES.toString(),
            )
        }

        // A direct solver call is just as safe as a call through the validator.
        val integrityIssue = CircuitIntegrity.validate(circuit).firstOrNull()
        if (integrityIssue != null) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "The circuit structure is invalid: ${integrityIssue.message}",
                EngineErrorKeysElectrical.CIRCUIT_INTEGRITY_INVALID,
                integrityIssue.message,
            )
        }

        for (component in circuit.components) {
            val issue = CircuitValueValidator.issue(component) ?: continue
            return valueError(issue)
        }

        val topology = CircuitTopology(circuit)
        val ground = topology.groundNode
            ?: return errLocalized(
                ErrorKind.Insufficient,
                "The circuit needs a ground. Add one so that the voltages have a reference.",
                EngineErrorKeysElectrical.CIRCUIT_NEEDS_GROUND,
            )

        // A voltage source whose two ends are joined cannot hold a nonzero
        // voltage. Keep the established short-circuit message for this case.
        for (source in circuit.of(ComponentKind.VOLTAGE_SOURCE)) {
            val terminals = source.terminals
            if (terminals.size != 2) continue
            val a = topology.nodeOf(terminals[0]) ?: continue
            val b = topology.nodeOf(terminals[1]) ?: continue
            if (a == b) {
                val value = source.voltage!!.toDouble()
                if (kotlin.math.abs(value) > 1e-12) {
                    return errLocalized(
                        ErrorKind.Inconsistent,
                        "${source.label} is short-circuited: its two ends are joined by a wire, " +
                            "so it cannot hold ${format(value)} V.",
                        EngineErrorKeysElectrical.CIRCUIT_SHORT_CIRCUITED,
                        source.label,
                        format(value),
                    )
                }
            }
        }

        // A zero-volt branch whose ends are already the same node adds a
        // duplicate all-zero constraint. Its current is not unique, so reject
        // it explicitly instead of allowing a singular solve to leak NaN.
        for (component in circuit.components) {
            if (component.dcBehavior != DcBehavior.IDEAL_SHORT) continue
            val terminals = component.terminals
            if (terminals.size != 2) continue
            val a = topology.nodeOf(terminals[0]) ?: continue
            val b = topology.nodeOf(terminals[1]) ?: continue
            if (a == b) {
                return errLocalized(
                    ErrorKind.Inconsistent,
                    "${component.label} has both terminals in the same node, so its " +
                        "ideal-short branch current is undefined.",
                    EngineErrorKeysElectrical.CIRCUIT_IDEAL_SHORT_INCONSISTENT,
                    component.label,
                )
            }
        }

        val nodeCount = topology.nodeCount
        // The ground is node zero and is not an unknown.
        val unknownNodes = (0 until nodeCount).filter { it != ground }
        val nodeIndex = unknownNodes.withIndex().associate { (index, node) -> node to index }
        val constrainedBranches = circuit.components.filter {
            it.dcBehavior == DcBehavior.VOLTAGE_SOURCE || it.dcBehavior == DcBehavior.IDEAL_SHORT
        }
        val branchColumnByComponentId = mutableMapOf<String, Int>()
        constrainedBranches.forEachIndexed { index, component ->
            branchColumnByComponentId[component.id] = unknownNodes.size + index
        }
        val size = unknownNodes.size + constrainedBranches.size
        if (size == 0) {
            return errLocalized(
                ErrorKind.Insufficient,
                "The circuit has nothing to solve. Add a source and a part to work out.",
                EngineErrorKeysElectrical.CIRCUIT_NOTHING_TO_SOLVE,
            )
        }

        // The matrix and the right-hand side.
        val matrix = Array(size) { DoubleArray(size) }
        val right = DoubleArray(size)

        for (component in circuit.components) {
            when (component.dcBehavior) {
                DcBehavior.RESISTIVE -> {
                    val terminals = component.terminals
                    if (terminals.size != 2) continue
                    val a = topology.nodeOf(terminals[0]) ?: continue
                    val b = topology.nodeOf(terminals[1]) ?: continue
                    val conductance = 1.0 / component.resistance!!.toDouble()
                    if (!conductance.isFinite() || conductance <= 0.0) return numericOverflow()
                    addConductance(matrix, nodeIndex, a, b, conductance)
                }
                DcBehavior.CURRENT_SOURCE -> {
                    val terminals = component.terminals
                    if (terminals.size != 2) continue
                    val a = topology.nodeOf(terminals[0]) ?: continue
                    val b = topology.nodeOf(terminals[1]) ?: continue
                    val value = component.current!!.toDouble()
                    // The specified current runs from terminal 0 to terminal 1
                    // inside the source: it leaves a and enters b.
                    if (b != ground) right[nodeIndex.getValue(b)] += value
                    if (a != ground) right[nodeIndex.getValue(a)] -= value
                }
                DcBehavior.VOLTAGE_SOURCE,
                DcBehavior.IDEAL_SHORT,
                -> {
                    val column = branchColumnByComponentId.getValue(component.id)
                    val terminals = component.terminals
                    if (terminals.size != 2) continue
                    val a = topology.nodeOf(terminals[0]) ?: continue
                    val b = topology.nodeOf(terminals[1]) ?: continue
                    if (a != ground) matrix[nodeIndex.getValue(a)][column] += 1.0
                    if (b != ground) matrix[nodeIndex.getValue(b)][column] -= 1.0
                    // Constraint row: v(a) - v(b) = source voltage, or zero for
                    // an ideal short (closed switch, inductor, or ammeter).
                    if (a != ground) matrix[column][nodeIndex.getValue(a)] += 1.0
                    if (b != ground) matrix[column][nodeIndex.getValue(b)] -= 1.0
                    right[column] = if (component.dcBehavior == DcBehavior.VOLTAGE_SOURCE) {
                        component.voltage!!.toDouble()
                    } else {
                        0.0
                    }
                }
                DcBehavior.OPEN,
                DcBehavior.REFERENCE,
                -> Unit
            }
        }

        val solved = solveLinear(matrix, right)
            ?: return errLocalized(
                ErrorKind.Inconsistent,
                "The circuit cannot be solved as it stands. The most usual reasons are " +
                    "that part of it is not joined to the ground, or that two sources " +
                    "fight each other.",
                EngineErrorKeysElectrical.CIRCUIT_UNSOLVABLE,
            )

        // The node voltages.
        val nodeVoltages = mutableMapOf<Int, Double>()
        nodeVoltages[ground] = 0.0
        for ((node, index) in nodeIndex) {
            val value = solved[index]
            if (!value.isFinite()) return numericOverflow()
            nodeVoltages[node] = value
        }

        // Every component gets a finite V/I/P result. Open and reference
        // components carry no current; ideal shorts have no imposed voltage
        // drop and therefore no ideal power dissipation.
        val results = mutableMapOf<String, ComponentResult>()
        for (component in circuit.components) {
            val terminals = component.terminals
            val nodeA = terminals.firstOrNull()?.let { topology.nodeOf(it) }
            val nodeB = terminals.getOrNull(1)?.let { topology.nodeOf(it) }
            val voltageA = nodeA?.let { nodeVoltages[it] } ?: 0.0
            val voltageB = nodeB?.let { nodeVoltages[it] } ?: 0.0
            val voltage = voltageA - voltageB
            val current = when (component.dcBehavior) {
                DcBehavior.RESISTIVE -> voltage / component.resistance!!.toDouble()
                DcBehavior.VOLTAGE_SOURCE,
                DcBehavior.IDEAL_SHORT,
                -> solved[branchColumnByComponentId.getValue(component.id)]
                DcBehavior.CURRENT_SOURCE -> component.current!!.toDouble()
                DcBehavior.OPEN,
                DcBehavior.REFERENCE,
                -> 0.0
            }
            val power = when (component.dcBehavior) {
                DcBehavior.RESISTIVE,
                DcBehavior.VOLTAGE_SOURCE,
                DcBehavior.CURRENT_SOURCE,
                -> voltage * current
                DcBehavior.IDEAL_SHORT,
                DcBehavior.OPEN,
                DcBehavior.REFERENCE,
                -> 0.0
            }
            if (!voltage.isFinite() || !current.isFinite() || !power.isFinite()) {
                return numericOverflow()
            }
            results[component.id] = ComponentResult(
                componentId = component.id,
                voltage = voltage,
                current = current,
                power = power,
                nodeA = nodeA,
                nodeB = nodeB,
            )
        }

        // The sources: the current they deliver is the current that leaves
        // their positive terminal.
        val sourceCurrents = mutableMapOf<String, Double>()
        var totalSourceCurrent = 0.0
        for (source in circuit.components) {
            if (source.dcBehavior != DcBehavior.VOLTAGE_SOURCE &&
                source.dcBehavior != DcBehavior.CURRENT_SOURCE
            ) {
                continue
            }
            val result = results.getValue(source.id)
            val delivered = if (source.dcBehavior == DcBehavior.VOLTAGE_SOURCE) -result.current else result.current
            if (!delivered.isFinite()) return numericOverflow()
            sourceCurrents[source.id] = delivered
            totalSourceCurrent += delivered
            if (!totalSourceCurrent.isFinite()) return numericOverflow()
        }

        var supplied = 0.0
        for (source in circuit.components) {
            if (source.dcBehavior != DcBehavior.VOLTAGE_SOURCE &&
                source.dcBehavior != DcBehavior.CURRENT_SOURCE
            ) {
                continue
            }
            supplied -= results.getValue(source.id).power
            if (!supplied.isFinite()) return numericOverflow()
        }
        var dissipated = 0.0
        for (component in circuit.components) {
            if (component.dcBehavior != DcBehavior.RESISTIVE) continue
            dissipated += results.getValue(component.id).power
            if (!dissipated.isFinite()) return numericOverflow()
        }

        // The equivalent resistance is only the resistance the source sees
        // when there is one voltage source, no current sources, and a nonzero
        // solved source current. An open or source-only circuit has no finite
        // equivalent resistance to report.
        val voltageSources = circuit.of(ComponentKind.VOLTAGE_SOURCE)
        val equivalent = if (voltageSources.size == 1 && circuit.of(ComponentKind.CURRENT_SOURCE).isEmpty()) {
            val voltage = voltageSources.first().voltage!!.toDouble()
            val current = totalSourceCurrent
            if (current != 0.0) voltage / current else null
        } else {
            null
        }
        // A non-finite derived equivalent (e.g. V/I with I = 6e-309 making
        // R_eq = 2e308) must not fail a solve whose voltages, currents and
        // powers are all finite: report the circuit with no equivalent,
        // exactly like the open-circuit case above. Genuinely non-finite
        // V/I/P results are still refused earlier.
        val safeEquivalent = if (equivalent != null && equivalent.isFinite()) equivalent else null
        val powerBalance = supplied - dissipated
        if (!powerBalance.isFinite()) return numericOverflow()

        return ok(
            DcSolution(
                nodeVoltages = nodeVoltages,
                components = results,
                sourceCurrents = sourceCurrents,
                totalSourceCurrent = totalSourceCurrent,
                totalPowerSupplied = supplied,
                totalPowerDissipated = dissipated,
                equivalentResistance = safeEquivalent,
                // The power the sources deliver is the power the parts take
                // in, so the balance is the difference between them and it
                // has to come out at nothing.
                powerBalance = powerBalance,
            ),
        )
    }

    /** The established solver wording for a missing or invalid value. */
    private fun valueError(issue: CircuitValueIssue): CalcResult<DcSolution> {
        val label = issue.label
        val message: String
        val key: String
        when (issue.property) {
            CircuitValueProperty.RESISTANCE -> {
                message = "The resistance of $label must be a positive number."
                key = EngineErrorKeysElectrical.CIRCUIT_RESISTANCE_NUMBER
            }
            CircuitValueProperty.VOLTAGE -> {
                message = "The voltage of $label must be a number."
                key = EngineErrorKeysElectrical.CIRCUIT_VOLTAGE_NUMBER
            }
            CircuitValueProperty.CURRENT -> {
                message = "The current of $label must be a number."
                key = EngineErrorKeysElectrical.CIRCUIT_CURRENT_NUMBER
            }
            CircuitValueProperty.CAPACITANCE -> {
                message = "The capacitance of $label must be a positive number."
                key = EngineErrorKeysElectrical.CIRCUIT_CAPACITANCE_NUMBER
            }
            CircuitValueProperty.INDUCTANCE -> {
                message = "The inductance of $label must be a positive number."
                key = EngineErrorKeysElectrical.CIRCUIT_INDUCTANCE_NUMBER
            }
            CircuitValueProperty.POWER_RATING -> {
                if (!issue.finite) {
                    message = "The power rating of $label must be a finite number."
                    key = EngineErrorKeysElectrical.COMPONENT_POWER_RATING_FINITE
                } else {
                    message = "The power rating of $label cannot be negative."
                    key = EngineErrorKeysElectrical.COMPONENT_POWER_RATING_NONNEGATIVE
                }
            }
        }
        return errLocalized(ErrorKind.InvalidInput, message, key, label)
    }

    private fun numericOverflow(): CalcResult<DcSolution> = errLocalized(
        ErrorKind.Overflow,
        "The circuit values are too large or too small to solve reliably.",
        EngineErrorKeysElectrical.CIRCUIT_NUMERIC_OVERFLOW,
    )

    /** Adds the conductance of a resistor or lamp between two nodes. */
    private fun addConductance(
        matrix: Array<DoubleArray>,
        nodeIndex: Map<Int, Int>,
        a: Int,
        b: Int,
        conductance: Double,
    ) {
        if (a != b) {
            val ia = nodeIndex[a]
            val ib = nodeIndex[b]
            if (ia != null) matrix[ia][ia] += conductance
            if (ib != null) matrix[ib][ib] += conductance
            if (ia != null && ib != null) {
                matrix[ia][ib] -= conductance
                matrix[ib][ia] -= conductance
            }
        }
    }

    /**
     * Solves a linear system by Gaussian elimination with partial pivoting.
     *
     * Returns null when the shape is invalid, the system is singular, or an
     * intermediate value is not finite.
     */
    fun solveLinear(matrix: Array<DoubleArray>, right: DoubleArray): DoubleArray? {
        val n = right.size
        if (matrix.size != n) return null
        if (matrix.any { it.size != n || it.any { value -> !value.isFinite() } }) return null
        if (right.any { !it.isFinite() }) return null
        if (n == 0) return DoubleArray(0)
        val a = Array(n) { matrix[it].copyOf() }
        val b = right.copyOf()
        // Scale each row to a comparable size first. A row of small
        // conductances can otherwise look singular beside a source's
        // constraint row, even when the circuit has a perfectly good answer.
        for (row in 0 until n) {
            var scale = 0.0
            for (value in a[row]) scale = maxOf(scale, kotlin.math.abs(value))
            if (scale > 0.0 && scale.isFinite() && scale != 1.0) {
                for (k in 0 until n) {
                    a[row][k] /= scale
                    if (!a[row][k].isFinite()) return null
                }
                b[row] /= scale
                if (!b[row].isFinite()) return null
            }
        }
        for (column in 0 until n) {
            // The pivot is the largest entry in the column, so that the
            // arithmetic stays as exact as it can.
            var pivotRow = column
            var best = kotlin.math.abs(a[column][column])
            for (row in column + 1 until n) {
                val candidate = kotlin.math.abs(a[row][column])
                if (candidate > best) {
                    best = candidate
                    pivotRow = row
                }
            }
            if (!best.isFinite() || best < 1e-14) return null
            if (pivotRow != column) {
                val swap = a[column]
                a[column] = a[pivotRow]
                a[pivotRow] = swap
                val swapB = b[column]
                b[column] = b[pivotRow]
                b[pivotRow] = swapB
            }
            for (row in column + 1 until n) {
                val factor = a[row][column] / a[column][column]
                if (!factor.isFinite()) return null
                if (factor == 0.0) continue
                for (k in column until n) {
                    a[row][k] -= factor * a[column][k]
                    if (!a[row][k].isFinite()) return null
                }
                b[row] -= factor * b[column]
                if (!b[row].isFinite()) return null
            }
        }
        val solution = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = b[row]
            for (k in row + 1 until n) sum -= a[row][k] * solution[k]
            if (!sum.isFinite()) return null
            solution[row] = sum / a[row][row]
            if (!solution[row].isFinite()) return null
        }
        return solution
    }

    /** A number written for a message. */
    private fun format(value: Double): String =
        if (value == value.toLong().toDouble()) {
            "${value.toLong()}"
        } else {
            "%.4f".format(Locale.ROOT, value)
        }
}

/** The value of a result as a decimal, for the display and the history. */
fun Double.toDecimal(): BigDecimal = BigDecimal.valueOf(this)
