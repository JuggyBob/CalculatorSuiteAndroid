package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.Composable
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.electrical.CalculatorResult
import com.calcsuite.engine.electrical.CircuitExplanation
import com.calcsuite.engine.electrical.ExplanationStep
import com.calcsuite.engine.electrical.FormulaVariable
import com.calcsuite.ui.i18n.ExplanationFallback
import com.calcsuite.ui.i18n.localizedTextWithTokens

/**
 * Electrical's additive localisation layer for its explanation stream. The
 * engines and every canonical English field stay byte-identical:
 * this file only carries stable resource keys plus already-formatted arguments,
 * and a Compose resolver turns them into the current locale. A missing key, a
 * bad argument count or a `null` slot always falls back to the English field.
 *
 * No Android `Context` and no resource id appear in the carriers, so the
 * mapping rules can be exercised by the JVM tests.
 */

/** One localised value of an explanation step. */
data class ElectricalStepL10n(
    val title: LocalizedText? = null,
    val result: LocalizedText? = null,
    val note: LocalizedText? = null,
    /** Formula prose (as opposed to pure notation), when the engine has any. */
    val formula: LocalizedText? = null,
    /** A substitution line whose only prose is a conjunction; values stay literal. */
    val substitution: LocalizedText? = null,
)

/**
 * Ordered localisation for one electrical explanation. Lists are positional:
 * item *i* localises item *i* of the English list, a `null` slot keeps the
 * English item, and extra slots are ignored (see [ExplanationFallback]).
 */
data class ElectricalSectionsL10n(
    val key: String,
    val title: LocalizedText? = null,
    val meaning: LocalizedText? = null,
    val variables: List<LocalizedText?> = emptyList(),
    val steps: List<ElectricalStepL10n?> = emptyList(),
    val why: LocalizedText? = null,
    val checkTitle: LocalizedText? = null,
    val checks: List<ElectricalStepL10n?> = emptyList(),
    val rows: List<LocalizedText?> = emptyList(),
)

/** The resolved text behind one explanation stack. */
data class ElectricalSectionsText(
    val meaning: String,
    val variables: List<FormulaVariable>,
    val steps: List<ExplanationStep>,
    val why: String,
    val checkTitle: String,
    val checks: List<ExplanationStep>,
)

/** Stable key builder; [field] is `<tool>_<field>[_<n>]`. */
internal fun el(field: String, vararg args: Any): LocalizedText =
    LocalizedText("explain_electrical_$field", args.toList())

private val NUMBER = Regex("""[-+]?\d+(?:\.\d+)?(?:[Ee][-+]?\d+)?""")

/** The numbers of an engine sentence, used as positional arguments. */
private fun nums(text: String): List<String> = NUMBER.findAll(text).map { it.value }.toList()

/** The prose of an engine sentence after a fixed prefix. */
private fun after(text: String, prefix: String): String =
    if (text.startsWith(prefix)) text.removePrefix(prefix).trim() else text.trim()

/** A component label embedded in an engine sentence. */
private fun labelAfter(text: String, marker: String): String =
    if (text.contains(marker)) text.substringAfter(marker).trim() else text.trim()

/**
 * A substitution line such as `= 4 + 8 V and 12 V`. The two operands and their
 * units are already formatted by the engine; only the conjunction is a token.
 */
private fun andSubstitution(text: String): LocalizedText? {
    if (!text.contains(" and ")) return null
    return el(
        "common_and_substitution",
        text.substringBefore(" and "),
        "and",
        text.substringAfter(" and "),
    )
}

private val VARIABLE_COUNTS = mapOf(
    "series" to 3,
    "parallel" to 3,
    "mixed" to 3,
    "divider" to 4,
    "current" to 4,
    "network" to 2,
    "convert" to 2,
    "colour" to 2,
    "colour_write" to 1,
    "capacitor" to 3,
    "timeconstant_rc" to 3,
    "timeconstant_rl" to 3,
    "ac" to 5,
    "circuit" to 3,
)

object ElectricalExplanationL10n {

    /** Which canonical calculator entry produced this result. */
    fun toolFor(result: CalculatorResult): String? = when (result.title) {
        "Resistors in series" -> "series"
        "Resistors in parallel" -> "parallel"
        "A series part and a parallel part" -> "mixed"
        "Voltage divider" -> "divider"
        "Current divider" -> "current"
        "A series and parallel network" -> "network"
        "Unit conversion" -> "convert"
        "Resistor colour code" ->
            if (result.rows.any { it.first == "Tolerance" }) "colour" else "colour_write"
        "A capacitor" -> "capacitor"
        "An RC circuit" -> "timeconstant_rc"
        "An RL circuit" -> "timeconstant_rl"
        "An alternating circuit" -> "ac"
        else -> null
    }

    /** The carrier for one calculator result. Unknown results keep all English. */
    fun forCalculator(result: CalculatorResult): ElectricalSectionsL10n {
        val tool = toolFor(result) ?: return ElectricalSectionsL10n("elec.calculator.unknown")
        return ElectricalSectionsL10n(
            key = "elec.calculator.$tool",
            title = el("${tool}_title"),
            variables = variables(tool, result.variables),
            steps = steps(tool, result.steps),
            why = if (tool == "mixed") {
                val seriesLabel = result.why
                    .substringAfter("goes through ")
                    .substringBefore(" and then splits")
                el("${tool}_why", seriesLabel)
            } else {
                el("${tool}_why")
            },
            checkTitle = el("common_check_title"),
            checks = checks(tool, result.checks),
            rows = rows(tool, result.rows.map { it.first }),
        )
    }

    /** The carrier for the solved circuit. */
    fun forCircuit(explanation: CircuitExplanation): ElectricalSectionsL10n {
        val nodal = explanation.why.startsWith("This circuit has branches")
        return ElectricalSectionsL10n(
            key = "elec.circuit.explanation",
            meaning = if (explanation.meaning.startsWith("The source sees")) {
                el("circuit_meaning", *nums(explanation.meaning).toTypedArray())
            } else {
                el("circuit_meaning_multi", *nums(explanation.meaning).toTypedArray())
            },
            variables = variables("circuit", explanation.variables),
            steps = steps("circuit", explanation.steps),
            why = el("circuit_why_" + if (nodal) "nodal" else "reduced"),
            checkTitle = el("common_check_title"),
            checks = checks("circuit", explanation.checks),
        )
    }

    // ------------------------------------------------------------ variables

    private fun variables(tool: String, values: List<FormulaVariable>): List<LocalizedText?> =
        values.indices.map { i ->
            if (i < (VARIABLE_COUNTS[tool] ?: 0)) el("${tool}_var_$i") else null
        }

    // ----------------------------------------------------------------- rows

    private fun rows(tool: String, labels: List<String>): List<LocalizedText?> =
        labels.map { label -> row(tool, label) }

    private fun row(tool: String, label: String): LocalizedText? {
        fun f(field: String, vararg args: Any) = el("${tool}_$field", *args)
        fun common(field: String, vararg args: Any) = el("common_$field", *args)
        return when (tool) {
            "series" -> when {
                label == "Total resistance" -> f("row_total_resistance")
                label == "Current" -> f("row_current")
                label.startsWith("Drop across ") -> f("row_drop", labelAfter(label, "Drop across "))
                label.startsWith("Power in ") -> f("row_power", labelAfter(label, "Power in "))
                label == "Total power" -> f("row_total_power")
                else -> null
            }
            "parallel" -> when {
                label == "Combined resistance" -> f("row_combined")
                label == "Total current" -> f("row_current")
                label.startsWith("Current in ") -> f("row_branch_current", labelAfter(label, "Current in "))
                label.startsWith("Power in ") -> f("row_power", labelAfter(label, "Power in "))
                label == "Total power" -> f("row_total_power")
                else -> null
            }
            "mixed" -> when {
                label == "Parallel part" -> f("row_parallel")
                label == "Total resistance" -> f("row_total_resistance")
                label == "Total current" -> f("row_total_current")
                label.startsWith("Drop across ") -> f("row_drop", labelAfter(label, "Drop across "))
                label == "Voltage across the parallel part" -> f("row_parallel_voltage")
                label.startsWith("Current in ") -> f("row_branch_current", labelAfter(label, "Current in "))
                label == "Total power" -> f("row_total_power")
                else -> null
            }
            "divider" -> when (label) {
                "Current" -> f("row_current")
                "Drop across the first resistor" -> f("row_first_drop")
                "Total resistance" -> f("row_total_resistance")
                else -> null
            }
            "current" -> when (label) {
                "Current in the first branch" -> f("row_first")
                "Current in the second branch" -> f("row_second")
                "Combined resistance" -> f("row_combined")
                else -> null
            }
            "network" -> when (label) {
                "Total resistance" -> f("row_total_resistance")
                "Current" -> f("row_current")
                "Total power" -> f("row_total_power")
                "Parts" -> f("row_parts")
                else -> null
            }
            "convert" -> when (label) {
                "As given" -> f("row_given")
                "In the base unit" -> f("row_base")
                "In the new prefix" -> f("row_prefix")
                else -> null
            }
            "colour" -> when (label) {
                "Bands" -> f("row_bands")
                "Value" -> f("row_value")
                "Tolerance" -> f("row_tolerance")
                "Range" -> f("row_range")
                else -> null
            }
            "colour_write" -> when (label) {
                "Bands" -> el("colour_row_bands")
                "Value" -> el("colour_row_value")
                "Closest standard value" -> f("row_closest")
                else -> null
            }
            "capacitor" -> when (label) {
                "Charge" -> f("row_charge")
                "Energy" -> f("row_energy")
                "Time constant" -> f("row_time_constant")
                "One time constant" -> f("row_one_tau")
                "Five time constants" -> f("row_five_tau")
                else -> null
            }
            "timeconstant_rc", "timeconstant_rl" -> when (label) {
                "Time constant" -> f("row_tau")
                "After 1 τ" -> f("row_one")
                "After 5 τ" -> f("row_five")
                else -> null
            }
            "ac" -> when (label) {
                "Angular frequency" -> f("row_angular")
                "Inductive reactance" -> f("row_inductive")
                "Capacitive reactance" -> f("row_capacitive")
                "Impedance" -> f("row_impedance")
                "Current" -> f("row_current")
                "Phase" -> f("row_phase")
                "Power factor" -> f("row_power_factor")
                "Real power" -> f("row_real_power")
                "Reactive power" -> f("row_reactive_power")
                "Peak voltage" -> f("row_peak_voltage")
                else -> null
            }
            else -> null
        }
    }

    // ---------------------------------------------------------------- steps

    private fun steps(tool: String, values: List<ExplanationStep>): List<ElectricalStepL10n?> =
        values.mapIndexed { i, step -> step(tool, step, i, values.lastIndex) }

    private fun step(
        tool: String,
        step: ExplanationStep,
        index: Int,
        last: Int,
    ): ElectricalStepL10n? {
        fun f(field: String, vararg args: Any) = el("${tool}_$field", *args)
        fun common(field: String, vararg args: Any) = el("common_$field", *args)
        val title = step.title
        val note = step.note.orEmpty()
        val result = step.result.orEmpty()

        // The sentence-like result of a check is shared by every tool.
        val resultText = when {
            result.startsWith("the difference is ") -> common("check_difference", after(result, "the difference is "))
            else -> null
        }

        return when (tool) {
            "series" -> when {
                title == "The resistances add" -> ElectricalStepL10n(
                    f("step_resistances_add"), note = f("step_resistances_add_note"),
                )
                title == "The current through the circuit" -> ElectricalStepL10n(f("step_current"))
                title.startsWith("The drop across ") -> ElectricalStepL10n(
                    common("step_current_branch", labelAfter(title, "The drop across ")),
                    note = common("step_power_heat_current", note.let { nums(it).firstOrNull() ?: "" }),
                )
                title == "The power the whole circuit takes" -> ElectricalStepL10n(f("step_power"))
                else -> null
            }
            "parallel" -> when {
                title == "The conductances add" -> ElectricalStepL10n(
                    f("step_conductances"), note = f("step_conductances_note"),
                )
                title == "The resistance of the combination" -> ElectricalStepL10n(f("step_combined"))
                title == "The current the source delivers" -> ElectricalStepL10n(common("step_source_current"))
                title.startsWith("The current through ") -> ElectricalStepL10n(
                    common("step_current_branch", labelAfter(title, "The current through ")),
                    note = common("step_power_heat_voltage", note.let { nums(it).firstOrNull() ?: "" }),
                )
                else -> null
            }
            "mixed" -> when {
                title == "The parallel part is reduced first" -> ElectricalStepL10n(
                    f("step_parallel_first"), note = f("step_parallel_first_note"),
                )
                title == "The series part is then added to it" -> ElectricalStepL10n(
                    f("step_series_added"), note = f("step_series_added_note"),
                )
                title == "The current through the series part" -> ElectricalStepL10n(f("step_series_current"))
                title == "The drop across the series part" -> ElectricalStepL10n(
                    f("step_series_drop"), note = f("step_series_drop_note"),
                )
                title == "The voltage across the parallel part" -> ElectricalStepL10n(f("step_parallel_voltage"))
                title.startsWith("The current through ") -> ElectricalStepL10n(
                    common("step_current_branch", labelAfter(title, "The current through ")),
                )
                else -> null
            }
            "divider" -> when (title) {
                "The current through the divider" -> ElectricalStepL10n(f("step_current"))
                "The output voltage, across the second resistor" -> ElectricalStepL10n(f("step_output"))
                else -> null
            }
            "current" -> when (title) {
                "The combined resistance of the two branches" -> ElectricalStepL10n(f("step_combined"))
                "The current through the first branch" -> ElectricalStepL10n(f("step_first"), note = f("step_first_note"))
                "The current through the second branch" -> ElectricalStepL10n(f("step_second"))
                else -> null
            }
            "network" -> when {
                title == "The network as it is built" -> ElectricalStepL10n(f("step_built"))
                title.contains(" are in series") || title.contains(" are in parallel") -> ElectricalStepL10n(
                    f(
                        if (title.contains(" are in series")) "step_reduction_series" else "step_reduction_parallel",
                        title.substringBefore(" are "),
                    ),
                    note = if (index == last) f("step_final") else common("step_used_next"),
                )
                title == "The current the source delivers" -> ElectricalStepL10n(common("step_source_current"))
                else -> null
            }
            "convert" -> when (title) {
                "The value in its base unit" -> ElectricalStepL10n(f("step_base"))
                "The same value in the new prefix" -> ElectricalStepL10n(f("step_new_prefix"))
                else -> null
            }
            "colour" -> when {
                title == "The first two bands give the digits" -> ElectricalStepL10n(f("step_digits"))
                title == "The third band is the multiplier" -> ElectricalStepL10n(
                    f("step_multiplier"),
                    note = f("step_multiplier_note", after(note, "The multiplier band is ").removeSuffix(".")),
                )
                title == "The tolerance band" -> ElectricalStepL10n(
                    f("step_tolerance"),
                    result = f("step_range", *nums(result).toTypedArray()),
                )
                else -> null
            }
            "colour_write" -> when {
                title == "The digits are written out" -> ElectricalStepL10n(
                    f("step_digits"),
                    formula = f("step_digits_formula"),
                    substitution = step.substitution?.let(::andSubstitution),
                )
                title == "The multiplier is written out" -> ElectricalStepL10n(
                    f("step_multiplier"),
                    note = f("step_multiplier_note", after(note, "The multiplier band is ").removeSuffix(".")),
                )
                else -> null
            }
            "capacitor" -> when (title) {
                "The charge the capacitor holds" -> ElectricalStepL10n(f("step_charge"))
                "The energy stored in it" -> ElectricalStepL10n(f("step_energy"), note = f("step_energy_note"))
                "The time it takes to charge" -> ElectricalStepL10n(f("step_charging"), note = f("step_charging_note"))
                else -> null
            }
            "timeconstant_rc", "timeconstant_rl" -> when (title) {
                "The time constant" -> ElectricalStepL10n(f("step_tau"))
                "After one time constant" -> ElectricalStepL10n(
                    f("step_one"), result = common("step_final_voltage_63"),
                )
                "After five time constants" -> ElectricalStepL10n(
                    f("step_five"), result = common("step_final_voltage_99"),
                )
                else -> null
            }
            "ac" -> when (title) {
                "The angular frequency" -> ElectricalStepL10n(f("step_angular"))
                "The inductive reactance" -> ElectricalStepL10n(f("step_inductive"), note = f("step_inductive_note"))
                "The capacitive reactance" -> ElectricalStepL10n(f("step_capacitive"), note = f("step_capacitive_note"))
                "The impedance of the circuit" -> ElectricalStepL10n(f("step_impedance"))
                "The current the circuit takes" -> ElectricalStepL10n(f("step_current"))
                "The phase of the current" -> ElectricalStepL10n(
                    f("step_phase"),
                    note = f(
                        when {
                            note.startsWith("The current lags") -> "step_phase_lags"
                            note.startsWith("The current is in phase") -> "step_phase_in_phase"
                            else -> "step_phase_leads"
                        },
                    ),
                )
                else -> null
            }
            "circuit" -> when {
                title.contains(" are in series") || title.contains(" are in parallel") -> ElectricalStepL10n(
                    f(
                        if (title.contains(" are in series")) "step_reduction_series" else "step_reduction_parallel",
                        title.substringBefore(" are "),
                    ),
                    note = if (note == "This is used in the next step.") common("step_used_next") else null,
                )
                title == "The current the source delivers" -> ElectricalStepL10n(
                    common("step_source_current"),
                    note = f(
                        if (note.startsWith("This current flows through every part")) {
                            "step_current_series_note"
                        } else {
                            "step_current_branches_note"
                        },
                    ),
                )
                title == "The voltages are found by nodal analysis" -> ElectricalStepL10n(
                    f("step_nodal"), result = f("step_nodal_result"), note = f("step_nodal_note"),
                )
                else -> null
            }
            else -> null
        }?.copy(result = resultText ?: nullOrLocalizedResult(tool, title, result))
    }

    /** A step's own prose result (only where the shared check rule does not apply). */
    private fun nullOrLocalizedResult(tool: String, title: String, result: String): LocalizedText? {
        if (tool == "colour" && title == "The tolerance band") {
            return el("colour_step_range", *nums(result).toTypedArray())
        }
        if (tool == "colour_write" && title == "The digits are written out") {
            val colours = result.removePrefix("= ").split(" – ")
            if (colours.size == 2) return el("colour_write_step_digits_result", *colours.toTypedArray())
        }
        if (tool == "timeconstant_rc" || tool == "timeconstant_rl") {
            if (result.startsWith("= 63 %")) return el("common_step_final_voltage_63")
            if (result.startsWith("= 99 %")) return el("common_step_final_voltage_99")
        }
        if (tool == "circuit" && title == "The voltages are found by nodal analysis") {
            return el("circuit_step_nodal_result")
        }
        return null
    }

    // ---------------------------------------------------------------- checks

    private fun checks(tool: String, values: List<ExplanationStep>): List<ElectricalStepL10n?> =
        values.map { check(tool, it) }

    private fun check(tool: String, step: ExplanationStep): ElectricalStepL10n? {
        fun f(field: String, vararg args: Any) = el("${tool}_$field", *args)
        fun common(field: String, vararg args: Any) = el("common_$field", *args)
        val title = step.title
        val note = step.note.orEmpty()
        val result = step.result.orEmpty()
        val resultText = if (result.startsWith("the difference is ")) {
            common("check_difference", after(result, "the difference is "))
        } else if (tool == "network" && result.startsWith("the network has ")) {
            val count = nums(result).firstOrNull()
            val quantity = count?.toIntOrNull()
            if (count != null && quantity != null) {
                // Count-bearing sentence: let the locale pick one/other (and ru's full set).
                LocalizedText(
                    "explain_electrical_network_check_parts_count",
                    listOf(quantity),
                    quantity,
                )
            } else {
                f("check_parts", *(count?.let { arrayOf(it) } ?: emptyArray()))
            }
        } else {
            null
        }
        val titleText = when (tool) {
            "series" -> when {
                title == "The drops add up to the source" -> f("check_drops")
                title == "The powers add up to the power of the source" -> common("check_powers")
                else -> null
            }
            "parallel" -> when {
                title == "The branch currents add up to the total" -> f("check_branches")
                title == "The powers add up to the power of the source" -> common("check_powers")
                else -> null
            }
            "mixed" -> when (title) {
                "The branch currents add up to the current in the series part" -> f("check_branches")
                "The drops add up to the source" -> f("check_drops")
                else -> null
            }
            "divider" -> if (title == "The two drops add up to the input") f("check_drops") else null
            "current" -> if (title == "The branch currents add up to the total") f("check_branches") else null
            "network" -> if (title == "The reductions lead to the answer") f("check_reductions") else null
            "convert" -> if (title == "Going back gives the original value") f("check_back") else null
            "colour" -> if (title == "The value sits inside the tolerance") f("check_tolerance") else null
            "colour_write" ->
                if (title == "Reading the bands back gives the same value") f("check_back") else null
            "capacitor" -> if (title == "The voltage after one time constant") f("check_voltage") else null
            "timeconstant_rc", "timeconstant_rl" ->
                if (title == "The curve is 63 % there after one time constant") f("check_curve") else null
            "ac" -> when (title) {
                "The impedance follows from the resistance and the reactance" -> f("check_impedance")
                "The real power cannot be more than the total" -> f("check_real_power")
                else -> null
            }
            "circuit" -> when (title) {
                "The current balances at every point" -> f("check_current")
                "The power the source supplies is the power the parts take in" -> f("check_power")
                "The voltage drops add up to the source" -> f("check_drops")
                else -> null
            }
            else -> null
        }
        // The series checks carry English prose in step.formula; the parallel
        // current check carries the words "branch" and "total". The symbols
        // (Σ, I, =) stay canonical notation in every locale.
        val formulaText = when (step.formula) {
            "Σ V drops = V of the source" -> el("series_check_drops_formula")
            "Σ P = P of the source" -> el("common_check_powers_formula")
            "Σ I branch = I total" -> el("parallel_check_branches_formula", "branch", "total")
            else -> null
        }
        if (titleText == null && resultText == null && formulaText == null) return null
        val noteText = when {
            tool == "circuit" && note == "This is Kirchhoff's current law, checked on the circuit itself." ->
                f("check_current_note")
            tool == "circuit" && note == "This is Kirchhoff's voltage law around the loop." ->
                f("check_drops_note")
            else -> null
        }
        return ElectricalStepL10n(
            title = titleText,
            result = resultText,
            note = noteText,
            formula = formulaText,
            substitution = step.substitution?.let(::andSubstitution),
        )
    }

    // ------------------------------------------------------------ validator

    /** A validator/solver message, mapped to a stable key with positional args. */
    fun assessmentMessage(message: String): LocalizedText? {
        fun f(field: String, vararg args: Any) = el("validator_$field", *args)
        val count = nums(message).firstOrNull()?.toIntOrNull() ?: 0
        return when {
            message.startsWith("This circuit has more than") && message.contains("parts") ->
                f("parts_limit", count)
            message.startsWith("This circuit has more than") && message.contains("wires") ->
                f("wires_limit", count)
            message == "A wire does not end on a terminal." -> f("wire_broken")
            message.endsWith(" is not joined to anything on one side.") ->
                f("dangling", message.substringBefore(" is not joined"))
            message == "The circuit has no ground." -> f("no_ground")
            message.endsWith(" has no resistance yet.") ->
                f("no_resistance", message.substringBefore(" has no resistance"))
            message.endsWith(" has no voltage yet.") ->
                f("no_voltage", message.substringBefore(" has no voltage"))
            message.endsWith(" has no current yet.") ->
                f("no_current", message.substringBefore(" has no current"))
            message.endsWith(" must be greater than zero.") && message.startsWith("The resistance of ") ->
                f("resistance_positive", after(message.substringAfter("The resistance of "), "").removeSuffix(" must be greater than zero."))
            message == "The circuit needs a ground. Add one so that the voltages have a reference." ->
                f("needs_ground")
            message.endsWith(" must be a positive number.") ->
                f("resistance_number", after(message.substringAfter("The resistance of "), "").removeSuffix(" must be a positive number."))
            message.endsWith(" must be a number.") && message.startsWith("The voltage of ") ->
                f("voltage_number", message.substringAfter("The voltage of ").removeSuffix(" must be a number."))
            message.endsWith(" must be a number.") && message.startsWith("The current of ") ->
                f("current_number", message.substringAfter("The current of ").removeSuffix(" must be a number."))
            message.contains(" is short-circuited:") -> f(
                "short_circuited",
                message.substringBefore(" is short-circuited:"),
                message.substringAfter("cannot hold ").removeSuffix(" V."),
            )
            message == "The circuit has nothing to solve. Add a source and a part to work out." ->
                f("nothing_to_solve")
            message.startsWith("The circuit cannot be solved as it stands.") -> f("unsolvable")
            else -> null
        }
    }

    /** The conditional note of Ohm's law, when a third value was supplied. */
    fun ohmsNote(note: String): LocalizedText? = when {
        note.startsWith("The supplied ") -> {
            val rest = note.removePrefix("The supplied ")
            val supplied = rest.substringBefore(" matched")
            val tail = rest.substringAfter("implied by ")
            val pair = tail.substringBefore(" within the relative tolerance")
            val parts = pair.split(" and ", limit = 2)
            el(
                "ohms_note_match",
                supplied,
                parts.getOrNull(0) ?: "",
                (parts.getOrNull(1) ?: "").removeSuffix("."),
            )
        }
        note.startsWith("All four quantities") -> el("ohms_note_base")
        else -> null
    }

    /** Ohm's law FormulaCard body and its engine-produced prose. */
    fun ohmsExplanation(): LocalizedText = el("ohms_explanation")

    fun ohmsAssumption(index: Int): LocalizedText = el("ohms_assumption_$index")

    /** The explanatory sentence of a circuit example. */
    fun example(id: String, field: String): LocalizedText = el("example_${id}_$field")
}

// ------------------------------------------------------------ Compose layer

/** Resolve every prose field of a legacy explanation for the current locale. */
@Composable
fun localizedElectricalSections(
    meaning: String,
    variables: List<FormulaVariable>,
    steps: List<ExplanationStep>,
    why: String,
    checkTitle: String,
    checks: List<ExplanationStep>,
    l10n: ElectricalSectionsL10n?,
): ElectricalSectionsText {
    if (l10n == null) {
        return ElectricalSectionsText(meaning, variables, steps, why, checkTitle, checks)
    }
    val localizedMeaning = localizedTextWithTokens(l10n.meaning, meaning) ?: meaning

    val resolvedMeanings = variables.indices.map { i ->
        localizedTextWithTokens(l10n.variables.getOrNull(i), null)
    }
    val meanings = ExplanationFallback.mergeResolved(
        variables.map { it.meaning }, resolvedMeanings,
    )
    val localizedVariables = variables.mapIndexed { i, variable ->
        variable.copy(meaning = meanings[i])
    }

    val localizedSteps = steps.mapIndexed { i, step ->
        val slot = l10n.steps.getOrNull(i)
        step.copy(
            title = localizedTextWithTokens(slot?.title, null) ?: step.title,
            result = if (step.result == null) null else localizedTextWithTokens(slot?.result, null) ?: step.result,
            note = if (step.note == null) null else localizedTextWithTokens(slot?.note, null) ?: step.note,
            formula = if (step.formula == null) null else localizedTextWithTokens(slot?.formula, null) ?: step.formula,
            substitution = if (step.substitution == null) {
                null
            } else {
                localizedTextWithTokens(slot?.substitution, null) ?: step.substitution
            },
        )
    }
    val localizedChecks = checks.mapIndexed { i, step ->
        val slot = l10n.checks.getOrNull(i)
        step.copy(
            title = localizedTextWithTokens(slot?.title, null) ?: step.title,
            result = if (step.result == null) null else localizedTextWithTokens(slot?.result, null) ?: step.result,
            note = if (step.note == null) null else localizedTextWithTokens(slot?.note, null) ?: step.note,
            formula = if (step.formula == null) null else localizedTextWithTokens(slot?.formula, null) ?: step.formula,
            substitution = if (step.substitution == null) {
                null
            } else {
                localizedTextWithTokens(slot?.substitution, null) ?: step.substitution
            },
        )
    }
    return ElectricalSectionsText(
        meaning = localizedMeaning,
        variables = localizedVariables,
        steps = localizedSteps,
        why = localizedTextWithTokens(l10n.why, why) ?: why,
        checkTitle = localizedTextWithTokens(l10n.checkTitle, checkTitle) ?: checkTitle,
        checks = localizedChecks,
    )
}

/** Localise the labels of a calculator's value rows; the values stay untouched. */
@Composable
fun localizedElectricalRows(
    rows: List<Pair<String, String>>,
    l10n: ElectricalSectionsL10n?,
): List<Pair<String, String>> = rows.mapIndexed { i, row ->
    val label = if (l10n == null) null else localizedTextWithTokens(l10n.rows.getOrNull(i), null)
    (label ?: row.first) to row.second
}

/** Localise a validator/solver message shown as an explanation note. */
@Composable
fun localizedAssessmentMessage(message: String?): String? {
    if (message == null) return null
    val text = ElectricalExplanationL10n.assessmentMessage(message) ?: return message
    return localizedTextWithTokens(text, null) ?: message
}
