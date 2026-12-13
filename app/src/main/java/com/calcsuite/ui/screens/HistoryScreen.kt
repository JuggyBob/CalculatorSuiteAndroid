package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.HistoryEntry
import com.calcsuite.ui.components.Pill
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.i18n.historyCategory
import com.calcsuite.ui.i18n.historyInput
import com.calcsuite.ui.i18n.historyToolTitle
import com.calcsuite.ui.theme.LocalNumberTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: List<HistoryEntry>,
    onBack: () -> Unit,
    onOpenTool: (String, Map<String, String>) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val copy = rememberCopyAction()
    // Hoisted: the copy button's onClick is a plain (non-composable) lambda.
    val copyLabel = stringResource(R.string.history_copy_label)
    val dateFormat = remember {
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
    }

    // Searchable history: filter by stored title/input/result/category.
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(history, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            history
        } else {
            history.filter { entry ->
                entry.toolTitle.lowercase().contains(q) ||
                    entry.input.lowercase().contains(q) ||
                    entry.result.lowercase().contains(q) ||
                    entry.category.lowercase().contains(q)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.history_back_cd))
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = stringResource(R.string.history_clear_all_cd))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (history.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.history_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.history_search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = stringResource(R.string.history_search_placeholder),
                        )
                    },
                    singleLine = true,
                )
                if (filtered.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            stringResource(R.string.history_search_no_results, query.trim()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 16.dp,
                    vertical = 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        pluralStringResource(R.plurals.history_entry_count, filtered.size, filtered.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(filtered, key = { it.id }) { entry ->
                    // Resolve once in composition; the lambdas below only capture
                    // the resulting strings.
                    val inputText = historyInput(entry)
                    val toolTitle = historyToolTitle(entry)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickableRow { onOpenTool(entry.toolId, entry.values) }
                            // clickable() merges descendants by default, which swallowed
                            // the copy/delete IconButtons: TalkBack could only reach the
                            // row's "open tool" action. Keep the row clickable but give
                            // it a single label and leave its children as separate
                            // accessibility nodes with their own actions.
                            .semantics(mergeDescendants = false) {
                                contentDescription = toolTitle
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    toolTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    // The row node already carries this name;
                                    // don't announce it a second time.
                                    modifier = Modifier
                                        .weight(1f)
                                        .clearAndSetSemantics { },
                                )
                                Pill(historyCategory(entry))
                                IconButton(onClick = {
                                    copy("$inputText = ${entry.result}", copyLabel)
                                }) {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.history_copy_entry_cd),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                IconButton(onClick = { onDelete(entry.id) }) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.history_delete_entry_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                inputText,
                                style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // 27-F21: the full result always wraps and is
                            // selectable; it is no longer hard-truncated at
                            // two lines (the copy button copies it all).
                            SelectionContainer {
                                Text(
                                    "= ${entry.result}",
                                    style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                dateFormat.format(Date(entry.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = {
                Text(
                    pluralStringResource(R.plurals.history_clear_body, history.size, history.size),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearAll()
                }) { Text(stringResource(R.string.history_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.history_cancel)) }
            },
        )
    }
}
