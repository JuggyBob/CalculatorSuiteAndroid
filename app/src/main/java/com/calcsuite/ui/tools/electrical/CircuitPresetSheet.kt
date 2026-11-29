package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.CircuitPreset
import com.calcsuite.engine.electrical.CircuitCodec
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.clickableRow

/**
 * The saved-circuit picker on the builder page.
 *
 * The row's click target opens a preset; the pen and pastel-red trash are
 * separate accessibility nodes and never trigger an open. All dialogs are
 * hosted by the screen so they survive sheet dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircuitPresetSheet(
    presets: List<CircuitPreset>,
    corrupt: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onOpen: (CircuitPreset) -> Unit,
    onRename: (CircuitPreset) -> Unit,
    onDelete: (CircuitPreset) -> Unit,
    onDiscardBackup: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("preset_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tools_electrical_presets),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onSave,
                    modifier = Modifier.testTag("preset_save_button"),
                ) {
                    Text(stringResource(R.string.tools_electrical_preset_save_current))
                }
            }

            if (corrupt) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("preset_corrupt_notice"),
                ) {
                    InfoNote(stringResource(R.string.tools_electrical_preset_corrupt_notice))
                    TextButton(onClick = onDiscardBackup) {
                        Text(stringResource(R.string.tools_electrical_preset_discard_backup))
                    }
                }
            }

            if (presets.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp)
                        .testTag("preset_empty"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        stringResource(R.string.tools_electrical_preset_empty),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.tools_electrical_preset_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp),
                ) {
                    items(presets, key = { it.id }) { preset ->
                        PresetRow(
                            preset = preset,
                            onOpen = onOpen,
                            onRename = onRename,
                            onDelete = onDelete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetRow(
    preset: CircuitPreset,
    onOpen: (CircuitPreset) -> Unit,
    onRename: (CircuitPreset) -> Unit,
    onDelete: (CircuitPreset) -> Unit,
) {
    // The caption is derived from the stored text; a damaged circuit is simply
    // not labelled "empty" and can still be opened or deleted.
    val isEmpty = remember(preset.encoded) {
        CircuitCodec.decode(preset.encoded)?.components.isNullOrEmpty()
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickableRow { onOpen(preset) }
            // clickable() merges descendants by default, which would swallow
            // the pen and trash IconButtons for TalkBack. Keep them separate.
            .semantics(mergeDescendants = false) {
                contentDescription = preset.name
            }
            .testTag("preset_row_${preset.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        preset.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // The row node already announces the name.
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                    if (isEmpty) {
                        Text(
                            stringResource(R.string.tools_electrical_preset_empty_circuit),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { onRename(preset) },
                    modifier = Modifier.testTag("preset_rename_${preset.id}"),
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = stringResource(
                            R.string.tools_electrical_preset_rename_cd,
                            preset.name,
                        ),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Error roles are the theme's pastel red in dark/AMOLED; the
                // container keeps the icon legible in light mode too.
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                ) {
                    IconButton(
                        onClick = { onDelete(preset) },
                        modifier = Modifier.testTag("preset_delete_${preset.id}"),
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(
                                R.string.tools_electrical_preset_delete_cd,
                                preset.name,
                            ),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}
