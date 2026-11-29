package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.ToolCategory
import com.calcsuite.data.ToolDef
import com.calcsuite.data.ToolRegistry
import com.calcsuite.ui.components.Pill
import com.calcsuite.ui.components.ToolIcon
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.i18n.LocalizedSearch
import com.calcsuite.ui.i18n.categoryLabel
import com.calcsuite.ui.i18n.localizedSearchLabels
import com.calcsuite.ui.i18n.toolDescription
import com.calcsuite.ui.i18n.toolTitle

/**
 * One row of the search results. Headers are built together with the tools so
 * LazyColumn sees stable, unique keys instead of a `lastCategory` variable
 * mutated from inside the item content.
 */
private sealed interface SearchListRow {
    data class Header(val category: ToolCategory) : SearchListRow
    data class Tool(val tool: ToolDef) : SearchListRow
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    favorites: Set<String>,
    onBack: () -> Unit,
    onOpenTool: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // ToolRegistry.search stays canonical (ids, routes and tests must not
    // depend on the locale). Its results are merged with matches against the
    // current locale's title/description/category labels, so a French query
    // such as "pourcentage" finds the same tool as English "percent".
    val locale = LocalConfiguration.current.locales[0]
    val labels = localizedSearchLabels()
    val results: List<ToolDef> = remember(query, locale) {
        if (query.isBlank()) {
            ToolRegistry.all
        } else {
            LocalizedSearch.search(
                query = query,
                canonicalIds = ToolRegistry.search(query).map { it.id },
                allIds = ToolRegistry.all.map { it.id },
                labels = labels,
            ).mapNotNull(ToolRegistry::byId)
        }
    }
    // Build the (optional) category headers up front, deterministically. The
    // old code wrote `lastCategory` while composing items, which LazyColumn can
    // recompose out of order, duplicating or dropping headers.
    val rows: List<SearchListRow> = remember(results, query.isBlank()) {
        buildList {
            var lastCategory: ToolCategory? = null
            for (tool in results) {
                if (query.isBlank() && tool.category != lastCategory) {
                    lastCategory = tool.category
                    add(SearchListRow.Header(tool.category))
                }
                add(SearchListRow.Tool(tool))
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.screen_search_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.screen_search_back_cd),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    // A little shorter than the default, which keeps the touch
                    // target comfortable and the list of results in view.
                    .heightIn(min = 48.dp, max = 52.dp)
                    .focusRequester(focusRequester),
                // The count comes from the registry, so it is always the number
                // of tools the user can actually find.
                placeholder = {
                    Text(
                        pluralStringResource(
                            R.plurals.screen_search_placeholder,
                            ToolRegistry.all.size,
                            ToolRegistry.all.size,
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.screen_search_clear_cd),
                            )
                        }
                    }
                },
                singleLine = true,
            )

            if (results.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.screen_search_no_results, query),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(
                            R.string.screen_search_no_results_hint,
                            stringResource(R.string.screen_search_examples_terms),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                ) {
                    items(rows, key = { row ->
                        when (row) {
                            is SearchListRow.Header -> "header:${row.category.id}"
                            is SearchListRow.Tool -> "tool:${row.tool.id}"
                        }
                    }) { row ->
                        when (row) {
                            is SearchListRow.Header -> Text(
                                categoryLabel(row.category).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp),
                            )
                            is SearchListRow.Tool -> ToolResultRow(
                                tool = row.tool,
                                isFavorite = row.tool.id in favorites,
                                onClick = { onOpenTool(row.tool.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolResultRow(tool: ToolDef, isFavorite: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableRow(onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            ToolIcon(
                tool,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(toolTitle(tool), style = MaterialTheme.typography.titleSmall)
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = stringResource(R.string.screen_search_favourite_cd),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(13.dp),
                    )
                }
            }
            Text(
                toolDescription(tool),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        Pill(categoryLabel(tool.category))
    }
}

/** Small helper used by tool screens that want to render a "related" row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelatedToolsRow(current: ToolDef, onOpenTool: (String) -> Unit) {
    val related = remember(current) {
        ToolRegistry.inCategory(current.category).filter { it.id != current.id }
    }
    if (related.isEmpty()) return
    Column {
        Text(
            stringResource(R.string.screen_search_related_title, categoryLabel(current.category)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Long localized tool names must not push the last chip out of view.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            related.take(3).forEach { tool ->
                ToolChip(tool, onClick = { onOpenTool(tool.id) })
            }
        }
    }
}
