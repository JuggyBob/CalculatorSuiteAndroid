package com.calcsuite.ui.tools.convert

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
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.FormulaText
import com.calcsuite.ui.components.InfoNote

/**
 * Converter-local entry point to the one shared explainer accordion.
 *
 * The bodies follow the same reading order and conventions as
 * `ExplanationCards` (notation with an aligned symbol legend, prose, bulleted
 * notes, then limitations) but use converter-specific section labels: the
 * family/engine notes are facts and caveats rather than preconditions, so they
 * get their own "Notes" title. All rows start collapsed, as with every other
 * migrated category. Interactive `ExpandablePanel`s and the formula cards that
 * live inside them are deliberately not folded in here — they are controls,
 * not explanation prose.
 */
@Composable
fun ConvertExplanationCards(
    explanation: Explanation,
    modifier: Modifier = Modifier,
) {
    val entries = buildList {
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

        if (explanation.method != null) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_method_title)) {
                    Text(explanation.method, style = MaterialTheme.typography.bodyMedium)
                },
            )
        }

        if (explanation.conditions.isNotEmpty()) {
            add(
                ExplainerEntry(title = stringResource(R.string.explain_convert_notes_title)) {
                    for (note in explanation.conditions) {
                        Text(
                            "• $note",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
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

    // One accordion implementation: ExplainerCard owns the dividers, the
    // one-open state and the 200 ms chevron animation. Titles are already
    // resolved with stringResource, so no titleL10n keys are passed.
    ExplainerCard(entries = entries, modifier = modifier)
}
