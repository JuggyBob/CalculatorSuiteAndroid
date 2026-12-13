package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.ElectricalUnits
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.SegmentedChoice

/** Catalog-driven property editor. Rotation and deletion live in the selection toolbar. */
@Composable
fun ComponentEditorSheet(
    component: CircuitComponent,
    existingSameKindLabels: List<String>,
    result: ComponentResult?,
    onApply: (CircuitComponent) -> Unit,
    onDismiss: () -> Unit,
) {
    val metadata = remember(component.kind) { ComponentCatalog.metadata(component.kind) }
    var label by remember(component.id) { mutableStateOf(component.label) }
    var switchClosed by remember(component.id) { mutableStateOf(component.switchClosed) }
    var values by remember(component.id) { mutableStateOf(ComponentDraft.from(component).values) }
    val draft = ComponentDraft(label, switchClosed, values)
    val validation = ComponentCatalog.apply(component, draft, existingSameKindLabels)
    val invalidField = (validation as? ComponentDraftResult.Invalid)?.field

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(metadata.info.titleRes)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (field in metadata.fields) {
                    // 16-F18: every invalid field carries its own error.
                    val errorRes = (validation as? ComponentDraftResult.Invalid)
                        ?.errors?.firstOrNull { it.first == field.id }
                        ?.second
                    val error = errorRes?.let { stringResource(it) }
                    when (field.id) {
                        ComponentFieldId.LABEL -> PlainField(
                            label = stringResource(field.labelRes),
                            value = label,
                            onValueChange = { label = it },
                            error = error,
                            monospace = true,
                        )
                        ComponentFieldId.SWITCH -> SegmentedChoice(
                            label = stringResource(field.labelRes),
                            options = listOf(
                                true to stringResource(R.string.tools_electrical_switch_closed),
                                false to stringResource(R.string.tools_electrical_switch_open),
                            ),
                            selected = switchClosed,
                            onSelect = { switchClosed = it },
                        )
                        else -> {
                            val fieldDraft = values[field.id] ?: ComponentFieldDraft()
                            NumberField(
                                label = stringResource(field.labelRes),
                                value = fieldDraft.text,
                                onValueChange = { updated ->
                                    values = values + (field.id to fieldDraft.copy(text = updated))
                                },
                                unit = field.unitSymbol,
                                error = error,
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (prefix in ElectricalUnits.prefixes) {
                                    FilterChip(
                                        selected = fieldDraft.prefixId == prefix.id,
                                        onClick = {
                                            values = values + (field.id to fieldDraft.copy(prefixId = prefix.id))
                                        },
                                        label = { Text(prefix.shortLabel) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (result != null) {
                    Text(
                        stringResource(
                            R.string.tools_electrical_now_values,
                            result.voltage,
                            result.current,
                            result.power,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.tools_electrical_static_dc_scope),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val valid = validation as? ComponentDraftResult.Valid ?: return@TextButton
                    onApply(valid.component)
                },
                enabled = validation is ComponentDraftResult.Valid && invalidField == null,
            ) {
                Text(stringResource(R.string.tools_electrical_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.tools_electrical_cancel))
            }
        },
    )
}
