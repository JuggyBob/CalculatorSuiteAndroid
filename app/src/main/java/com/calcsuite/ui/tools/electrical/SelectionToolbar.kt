package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R

/** Horizontal actions for the current component or wire selection. */
@Composable
fun SelectionToolbar(
    selectedComponentId: String?,
    selectedWireId: String?,
    onDelete: () -> Unit,
    onRotate: () -> Unit,
    onInfo: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selectedComponentId == null && selectedWireId == null) return
    Surface(
        modifier = modifier.testTag("selection_toolbar"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        // 16-F10: wrap instead of scrolling sideways. A scrollable row hid
        // Info/Edit past the surface edge on narrow screens / large fonts
        // with no affordance, and its swipe competed with canvas panning.
        FlowRow(
            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TextButton(onClick = onDelete, modifier = Modifier.testTag("action_delete")) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.tools_electrical_delete), color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selectedComponentId != null) {
                TextButton(onClick = onRotate, modifier = Modifier.testTag("action_rotate")) {
                    Icon(Icons.Filled.RotateRight, contentDescription = null)
                    Text(stringResource(R.string.tools_electrical_rotate_45), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = onInfo, modifier = Modifier.testTag("action_info")) {
                Icon(Icons.Filled.Info, contentDescription = null)
                Text(stringResource(R.string.tools_electrical_action_info), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onEdit, modifier = Modifier.testTag("action_edit")) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Text(stringResource(R.string.tools_electrical_action_edit), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
