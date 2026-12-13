package com.calcsuite.ui.tools.electrical

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.data.CircuitPreset
import com.calcsuite.data.PresetError
import com.calcsuite.data.PresetLimits
import com.calcsuite.data.PresetNames
import com.calcsuite.data.PresetNameResult
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import com.calcsuite.engine.electrical.CircuitExamples
import com.calcsuite.engine.electrical.CircuitExplainer
import com.calcsuite.engine.electrical.CircuitEditor as EngineCircuitEditor
import com.calcsuite.engine.electrical.CircuitEditorState as EngineCircuitEditorState
import com.calcsuite.engine.electrical.CircuitState
import com.calcsuite.engine.electrical.CircuitValidator
import com.calcsuite.engine.electrical.DcSolution
import com.calcsuite.ui.LocalApp
import com.calcsuite.ui.components.ActionButton
import com.calcsuite.ui.components.ActionRow
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberBackground
import com.calcsuite.ui.i18n.localizedEngineErrorWithTokens
import com.calcsuite.ui.i18n.localizedText
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ElectricalTab(@StringRes val labelRes: Int) {
    BUILDER(R.string.tools_electrical_tab_builder),
    CALCULATORS(R.string.tools_electrical_tab_calculators),
}

/** Read-only document page plus the full-screen editor overlay host. */
@Composable
fun ElectricalCircuitsScreen(args: ToolArgs) {
    var saved by rememberSaveable(stateSaver = CircuitEditorSaver.saver) {
        mutableStateOf(CircuitEditorSavedState())
    }
    val latest by rememberUpdatedState(saved)
    val current = ElectricalTab.entries.firstOrNull { it.name == saved.selectedTab } ?: ElectricalTab.BUILDER
    val container = LocalApp.current
    val scope = rememberCoroutineScope()
    val controller = remember(args.tool.id) { CircuitDocumentController(container.circuits, args.tool.id) }
    val saveError by controller.error.collectAsState()
    var restored by remember(args.tool.id) { mutableStateOf(false) }
    val handedOver = remember(args.tool.id) {
        args.prefillValues["circuit"]?.let(CircuitCodec::decode)
    }

    // Presets live in their own DataStore key. The controller observes it for
    // the lifetime of this screen and is never a writer of circuit_<toolId>.
    val presetController = remember(args.tool.id) {
        CircuitPresetController(container.circuitPresets, args.tool.id)
    }
    val presets by presetController.presets.collectAsState()
    val presetCorrupt by presetController.corrupt.collectAsState()
    val presetError by presetController.error.collectAsState()
    var presetSheetOpen by remember(args.tool.id) { mutableStateOf(false) }
    var presetDialog by remember(args.tool.id) { mutableStateOf<PresetDialog?>(null) }
    var presetName by remember(args.tool.id) { mutableStateOf("") }
    var presetOpenToken by remember(args.tool.id) { mutableStateOf(0) }

    DisposableEffect(args.tool.id) {
        onDispose { presetController.close() }
    }

    // The sheet is above the page but below the full-screen editor; system
    // back closes it before leaving the tool.
    BackHandler(enabled = presetSheetOpen) { presetSheetOpen = false }

    fun applyPreset(circuit: Circuit) {
        saved = saved.copy(
            editor = EngineCircuitEditor.replaceCircuit(saved.editor, circuit),
            editorOpen = false,
            hasDocument = true,
        )
        presetOpenToken += 1
        presetSheetOpen = false
        presetDialog = null
    }

    fun openPreset(preset: CircuitPreset) {
        val circuit = presetController.decode(preset) ?: return
        val currentCircuit = saved.editor.circuit
        when {
            currentCircuit.isEmpty -> applyPreset(circuit)
            currentCircuit == circuit -> presetSheetOpen = false
            else -> presetDialog = PresetDialog.Replace(preset, circuit)
        }
    }

    LaunchedEffect(args.tool.id) {
        when {
            handedOver != null -> saved = saved.copy(
                editor = EngineCircuitEditor.replaceCircuit(saved.editor, handedOver),
                hasDocument = true,
            )
            !saved.hasDocument -> {
                val raw = container.circuits.circuit(args.tool.id).first()
                val restoredCircuit = controller.restore(raw)
                if (restoredCircuit != null) {
                    saved = saved.copy(editor = saved.editor.copy(circuit = restoredCircuit), hasDocument = true)
                } else {
                    saved = saved.copy(hasDocument = true)
                }
            }
        }
        restored = true
    }

    // Observe committed document revisions only, never viewport or drag frames.
    LaunchedEffect(saved.editor.commitRevision, restored) {
        if (restored) controller.save(saved.editor.circuit, saved.editor.commitRevision)
    }

    // The controller ignores this flush until the document has been restored
    // or edited; otherwise an un-restored default circuit could clear the
    // circuit saved by an earlier session.
    DisposableEffect(args.tool.id) {
        onDispose {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                controller.flush(latest.editor.circuit, latest.editor.commitRevision)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        ToolScaffold(
            title = args.tool.title,
            subtitle = args.tool.description,
            // The localized tool name is longer than the header's one-line
            // budget next to the compact icon actions; wrap it so it is not
            // reduced to "Electrical…". Other tools keep the one-line default.
            titleMaxLines = 2,
            onBack = args.onBack,
            favorite = args.favorite,
            onToggleFavorite = args.onToggleFavorite,
            actions = {
                if (current == ElectricalTab.BUILDER) {
                    val savedCircuits = stringResource(R.string.tools_electrical_presets_cd)
                    IconButton(
                        onClick = { presetSheetOpen = true },
                        modifier = Modifier
                            .testTag("presets_button")
                            .semantics { contentDescription = savedCircuits },
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = savedCircuits)
                    }
                    val editCircuit = stringResource(R.string.tools_electrical_edit_circuit)
                    IconButton(
                        onClick = { saved = saved.copy(editorOpen = true) },
                        modifier = Modifier
                            .testTag("edit_circuit_button")
                            .semantics { contentDescription = editCircuit },
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = editCircuit)
                    }
                }
            },
        ) {
            SegmentedChoice(
                label = stringResource(R.string.tools_electrical_what_to_do_label),
                options = ElectricalTab.entries.map { it.name to stringResource(it.labelRes) },
                selected = current.name,
                onSelect = { selected -> saved = saved.copy(selectedTab = selected) },
            )
            if (current == ElectricalTab.BUILDER) {
                CircuitBuilder(
                    args = args,
                    saved = saved,
                    onSaved = { saved = it },
                    presetOpenToken = presetOpenToken,
                )
            } else {
                ElectricalCalculatorsPanel(args)
            }
        }

        AnimatedVisibility(
            visible = saved.editorOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = tween(280)) +
                slideInVertically(animationSpec = tween(280)) { it / 12 },
            exit = fadeOut(animationSpec = tween(280)) +
                slideOutVertically(animationSpec = tween(280)) { it / 12 },
        ) {
            CircuitEditorScreen(
                state = saved.editor,
                onState = { editor -> saved = saved.copy(editor = editor) },
                onClose = { saved = saved.copy(editorOpen = false) },
                results = rememberBackground(saved.editor.circuit) {
                    CircuitValidator.assess(saved.editor.circuit)
                }?.solution?.components.orEmpty(),
            )
        }

        if (presetSheetOpen && current == ElectricalTab.BUILDER && !saved.editorOpen) {
            CircuitPresetSheet(
                presets = presets,
                corrupt = presetCorrupt,
                onDismiss = { presetSheetOpen = false },
                onSave = {
                    presetName = ""
                    presetDialog = PresetDialog.Save
                },
                onOpen = ::openPreset,
                onRename = { preset ->
                    presetName = preset.name
                    presetDialog = PresetDialog.Rename(preset.id)
                },
                onDelete = { preset -> presetDialog = PresetDialog.Delete(preset.id) },
                onDiscardBackup = { scope.launch { presetController.discardBackup() } },
            )
        }
    }

    val activePresetError = presetError
    if (activePresetError != null) {
        AlertDialog(
            onDismissRequest = presetController::clearError,
            modifier = Modifier.testTag("preset_error_dialog"),
            title = { Text(stringResource(R.string.tools_electrical_presets)) },
            text = {
                Text(
                    when (activePresetError) {
                        PresetError.SIZE -> stringResource(R.string.tools_electrical_preset_size_error)
                        PresetError.COUNT -> stringResource(
                            R.string.tools_electrical_preset_count_error,
                            PresetLimits.MAX_PRESETS,
                        )
                        PresetError.IO -> stringResource(R.string.tools_electrical_preset_io_error)
                        PresetError.DECODE -> stringResource(R.string.tools_electrical_preset_decode_error)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = presetController::clearError) {
                    Text(stringResource(R.string.tools_electrical_close))
                }
            },
        )
    }

    val activeSaveError = saveError
    if (activeSaveError != null) {
        AlertDialog(
            onDismissRequest = controller::clearError,
            title = { Text(stringResource(R.string.tools_electrical_save_error_title)) },
            text = {
                Text(
                    stringResource(
                        when (activeSaveError) {
                            CircuitSaveError.SIZE -> R.string.tools_electrical_save_size_error
                            CircuitSaveError.IO -> R.string.tools_electrical_save_io_error
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = controller::clearError) {
                    Text(stringResource(R.string.tools_electrical_close))
                }
            },
        )
    }

    val dialog = presetDialog
    if (dialog != null) {
        val isRename = dialog is PresetDialog.Rename
        val validation = PresetNames.validate(
            presetName,
            presets,
            args.tool.id,
            excludingId = (dialog as? PresetDialog.Rename)?.id,
        )
        val overwrite = dialog is PresetDialog.Save && validation is PresetNameResult.Duplicate
        val canConfirm = validation is PresetNameResult.Valid || overwrite
        val nameError: String? = when (validation) {
            PresetNameResult.Blank -> stringResource(R.string.tools_electrical_preset_name_blank)
            PresetNameResult.TooLong -> stringResource(
                R.string.tools_electrical_preset_name_too_long,
                PresetLimits.MAX_NAME_LENGTH,
            )
            PresetNameResult.HasControlChar -> stringResource(R.string.tools_electrical_preset_name_control)
            // In the save dialog this is a hint that confirming overwrites.
            PresetNameResult.Duplicate -> stringResource(R.string.tools_electrical_preset_name_duplicate)
            is PresetNameResult.Valid -> null
        }

        when (dialog) {
            is PresetDialog.Save, is PresetDialog.Rename -> AlertDialog(
                onDismissRequest = { presetDialog = null },
                modifier = Modifier.testTag(
                    if (isRename) "preset_rename_dialog" else "preset_save_dialog",
                ),
                title = {
                    Text(
                        stringResource(
                            if (isRename) R.string.tools_electrical_preset_rename_title
                            else R.string.tools_electrical_preset_name_label,
                        ),
                    )
                },
                text = {
                    PlainField(
                        label = stringResource(R.string.tools_electrical_preset_name_label),
                        value = presetName,
                        onValueChange = { presetName = it },
                        placeholder = stringResource(R.string.tools_electrical_preset_name_hint),
                        error = nameError,
                        modifier = Modifier.testTag("preset_name_field"),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val ok = if (dialog is PresetDialog.Rename) {
                                    presetController.rename(dialog.id, presetName)
                                } else {
                                    presetController.save(presetName, saved.editor.circuit)
                                }
                                if (ok) presetDialog = null
                            }
                        },
                        enabled = canConfirm,
                        modifier = Modifier.testTag(
                            if (isRename) "preset_rename_confirm" else "preset_save_confirm",
                        ),
                    ) {
                        Text(
                            stringResource(
                                when {
                                    isRename -> R.string.tools_electrical_preset_rename
                                    overwrite -> R.string.tools_electrical_preset_overwrite
                                    else -> R.string.tools_electrical_preset_save
                                },
                            ),
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { presetDialog = null }) {
                        Text(stringResource(R.string.tools_electrical_close))
                    }
                },
            )

            is PresetDialog.Delete -> AlertDialog(
                onDismissRequest = { presetDialog = null },
                modifier = Modifier.testTag("preset_delete_dialog"),
                title = { Text(stringResource(R.string.tools_electrical_preset_delete_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.tools_electrical_preset_delete_text,
                            presets.firstOrNull { it.id == dialog.id }?.name.orEmpty(),
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                if (presetController.delete(dialog.id)) presetDialog = null
                            }
                        },
                        modifier = Modifier.testTag("preset_delete_confirm"),
                    ) {
                        Text(stringResource(R.string.tools_electrical_preset_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { presetDialog = null }) {
                        Text(stringResource(R.string.tools_electrical_close))
                    }
                },
            )

            is PresetDialog.Replace -> AlertDialog(
                onDismissRequest = { presetDialog = null },
                modifier = Modifier.testTag("preset_replace_dialog"),
                title = { Text(stringResource(R.string.tools_electrical_preset_replace_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.tools_electrical_preset_replace_text,
                            dialog.preset.name,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { applyPreset(dialog.circuit) },
                        modifier = Modifier.testTag("preset_replace_confirm"),
                    ) {
                        Text(stringResource(R.string.tools_electrical_preset_replace_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { presetDialog = null }) {
                        Text(stringResource(R.string.tools_electrical_close))
                    }
                },
            )
        }
    }
}

/** Dialog state stays local: process recreation simply closes an open dialog. */
private sealed interface PresetDialog {
    data object Save : PresetDialog
    data class Rename(val id: String) : PresetDialog
    data class Delete(val id: String) : PresetDialog
    data class Replace(val preset: CircuitPreset, val circuit: Circuit) : PresetDialog
}

@Composable
private fun localizedAssessmentError(message: String?, carrier: EngineErrorMessage?): String? {
    if (message == null) return null
    if (ElectricalExplanationL10n.assessmentMessage(message) != null) return localizedAssessmentMessage(message)
    return localizedEngineErrorWithTokens(carrier, message)
}

private data class SolvedCircuit(
    val circuit: Circuit,
    val solution: DcSolution,
    val explanation: com.calcsuite.engine.electrical.CircuitExplanation,
)

/** Document tab: fitted preview, assessment, Calculate, explanations, examples and clear. */
@Composable
private fun CircuitBuilder(
    args: ToolArgs,
    saved: CircuitEditorSavedState,
    onSaved: (CircuitEditorSavedState) -> Unit,
    presetOpenToken: Int,
) {
    val editor = saved.editor
    var confirmClear by remember { mutableStateOf(false) }
    var showExamples by remember { mutableStateOf(false) }
    // 16-F20: example picked while a circuit is on screen, awaiting the
    // same replace confirmation presets get.
    var exampleToApply by remember { mutableStateOf<CircuitExamples.Example?>(null) }
    var solved by remember { mutableStateOf<SolvedCircuit?>(null) }
    // Opening a preset replaces the circuit; the previous solved result must
    // not be shown next to the new preview.
    LaunchedEffect(presetOpenToken) { solved = null }
    val scope = rememberCoroutineScope()
    val assessed = rememberBackground(editor.circuit) { CircuitValidator.assess(editor.circuit) }
    val assessment = assessed ?: CircuitValidator.assess(Circuit())
    val valueLabels = rememberCircuitValueLabels(editor.circuit)
    val lastSolved = solved
    val stale = lastSolved != null && lastSolved.circuit != editor.circuit

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CircuitPreview(
            circuit = editor.circuit,
            results = assessment.solution?.components.orEmpty(),
            valueLabels = valueLabels,
            showValues = editor.showValues,
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { onSaved(saved.copy(editor = editor.copy(showValues = !editor.showValues))) }) {
                Text(
                    stringResource(
                        if (editor.showValues) R.string.tools_electrical_hide_values
                        else R.string.tools_electrical_show_values,
                    ),
                )
            }
            Box(Modifier.weight(1f))
            TextButton(onClick = { showExamples = true }) {
                Text(stringResource(R.string.tools_electrical_examples))
            }
            TextButton(
                onClick = { confirmClear = true },
                enabled = editor.circuit.components.isNotEmpty(),
            ) {
                Text(stringResource(R.string.tools_electrical_clear))
            }
        }

        when (assessment.state) {
            CircuitState.EMPTY -> InfoNote(stringResource(R.string.tools_electrical_canvas_empty))
            CircuitState.INCOMPLETE -> InfoNote(
                localizedAssessmentError(assessment.message, assessment.messageL10n)
                    ?: stringResource(R.string.tools_electrical_circuit_incomplete),
            )
            CircuitState.INVALID -> InfoNote(
                localizedAssessmentError(assessment.message, assessment.messageL10n)
                    ?: stringResource(R.string.tools_electrical_circuit_invalid),
            )
            CircuitState.SOLVED -> ResultCard(
                label = stringResource(R.string.tools_electrical_circuit),
                value = assessment.explanation?.value,
                caption = stringResource(R.string.tools_electrical_circuit_caption),
            )
        }

        ActionRow(Modifier.fillMaxWidth()) {
            ActionButton(
                text = stringResource(R.string.tools_electrical_calculate_circuit),
                onClick = {
                    val circuit = editor.circuit
                    scope.launch {
                        val result = withContext(Dispatchers.Default) { CircuitValidator.assess(circuit) }
                        val explanation = result.explanation
                        val solution = result.solution
                        if (result.state == CircuitState.SOLVED && explanation != null && solution != null) {
                            solved = SolvedCircuit(circuit, solution, explanation)
                            args.onRecord.record(
                                input = CircuitCodec.summary(circuit),
                                result = explanation.value,
                                values = mapOf("circuit" to CircuitCodec.encode(circuit)),
                            )
                        } else {
                            solved = null
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = assessment.state == CircuitState.SOLVED,
                emphasised = true,
            )
        }

        if (stale) InfoNote(stringResource(R.string.tools_electrical_stale_notice))
        InfoNote(stringResource(R.string.tools_electrical_static_dc_scope))

        val shown = solved
        if (shown != null) {
            val circuitL10n = remember(shown.explanation) { ElectricalExplanationL10n.forCircuit(shown.explanation) }
            ElectricalExplanationCards(
                value = shown.explanation.value,
                meaning = shown.explanation.meaning,
                formula = shown.explanation.formula,
                variables = shown.explanation.variables,
                steps = shown.explanation.steps,
                why = shown.explanation.why,
                checkTitle = shown.explanation.checkTitle,
                checks = shown.explanation.checks,
                sectionsL10n = circuitL10n,
            )
        } else if (assessment.state == CircuitState.SOLVED) {
            InfoNote(stringResource(R.string.tools_electrical_press_calculate))
        }
    }

    if (showExamples) {
        AlertDialog(
            onDismissRequest = { showExamples = false },
            title = { Text(stringResource(R.string.tools_electrical_examples_title)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (example in CircuitExamples.all) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    // 16-F20: confirm before replacing a
                                    // non-empty circuit (preset parity);
                                    // empty/identical applies directly.
                                    val currentCircuit = editor.circuit
                                    if (currentCircuit.isEmpty || currentCircuit == example.circuit) {
                                        onSaved(saved.copy(editor = EngineCircuitEditor.replaceCircuit(editor, example.circuit)))
                                        solved = null
                                        showExamples = false
                                    } else {
                                        exampleToApply = example
                                        showExamples = false
                                    }
                                }
                                .padding(vertical = 6.dp),
                        ) {
                            CircuitPreview(
                                circuit = example.circuit,
                                height = 105.dp,
                                testTag = "circuit_example_${example.id}",
                            )
                            Text(
                                localizedText(ElectricalExplanationL10n.example(example.id, "title"), example.title) ?: example.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Text(
                                localizedText(ElectricalExplanationL10n.example(example.id, "teaching"), example.teaching) ?: example.teaching,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExamples = false }) {
                    Text(stringResource(R.string.tools_electrical_close))
                }
            },
        )
    }

    exampleToApply?.let { example ->
        val exampleTitle = localizedText(ElectricalExplanationL10n.example(example.id, "title"), example.title) ?: example.title
        AlertDialog(
            onDismissRequest = { exampleToApply = null },
            modifier = Modifier.testTag("example_replace_dialog"),
            title = { Text(stringResource(R.string.tools_electrical_preset_replace_title)) },
            text = {
                Text(stringResource(R.string.tools_electrical_preset_replace_text, exampleTitle))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaved(saved.copy(editor = EngineCircuitEditor.replaceCircuit(editor, example.circuit)))
                        solved = null
                        exampleToApply = null
                    },
                    modifier = Modifier.testTag("example_replace_confirm"),
                ) {
                    Text(stringResource(R.string.tools_electrical_preset_replace_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { exampleToApply = null }) {
                    Text(stringResource(R.string.tools_electrical_close))
                }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.tools_electrical_clear_dialog_title)) },
            text = { Text(stringResource(R.string.tools_electrical_clear_dialog_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaved(saved.copy(editor = EngineCircuitEditor.clear(editor)))
                        solved = null
                        confirmClear = false
                    },
                ) {
                    Text(stringResource(R.string.tools_electrical_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.tools_electrical_keep_it))
                }
            },
        )
    }
}

/** The calculators tab is intentionally unchanged. */
@Composable
private fun ElectricalCalculatorsPanel(args: ToolArgs) {
    var which by rememberSaveable { mutableStateOf("ohms") }
    val basics = stringResource(R.string.tools_electrical_group_basics)
    val around = stringResource(R.string.tools_electrical_group_around)
    val options = listOf(
        Option("ohms", stringResource(R.string.tools_electrical_calc_ohms), group = basics),
        Option("series", stringResource(R.string.tools_electrical_series_title), group = basics),
        Option("parallel", stringResource(R.string.tools_electrical_parallel_title), group = basics),
        Option("mixed", stringResource(R.string.tools_electrical_calc_mixed), group = basics),
        Option("divider", stringResource(R.string.tools_electrical_voltage_divider_option), group = basics),
        Option("current", stringResource(R.string.tools_electrical_current_divider_option), group = basics),
        Option("convert", stringResource(R.string.tools_electrical_convert_title), group = around),
        Option("colour", stringResource(R.string.tools_electrical_colour_option), group = around),
        Option("capacitor", stringResource(R.string.tools_electrical_capacitor_title), group = around),
        Option("timeconstant", stringResource(R.string.tools_electrical_calc_timeconstant_option), group = around),
        Option("ac", stringResource(R.string.tools_electrical_ac_title), group = around),
    )
    SelectField(
        label = stringResource(R.string.tools_electrical_calculation_label),
        options = options,
        selected = which,
        onSelect = { which = it },
    )

    when (which) {
        "ohms" -> OhmsLawPanel(args)
        "series" -> ResistorListPanel(title = stringResource(R.string.tools_electrical_series_title), parallel = false)
        "parallel" -> ResistorListPanel(title = stringResource(R.string.tools_electrical_parallel_title), parallel = true)
        "mixed" -> MixedNetworkPanel()
        "divider" -> DividerPanel(args)
        "current" -> CurrentDividerPanel(args)
        "convert" -> UnitConversionPanel()
        "colour" -> ColourCodePanel()
        "capacitor" -> CapacitorPanel()
        "timeconstant" -> TimeConstantPanel()
        "ac" -> AcPanel()
    }
}

