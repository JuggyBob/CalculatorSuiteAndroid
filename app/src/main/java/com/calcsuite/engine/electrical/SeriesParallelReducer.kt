package com.calcsuite.engine.electrical

/**
 * A reduction of a resistor network, in the order it was made.
 *
 * @param kind whether the two parts were in series or in parallel.
 * @param names the labels of the parts that were combined.
 * @param before the resistance of the two parts together, in ohms.
 * @param after the resistance they make, in ohms.
 * @param formula the formula that was used.
 * @param values the resistances of the parts that were combined, in ohms.
 */
data class Reduction(
    val kind: ReductionKind,
    val names: List<String>,
    val before: Double,
    val after: Double,
    val formula: String,
    val values: List<Double> = emptyList(),
)

/** The two ways two parts can be combined. */
enum class ReductionKind(val label: String, val formula: String) {
    SERIES("in series", "R = R₁ + R₂"),
    PARALLEL("in parallel", "1 ÷ R = 1 ÷ R₁ + 1 ÷ R₂"),
}

/**
 * The result of reducing a resistor network.
 *
 * @param steps the reductions, in the order they were made.
 * @param equivalent the resistance the whole network makes, in ohms, when it
 *   could be reduced to one part.
 * @param reduced true when the network was reduced to a single resistance.
 * @param unsupportedReason why series/parallel reduction is inapplicable, or
 *   null when this is a supported resistive network that simply did not reduce.
 */
data class ReductionResult(
    val steps: List<Reduction> = emptyList(),
    val equivalent: Double? = null,
    val reduced: Boolean = false,
    val unsupportedReason: String? = null,
)

/**
 * Reduces a resistor-and-lamp network by the series and parallel rules.
 *
 * The reduction is only done when it is valid: two parts are in series when
 * they meet at a point that joins nothing else, and in parallel when they
 * join the same two points. Current sources, switches, capacitors, inductors,
 * and meters make the network unsupported for this educational reduction, so
 * the explanation can fall back on nodal analysis rather than showing steps
 * that do not apply.
 *
 * A part whose two terminals are wired into the same node (a self-loop)
 * carries no current and is skipped entirely, mirroring the solver's
 * conductance stamp: it takes part in no series/parallel step and no
 * equivalence. A lone remaining part is reported as the reduced equivalent
 * only when it spans the source's two points; a dangling remainder is not
 * an equivalent resistance for anything.
 */
class SeriesParallelReducer(
    private val circuit: Circuit,
    private val topology: CircuitTopology,
) {

    /** One part of the network. */
    private class Edge(
        val id: String,
        val label: String,
        val a: Int,
        val b: Int,
        var resistance: Double,
        val isSource: Boolean = false,
    )

    /** Reduces the network. */
    fun reduce(): ReductionResult {
        val unsupported = circuit.components.firstOrNull {
            it.kind != ComponentKind.RESISTOR &&
                it.kind != ComponentKind.LAMP &&
                it.kind != ComponentKind.VOLTAGE_SOURCE &&
                it.kind != ComponentKind.GROUND
        }
        if (unsupported != null) {
            return ReductionResult(
                unsupportedReason = "${unsupported.label} is not a resistor or lamp, " +
                    "so series/parallel reduction does not apply to this static DC circuit.",
            )
        }

        val edges = mutableListOf<Edge>()
        for (component in circuit.components) {
            val terminals = component.terminals
            val a = terminals.firstOrNull()?.let { topology.nodeOf(it) } ?: continue
            val b = terminals.getOrNull(1)?.let { topology.nodeOf(it) }
            when (component.kind) {
                ComponentKind.RESISTOR,
                ComponentKind.LAMP,
                -> {
                    val value = component.resistance?.toDouble()
                    if (b == null || value == null || !value.isFinite() || value <= 0.0) {
                        return ReductionResult(
                            unsupportedReason = "${component.label} needs a finite resistance " +
                                "greater than zero before it can be reduced.",
                        )
                    }
                    // Self-loop: both terminals in one node, across 0 V.
                    // It carries no current, so it must not join a series
                    // step or a parallel group (mirrors DcSolver).
                    if (a == b) continue
                    edges.add(Edge(component.id, component.label, a, b, value))
                }
                ComponentKind.VOLTAGE_SOURCE -> {
                    if (b == null || a == b) continue
                    // The source is a part of the network as well, so that a
                    // point it joins is never reduced away.
                    edges.add(Edge(component.id, component.label, a, b, Double.MAX_VALUE, true))
                }
                ComponentKind.GROUND -> Unit
                else -> Unit // The supported-kind check above makes this unreachable.
            }
        }
        if (edges.none { !it.isSource }) {
            return ReductionResult(unsupportedReason = "There is no resistive part to reduce.")
        }

        val steps = mutableListOf<Reduction>()
        var changed = true
        while (changed) {
            changed = false
            // Two parts in parallel: the same two points.
            val parallel = edges
                .filterNot { it.isSource }
                .groupBy { if (it.a < it.b) it.a to it.b else it.b to it.a }
                .values
                .firstOrNull { it.size >= 2 }
            if (parallel != null) {
                val first = parallel[0]
                val second = parallel[1]
                // Add the conductances rather than multiplying the resistances:
                // the product of two large ones would overflow to infinity.
                val conductance = 1.0 / first.resistance + 1.0 / second.resistance
                val combined = 1.0 / conductance
                if (!conductance.isFinite() || conductance <= 0.0 ||
                    !combined.isFinite() || combined <= 0.0
                ) {
                    return ReductionResult(
                        steps = steps,
                        unsupportedReason = "The parallel resistance is outside the numeric range.",
                    )
                }
                steps.add(
                    Reduction(
                        kind = ReductionKind.PARALLEL,
                        names = listOf(first.label, second.label),
                        before = combined,
                        after = combined,
                        formula = ReductionKind.PARALLEL.formula,
                        values = listOf(first.resistance, second.resistance),
                    ),
                )
                edges.remove(first)
                edges.remove(second)
                edges.add(
                    Edge(
                        id = first.id + "+" + second.id,
                        label = "${first.label} and ${second.label}",
                        a = first.a,
                        b = first.b,
                        resistance = combined,
                    ),
                )
                changed = true
                continue
            }
            // Two parts in series: a point that joins nothing else.
            val degrees = mutableMapOf<Int, MutableList<Edge>>()
            for (edge in edges) {
                degrees.getOrPut(edge.a) { mutableListOf() }.add(edge)
                if (edge.b != edge.a) {
                    degrees.getOrPut(edge.b) { mutableListOf() }.add(edge)
                }
            }
            val series = degrees.entries.firstOrNull { entry ->
                entry.value.size == 2 && entry.value.none { it.isSource }
            }
            if (series != null) {
                val first = series.value[0]
                val second = series.value[1]
                val combined = first.resistance + second.resistance
                if (!combined.isFinite()) {
                    return ReductionResult(
                        steps = steps,
                        unsupportedReason = "The series resistance is outside the numeric range.",
                    )
                }
                steps.add(
                    Reduction(
                        kind = ReductionKind.SERIES,
                        names = listOf(first.label, second.label),
                        before = combined,
                        after = combined,
                        formula = ReductionKind.SERIES.formula,
                        values = listOf(first.resistance, second.resistance),
                    ),
                )
                edges.remove(first)
                edges.remove(second)
                // Both parts meet at the shared node; the combined part runs
                // between the two *other* ends, not back through that node.
                fun farEnd(edge: Edge): Int = if (edge.a == series.key) edge.b else edge.a
                edges.add(
                    Edge(
                        id = first.id + "+" + second.id,
                        label = "${first.label} and ${second.label}",
                        a = farEnd(first),
                        b = farEnd(second),
                        resistance = combined,
                    ),
                )
                changed = true
            }
        }

        val remaining = edges.filterNot { it.isSource }
        val only = remaining.singleOrNull()
        // A lone remaining part is the network's equivalent only if it lies
        // across the source's own two points. A dangling remainder (its far
        // end a dead end, the source seeing an open circuit) is not reduced
        // to an equivalent, however the steps above came out.
        val sourcePairs = edges.filter { it.isSource }.map { setOf(it.a, it.b) }
        val spansSource = only != null &&
            (sourcePairs.isEmpty() || sourcePairs.any { it == setOf(only.a, only.b) })
        return ReductionResult(
            steps = steps,
            equivalent = if (spansSource) only!!.resistance else null,
            reduced = spansSource,
        )
    }
}
