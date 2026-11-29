package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.CalculatorResult
import com.calcsuite.engine.electrical.ExplanationStep
import com.calcsuite.engine.electrical.FormulaVariable
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.FormulaText

/** The five sections an electrical explanation can show, in reading order. */
internal enum class ElectricalSectionKey { RESULT, FORMULA, STEPS, WHY, CHECKS }

/** Pure description of one section; [titleRes] is unused for CHECKS, whose title is engine text. */
internal data class ElectricalSectionSpec(
    val key: ElectricalSectionKey,
    val titleRes: Int,
    val initiallyExpanded: Boolean = false,
)

/**
 * Pure mapping seam: which sections exist, in the order the shared card shows
 * them. The result is always present; the others follow the legacy visibility
 * rules. Keeping this free of Compose lets a JVM test assert that no engine
 * field is dropped by the migration.
 */
internal fun electricalSectionSpecs(
    formula: String,
    steps: List<ExplanationStep>,
    why: String,
    checks: List<ExplanationStep>,
): List<ElectricalSectionSpec> = buildList {
    add(ElectricalSectionSpec(ElectricalSectionKey.RESULT, R.string.explain_result_and_meaning_title))
    if (formula.isNotBlank()) {
        add(
            ElectricalSectionSpec(
                ElectricalSectionKey.FORMULA,
                R.string.explain_formula_and_variables_title,
                // The old formula panel was the one that started open.
                initiallyExpanded = true,
            ),
        )
    }
    if (steps.isNotEmpty()) {
        add(ElectricalSectionSpec(ElectricalSectionKey.STEPS, R.string.explain_step_by_step_calculation_title))
    }
    if (why.isNotBlank()) {
        add(ElectricalSectionSpec(ElectricalSectionKey.WHY, R.string.explain_why_formula_applies_title))
    }
    if (checks.isNotEmpty()) {
        add(ElectricalSectionSpec(ElectricalSectionKey.CHECKS, R.string.explain_verification_title))
    }
}

/**
 * Electrical's explanation rendered with the shared accordion card.
 *
 * The engine fields are unchanged: steps keep all six of their fields and
 * variables keep their value and unit. Only the surface changes — one
 * `ExplainerCard` with dividers instead of a stack of `ExpandablePanel`s.
 * Localisation still goes through [localizedElectricalSections], so every
 * existing `explain_electrical_*` key keeps working unchanged.
 */
@Composable
fun ElectricalExplanationCards(
    value: String,
    meaning: String,
    formula: String,
    variables: List<FormulaVariable>,
    steps: List<ExplanationStep>,
    why: String,
    checkTitle: String,
    checks: List<ExplanationStep>,
    modifier: Modifier = Modifier,
    sectionsL10n: ElectricalSectionsL10n? = null,
) {
    val resolved = localizedElectricalSections(
        meaning = meaning,
        variables = variables,
        steps = steps,
        why = why,
        checkTitle = checkTitle,
        checks = checks,
        l10n = sectionsL10n,
    )
    val specs = electricalSectionSpecs(formula, resolved.steps, resolved.why, resolved.checks)
    val entries = specs.map { spec ->
        when (spec.key) {
            ElectricalSectionKey.RESULT -> ExplainerEntry(
                title = stringResource(spec.titleRes),
                initiallyExpanded = spec.initiallyExpanded,
            ) {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    resolved.meaning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ElectricalSectionKey.FORMULA -> ExplainerEntry(
                title = stringResource(spec.titleRes),
                initiallyExpanded = spec.initiallyExpanded,
            ) {
                FormulaText(formula)
                if (variables.isNotEmpty()) {
                    Text(
                        stringResource(R.string.explain_where_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    for (variable in resolved.variables) {
                        VariableRow(variable)
                    }
                }
            }

            ElectricalSectionKey.STEPS -> ExplainerEntry(
                title = stringResource(spec.titleRes),
                initiallyExpanded = spec.initiallyExpanded,
            ) {
                for (step in resolved.steps) {
                    ExplanationStepBlock(step)
                }
            }

            ElectricalSectionKey.WHY -> ExplainerEntry(
                title = stringResource(spec.titleRes),
                initiallyExpanded = spec.initiallyExpanded,
            ) {
                Text(
                    resolved.why,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ElectricalSectionKey.CHECKS -> ExplainerEntry(
                title = resolved.checkTitle,
                initiallyExpanded = spec.initiallyExpanded,
            ) {
                for (check in resolved.checks) {
                    ExplanationStepBlock(check)
                }
            }
        }
    }
    ExplainerCard(entries = entries, modifier = modifier)
}

/** Convenience overload for an electrical calculator's result. */
@Composable
fun ElectricalExplanationCards(
    result: CalculatorResult,
    meaning: String,
    checkTitle: String,
    modifier: Modifier = Modifier,
    sectionsL10n: ElectricalSectionsL10n? = null,
) {
    ElectricalExplanationCards(
        value = result.headline,
        meaning = meaning,
        formula = result.formula,
        variables = result.variables,
        steps = result.steps,
        why = result.why,
        checkTitle = checkTitle,
        checks = result.checks,
        modifier = modifier,
        sectionsL10n = sectionsL10n,
    )
}

/**
 * One variable of a formula: what it is, the value that was used and the
 * unit it is in. Moved here from the retired `ExplanationSections` renderer so
 * the value/unit columns survive the migration unchanged.
 */
@Composable
private fun VariableRow(variable: FormulaVariable) {
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            stringResource(
                R.string.explain_variable_symbol_meaning,
                variable.symbol,
                variable.meaning,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.explain_used_value, variable.value, variable.unit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One step of a calculation: what is worked out, the formula, the values that
 * go into it, the arithmetic and the answer.
 */
@Composable
private fun ExplanationStepBlock(step: ExplanationStep) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            step.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        step.formula?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp),
            )
        }
        step.substitution?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp),
            )
        }
        step.calculation?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp),
            )
        }
        step.result?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp),
            )
        }
        step.note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp),
            )
        }
    }
}
