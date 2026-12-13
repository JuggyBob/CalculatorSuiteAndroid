package com.calcsuite.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.ai.tool.AiArgumentKind
import com.calcsuite.ai.tool.AiToolRegistry
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.i18n.AiUiText

/**
 * The dialog that lets the user correct what the model read.
 *
 * The arguments of the chosen tool are shown as they are, one field each, so
 * that a wrong reading can be put right before the tool runs again. The
 * values that come back are the ones the engine is given.
 */
@Composable
fun CorrectInputsDialog(
    toolId: String,
    arguments: Map<String, String>,
    // 25-F22: the last run's error and whether a run is in flight, so a
    // failed correction stays in the dialog instead of vanishing with it.
    error: String? = null,
    running: Boolean = false,
    onDismiss: () -> Unit,
    onRun: (Map<String, String>) -> Unit,
) {
    val spec = AiToolRegistry.byId(toolId)
    val names = spec?.arguments?.map { it.name } ?: arguments.keys.toList()
    var values by remember(toolId, arguments) {
        mutableStateOf(names.associateWith { arguments[it].orEmpty() })
    }

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = {
            Text(
                if (spec != null) {
                    AiUiText.toolTitle(spec)
                } else {
                    stringResource(R.string.ai_inputs_title_fallback)
                },
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.ai_inputs_instructions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (argument in spec?.arguments.orEmpty()) {
                    OutlinedTextField(
                        value = values[argument.name].orEmpty(),
                        onValueChange = { values = values + (argument.name to it) },
                        label = { Text(AiUiText.argumentLabel(argument.name)) },
                        // 25-F22: numbers get number keyboards; expressions may
                        // wrap onto more than one line instead of scrolling away.
                        keyboardOptions = KeyboardOptions(
                            keyboardType = when (argument.kind) {
                                AiArgumentKind.NUMBER -> KeyboardType.Decimal
                                AiArgumentKind.INTEGER -> KeyboardType.Number
                                else -> KeyboardType.Text
                            },
                        ),
                        singleLine = argument.kind != AiArgumentKind.EXPRESSION,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { ErrorNotice(it) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onRun(values) },
                enabled = !running,
            ) {
                Text(stringResource(R.string.ai_run_inputs))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) {
                Text(stringResource(R.string.ai_cancel))
            }
        },
    )
}
