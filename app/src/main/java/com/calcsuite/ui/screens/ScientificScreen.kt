package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.expr.Functions
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.ScientificText
import com.calcsuite.ui.theme.LocalNumberTextStyle

@Composable
fun ScientificScreen(
    onBack: () -> Unit,
    onCycleAngle: () -> Unit,
    onOpenHistory: () -> Unit,
    onRecord: (String, String) -> Unit,
    // 27-F13: one-shot History expression restore, forwarded to the panel.
    restoreExpression: CalculatorExpressionRestore? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    ToolScaffold(
        title = stringResource(R.string.sci_title),
        subtitle = if (expanded) null else stringResource(R.string.sci_subtitle),
        onBack = onBack,
        // weight() has no effect inside a vertically scrolling Column, so the
        // expanded calculator needs an unbounded (non-scrolling) column.
        scrollable = !expanded,
        actions = {
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (expanded) stringResource(R.string.sci_collapse_cd) else stringResource(R.string.sci_expand_cd),
                )
            }
        },
    ) {
        // The expression display is the shared BasicTextField in CalculatorPanel:
        // its inner text node is end-anchored in a full-width box with the answer's
        // 8.dp inset, so the scientific screen gets the same far-right alignment.
        // 18-20 (documented): this panel's expr/memory/Ans state is its own,
        // separate from the Main calculator's panel; only settings are shared.
        CalculatorPanel(
            scientific = true,
            onCycleAngleMode = onCycleAngle,
            restoreExpression = restoreExpression,
            onRecord = onRecord,
            onOpenHistory = onOpenHistory,
            modifier = if (expanded) Modifier.weight(1f) else Modifier,
        )

        if (!expanded) {
            // The three help legends used to be three sibling ExpandablePanels.
            // One ExplainerCard keeps the same bodies and ScientificText seam but
            // gives them a single divided surface with one section open at a time.
            ExplainerCard(
                entries = listOf(
                    ExplainerEntry(title = stringResource(R.string.sci_keypad_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Functions.KEYPAD.entries.chunked(3).forEach { row ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEach { (name, keyLabel) ->
                                        Text(
                                            "$keyLabel  ($name)",
                                            style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            InfoNote(stringResource(R.string.sci_second_key_note))
                        }
                    },
                    ExplainerEntry(title = stringResource(R.string.sci_typed_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(R.string.sci_typed_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            InfoNote(stringResource(R.string.sci_alias_note))
                            Functions.ALL
                                .filter { it.name in Functions.TYPED_ONLY }
                                .forEach { fn ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            fn.signature,
                                            style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val descriptionRes = ScientificText.description(fn.name)
                                        Text(
                                            if (descriptionRes != null) stringResource(descriptionRes) else fn.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1.2f),
                                        )
                                    }
                                }
                        }
                    },
                    ExplainerEntry(title = stringResource(R.string.sci_operators_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Functions.OPERATORS.forEach { (symbol, usage, meaning) ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        symbol,
                                        style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Column(Modifier.weight(1.6f)) {
                                        val usageRes = ScientificText.operatorUsage(symbol)
                                        Text(
                                            if (usageRes != null) stringResource(usageRes) else usage,
                                            style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        val meaningRes = ScientificText.operatorMeaning(meaning)
                                        Text(
                                            if (meaningRes != null) stringResource(meaningRes) else meaning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            InfoNote(stringResource(R.string.sci_constants_note))
                            InfoNote(stringResource(R.string.sci_power_note))
                            InfoNote(stringResource(R.string.sci_precision_note))
                            InfoNote(stringResource(R.string.sci_exact_note))
                        }
                    },
                ),
                modifier = Modifier.testTag("sci_help_card"),
            )
        }
    }
}
