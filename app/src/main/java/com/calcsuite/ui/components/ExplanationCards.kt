package com.calcsuite.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.ui.i18n.localizedExplanation

/**
 * The explanation of a result, shown as one shared accordion card.
 *
 * The sections are the same for every advanced tool, so a reader learns
 * where to look: the definition and the formula first, then the conditions
 * the method needs, then the working, and finally what the result means and
 * what it does not cover.
 *
 * The old layout stacked one `ExpandablePanel` surface per section. This uses
 * [ExplainerCard] instead: one narrower surface, one hairline divider between
 * the section rows, and one section open at a time. Every part still comes
 * from the calculation that produced the result, so the explanation and the
 * numbers cannot disagree.
 */
@Composable
fun ExplanationCards(
    explanation: Explanation,
    modifier: Modifier = Modifier,
    /** The title of the working card. */
    stepsTitle: String = stringResource(R.string.explain_step_by_step_work_title),
) {
    // Resolve once at the render seam. Engines and providers stay pure and keep
    // their canonical English; every field falls back individually.
    val explanation = localizedExplanation(explanation)
    val entries = buildList {
        if (explanation.definition != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_definition_title)) {
                    Text(
                        explanation.definition,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
        }

        if (explanation.formula != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_formula_title)) {
                    FormulaText(explanation.formula)
                    if (explanation.symbols.isNotEmpty()) {
                        Spacer(Modifier.padding(top = 6.dp))
                        for ((symbol, meaning) in explanation.symbols) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(
                                    symbol,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(140.dp),
                                )
                                Text(
                                    meaning,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
            )
        }

        if (explanation.conditions.isNotEmpty()) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_conditions_title)) {
                    for (condition in explanation.conditions) {
                        Text(
                            "• $condition",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                },
            )
        }

        if (explanation.method != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_method_title)) {
                    Text(
                        explanation.method,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
        }

        if (explanation.steps.isNotEmpty()) {
            add(
                ExplainerEntry(title = stepsTitle) {
                    StepsCard(steps = explanation.steps, title = stringResource(R.string.explain_working_title))
                },
            )
        }

        if (explanation.interpretation != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_interpretation_title)) {
                    Text(
                        explanation.interpretation,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
        }

        if (explanation.verification != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_verification_title)) {
                    Text(
                        explanation.verification,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
        }

        if (explanation.limitations != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_limitations_title)) {
                    InfoNote(explanation.limitations)
                },
            )
        }
    }

    ExplainerCard(entries = entries, modifier = modifier)
}
