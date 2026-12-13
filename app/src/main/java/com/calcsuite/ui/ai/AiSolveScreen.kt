package com.calcsuite.ui.ai

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.calcsuite.R
import com.calcsuite.ai.AiImage
import com.calcsuite.ai.tool.AiInterpretationStatus
import com.calcsuite.ai.tool.AiToolInput
import com.calcsuite.ai.tool.AiToolRegistry
import com.calcsuite.data.ToolDestinations
import com.calcsuite.ui.components.ActionButton
import com.calcsuite.ui.components.ActionRow
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.FormulaText
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.AiUiText
import com.calcsuite.ui.i18n.localizedAiRuntimeMessage

/**
 * The screen where a photograph of a mathematical problem becomes an answer.
 *
 * The picture is shown before anything is sent, so the user can be sure the
 * right picture is being read. The answer is presented as a piece of
 * mathematics — the problem that was submitted, the method, the working and
 * then the answer — so that the result can be checked against the work
 * that produced it.
 */
@Composable
fun AiSolveScreen(
    viewModel: AiViewModel,
    configured: Boolean,
    onOpenSettings: () -> Unit,
    onOpenTool: (String, Map<String, String>) -> Unit,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The reading that is being corrected, when the dialog is open.
    var correcting by remember { mutableStateOf<com.calcsuite.ai.tool.AiInterpretation?>(null) }
    // 25-F22: a corrected run has been started from the dialog. The dialog
    // stays open (with the edits in it) until that run has succeeded; a
    // failed run shows its error in the dialog instead of losing the edits.
    var correctionRun by remember { mutableStateOf(false) }
    LaunchedEffect(correcting, state.working, state.error) {
        if (correcting != null && correctionRun && !state.working && state.error == null) {
            correcting = null
            correctionRun = false
        }
    }

    // The photograph is taken with the camera the phone has, so no camera
    // permission is needed and the phone's own camera app does the work.
    // 25-F21: saveable, so the URI survives process death while the camera
    // app is in front; the callback also falls back to the camera file.
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { taken ->
        val uri = pendingCameraUri ?: AiCameraUri.existing(context)
        pendingCameraUri = null
        if (taken && uri != null) viewModel.setImage(uri)
    }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { viewModel.setImage(it) } }

    ToolScaffold(
        title = stringResource(R.string.ai_solve_title),
        subtitle = stringResource(R.string.ai_solve_subtitle),
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.ai_settings_title),
                )
            }
        },
    ) {
        if (!configured) {
            SectionCard(title = stringResource(R.string.ai_setup_title)) {
                Text(
                    stringResource(R.string.ai_setup_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ActionButton(
                    text = stringResource(R.string.ai_setup_action),
                    onClick = onOpenSettings,
                    emphasised = true,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            return@ToolScaffold
        }

        SectionCard(title = stringResource(R.string.ai_problem_title)) {
            Text(
                stringResource(R.string.ai_problem_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The two actions are one above the other, so that each label
            // has the whole width of the card and neither has to wrap.
            ActionButton(
                text = stringResource(R.string.ai_take_photo),
                onClick = {
                    val uri = AiCameraUri.create(context)
                    pendingCameraUri = uri
                    camera.launch(uri)
                },
                icon = Icons.Filled.PhotoCamera,
                emphasised = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            ActionButton(
                text = stringResource(R.string.ai_pick_picture),
                onClick = {
                    gallery.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                icon = Icons.Filled.PhotoLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }

        state.error?.let { ErrorNotice(localizedAiRuntimeMessage(it)) }

        state.image?.let { image ->
            SectionCard(title = stringResource(R.string.ai_picture_title)) {
                PicturePreview(image)
                ActionRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    ActionButton(
                        text = stringResource(R.string.ai_choose_another),
                        onClick = { viewModel.clearImage() },
                        modifier = Modifier.weight(1f),
                    )
                    ActionButton(
                        text = stringResource(R.string.ai_read_problem),
                        onClick = { viewModel.analyse() },
                        enabled = !state.working,
                        emphasised = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (state.working) {
            SectionCard(title = stringResource(R.string.ai_reading_title)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text(
                        stringResource(R.string.ai_reading_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        state.interpretation?.let { interpretation ->
            SectionCard(title = stringResource(R.string.ai_interpretation_title)) {
                ResultRow(
                    label = stringResource(R.string.ai_problem_title),
                    value = interpretation.recognizedProblem,
                )
                interpretation.toolId?.let { id ->
                    ResultRow(label = stringResource(R.string.ai_tool_label), value = id)
                }
                if (interpretation.status == AiInterpretationStatus.AMBIGUOUS) {
                    InfoNote(
                        interpretation.clarification
                            ?: stringResource(R.string.ai_ambiguous_fallback),
                    )
                }
                if (interpretation.status == AiInterpretationStatus.UNSUPPORTED) {
                    InfoNote(
                        interpretation.clarification
                            ?: stringResource(R.string.ai_unsupported_fallback),
                    )
                }
                if (interpretation.status == AiInterpretationStatus.READY &&
                    interpretation.toolId != null
                ) {
                    ActionButton(
                        text = stringResource(R.string.ai_correct_inputs),
                        onClick = { correcting = interpretation },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        // The answer, presented as a piece of mathematics: the problem that
        // was submitted, the method, the working, and then the answer.
        state.confirmed?.let { confirmed ->
            ConfirmedProblem(confirmed)
        }

        state.outcome?.let { outcome ->
            val headline = AiUiText.outcomeText(outcome.headlineKey, outcome.headline)
            val method = AiUiText.outcomeText(outcome.methodKey, outcome.method)
            SectionCard(title = stringResource(R.string.ai_solution_title)) {
                if (outcome.steps.isNotEmpty()) {
                    StepsCard(
                        steps = outcome.steps,
                        title = stringResource(R.string.ai_step_by_step),
                        nested = true,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                ResultCard(
                    label = stringResource(R.string.ai_answer_label),
                    value = headline,
                    approx = outcome.approximate,
                    caption = method.ifBlank { null },
                    onCopy = { onCopy(headline) },
                    nested = true,
                )
                // 25-F35 (Low): the engine form is suppressed only when it
                // repeats the user's expression argument — named by the
                // tool's spec, not whatever happens to be first in the
                // arguments map — or when it merely repeats the headline.
                val expressionArgument = state.confirmed?.let { confirmed ->
                    AiToolRegistry.byId(confirmed.toolId)
                        ?.arguments
                        ?.firstOrNull { it.name == "expression" }
                        ?.let { confirmed.arguments[it.name] }
                }
                if (outcome.expression.isNotBlank() &&
                    outcome.expression != expressionArgument &&
                    outcome.expression != outcome.headline
                ) {
                    Column {
                        Text(
                            stringResource(R.string.ai_engine_form),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FormulaText(outcome.expression)
                    }
                }
                ActionRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    ActionButton(
                        text = stringResource(R.string.ai_copy_answer),
                        onClick = { onCopy(headline) },
                        icon = Icons.Filled.ContentCopy,
                        modifier = Modifier.weight(1f),
                    )
                    ActionButton(
                        text = stringResource(R.string.ai_solve_again),
                        onClick = { viewModel.analyse() },
                        icon = Icons.Filled.Refresh,
                        enabled = !state.working,
                        modifier = Modifier.weight(1f),
                    )
                }
                // The tool the answer can be opened in. The identifier the
                // AI gave is resolved to a tool that really exists, and
                // the action is only offered when there is one.
                val confirmed = state.confirmed
                val destination = confirmed?.let {
                    ToolDestinations.forAiTool(it.toolId, it.arguments)
                }
                if (confirmed != null && destination != null) {
                    ActionButton(
                        text = stringResource(R.string.ai_open_in_calculator),
                        onClick = { onOpenTool(destination.toolId, destination.values) },
                        icon = Icons.Filled.OpenInNew,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                } else if (confirmed != null) {
                    InfoNote(
                        stringResource(R.string.ai_no_tool_for_answer),
                    )
                }
            }
        }

        correcting?.let { reading ->
            CorrectInputsDialog(
                toolId = reading.toolId.orEmpty(),
                arguments = reading.arguments,
                error = state.error?.let { localizedAiRuntimeMessage(it) },
                running = state.working,
                onDismiss = {
                    correcting = null
                    correctionRun = false
                },
                onRun = { edited ->
                    correctionRun = true
                    viewModel.runAgain(reading.toolId.orEmpty(), edited)
                },
            )
        }
    }
}

/**
 * The problem that was submitted, shown as the tool received it.
 *
 * This is the same set of arguments the engine was given, so what is shown
 * here is exactly what was worked out.
 */
@Composable
private fun ConfirmedProblem(confirmed: AiToolInput) {
    val spec = AiToolRegistry.byId(confirmed.toolId)
    val rows = spec?.let { confirmed.meaningfulArguments(it) } ?: emptyList()
    if (rows.isEmpty() && spec == null) return
    SectionCard(title = stringResource(R.string.ai_problem_submitted_title)) {
        spec?.let {
            ResultRow(label = stringResource(R.string.ai_tool_label), value = AiUiText.toolTitle(it))
        }
        for ((name, value) in rows) {
            ResultRow(label = AiUiText.argumentLabel(name), value = value)
        }
    }
}

/**
 * The picture the user chose, shown as it will be sent.
 */
@Composable
private fun PicturePreview(image: AiImage) {
    var bitmap by remember(image) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var decoding by remember(image) { mutableStateOf(true) }
    // Decoding a camera JPEG used to happen during composition on the UI
    // thread. Move it to IO and keep only the sampled preview bitmap.
    LaunchedEffect(image) {
        decoding = true
        bitmap = withContext(Dispatchers.IO) { image.bytes.decodePreview() }
        decoding = false
    }
    val preview = bitmap
    when {
        preview != null -> {
            // Guard both dimensions: a zero width used to make aspectRatio(0).
            val ratio = preview.width.coerceAtLeast(1).toFloat() /
                preview.height.coerceAtLeast(1).toFloat()
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = stringResource(R.string.ai_picture_cd),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        decoding -> {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        else -> InfoNote(stringResource(R.string.ai_picture_unavailable))
    }
}
