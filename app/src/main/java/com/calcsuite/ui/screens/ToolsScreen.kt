package com.calcsuite.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.ToolCategory
import com.calcsuite.data.ToolDef
import com.calcsuite.data.ToolRegistry
import com.calcsuite.ui.components.LocalBottomDockState
import com.calcsuite.ui.components.PageTopBar
import com.calcsuite.ui.components.ToolIcon
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.i18n.LocalizedSearch
import com.calcsuite.ui.i18n.categoryLabel
import com.calcsuite.ui.i18n.localizedSearchLabels
import com.calcsuite.ui.i18n.toolDescription
import com.calcsuite.ui.i18n.toolTitle

/**
 * One height for every card in the category grid (category cards and the AI
 * card), so a two-line caption can never make one row taller than its peers.
 * 14 dp padding + 24 dp icon + 8 dp gap + 40 dp title + one caption line fits.
 */
private val ToolCatalogueCardHeight = 120.dp

/**
 * The catalogue screen: a permanent search field over either the home sections
 * (favourites, recents, scientific and the nine categories) or the ranked
 * results of [ToolRegistry.search].
 *
 * The search field lives outside the scrolling content so it stays reachable
 * while the list moves. The page draws all the way behind the floating dock;
 * the measured dock height is added to the lazy list's content padding, so the
 * last rows can still scroll clear of the bar without an empty page inset.
 */
@Composable
fun ToolsScreen(
    onOpenCategory: (String) -> Unit,
    onOpenTool: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    favorites: Set<String> = emptySet(),
    recents: List<String> = emptyList(),
    onOpenScientific: () -> Unit = {},
    onOpenAi: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val reportSearchActive by rememberUpdatedState(onSearchActiveChange)
    val searchActive = query.isNotBlank()
    val dock = LocalBottomDockState.current
    val density = LocalDensity.current
    // While the IME is up the dock sits behind the keyboard. Its height must
    // not become scroll padding, or an empty dock-sized band appears above the
    // keyboard when the query is cleared.
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val dockBottom = if (dock.visible && !imeVisible) dock.topInset else 0.dp

    LaunchedEffect(searchActive) {
        reportSearchActive(searchActive)
        // Keep the field focused when the query becomes empty: the user is
        // still typing, so the keyboard must stay up.
    }

    Column(
        modifier
            .fillMaxSize(),
    ) {
        // Same 56 dp safe-inset header as Settings and the calculator toolbar.
        PageTopBar(title = stringResource(R.string.screen_tools_title))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
                .heightIn(min = 48.dp, max = 52.dp),
            placeholder = { Text(stringResource(R.string.screen_tools_search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchActive) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.screen_tools_clear_search_cd),
                        )
                    }
                }
            },
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        if (searchActive) {
            ToolResults(
                query = query,
                onQueryChange = { query = it },
                onOpenTool = onOpenTool,
                bottomContentPadding = dockBottom + 24.dp,
            )
        } else {
            ToolCatalogue(
                favorites = favorites,
                recents = recents,
                onOpenTool = onOpenTool,
                onOpenScientific = onOpenScientific,
                onOpenAi = onOpenAi,
                onOpenCategory = onOpenCategory,
                bottomContentPadding = dockBottom + 24.dp,
            )
        }
    }
}

/**
 * The home of favourites, recents and the scientific entry, followed by the
 * category grid. Every section is a keyed item of the same lazy grid, so
 * adding or removing a section animates instead of jumping.
 */
@Composable
private fun ToolCatalogue(
    favorites: Set<String>,
    recents: List<String>,
    onOpenTool: (String) -> Unit,
    onOpenScientific: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenCategory: (String) -> Unit,
    bottomContentPadding: Dp,
) {
    val favoriteTools = remember(favorites) {
        favorites.mapNotNull { ToolRegistry.byId(it) }.distinctBy { it.id }
    }
    val recentTools = remember(recents) {
        recents.mapNotNull { ToolRegistry.byId(it) }.distinctBy { it.id }.take(8)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (favoriteTools.isNotEmpty()) {
            item(key = "tools_favourites", span = { GridItemSpan(2) }) {
                ToolStrip(
                    title = stringResource(R.string.screen_tools_favourites_title),
                    tools = favoriteTools,
                    tagPrefix = "tools_favourite_",
                    onOpenTool = onOpenTool,
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = tween(200),
                        fadeOutSpec = tween(200),
                    ),
                )
            }
        }
        if (recentTools.isNotEmpty()) {
            item(key = "tools_recent", span = { GridItemSpan(2) }) {
                ToolStrip(
                    title = stringResource(R.string.screen_tools_recent_title),
                    tools = recentTools,
                    tagPrefix = "tools_recent_",
                    onOpenTool = onOpenTool,
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = tween(200),
                        fadeOutSpec = tween(200),
                    ),
                )
            }
        }
        item(key = "tools_scientific", span = { GridItemSpan(2) }) {
            ScientificCard(
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = tween(200),
                        fadeOutSpec = tween(200),
                    )
                    .testTag("tools_scientific"),
                onClick = onOpenScientific,
            )
        }
        item(key = "tools_categories", span = { GridItemSpan(2) }) {
            Text(
                stringResource(R.string.screen_tools_categories_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(200),
                    placementSpec = tween(200),
                    fadeOutSpec = tween(200),
                ),
            )
        }
        gridItems(ToolCategory.entries, key = { it.id }) { category ->
            ToolCategoryCard(
                category = category,
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = tween(200),
                        fadeOutSpec = tween(200),
                    )
                    .testTag("tools_category_${category.id}"),
                onClick = { onOpenCategory(category.id) },
            )
        }
        // Ten categories in a two-column grid leave a free cell beside the last
        // one (Other). AI belongs there: it is a tool picker, not a calculator
        // action any more.
        item(key = "tools_ai") {
            AiToolCard(
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = tween(200),
                        fadeOutSpec = tween(200),
                    )
                    .testTag("tools_ai"),
                onClick = onOpenAi,
            )
        }
    }
}

@Composable
private fun ToolStrip(
    title: String,
    tools: List<ToolDef>,
    tagPrefix: String,
    onOpenTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tools, key = { it.id }) { tool ->
                Surface(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = tween(200),
                            placementSpec = tween(200),
                            fadeOutSpec = tween(200),
                        )
                        .heightIn(min = 48.dp)
                        .clickableRow { onOpenTool(tool.id) }
                        .testTag("$tagPrefix${tool.id}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToolIcon(tool, modifier = Modifier.size(16.dp))
                        Text(toolTitle(tool), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScientificCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickableRow(onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.Functions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.screen_tools_scientific_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.screen_tools_scientific_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The AI problem solver, sitting in the free grid cell beside "Other".
 *
 * It reads a photo of a problem and chooses the correct tool itself, so it is
 * presented as a tool than a calculator action.
 */
@Composable
private fun AiToolCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(ToolCatalogueCardHeight)
            .clickableRow(onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(
                Icons.Filled.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.screen_tools_ai_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.heightIn(min = 40.dp),
            )
            Text(
                // One line by design: the card must match the category cards'
                // height exactly, and the AI title already carries the name.
                // The arrow is notation, kept out of translation via its own
                // non-translatable resource.
                stringResource(
                    R.string.screen_tools_ai_description,
                    stringResource(R.string.screen_tools_ai_arrow),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ToolCategoryCard(
    category: ToolCategory,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val count = remember(category) { ToolRegistry.inCategory(category).size }
    Surface(
        modifier = modifier
            .height(ToolCatalogueCardHeight)
            .clickableRow(onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(
                category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(8.dp))
            // Two lines of room keep a long label such as "Advanced
            // Mathematics" from making this card taller than its neighbours.
            Text(
                categoryLabel(category),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.heightIn(min = 40.dp),
            )
            Text(
                pluralStringResource(R.plurals.screen_tools_tool_count, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One real list item per header and per tool, built before composition. */
private sealed interface ToolsRow {
    val key: String

    data class Header(val category: ToolCategory) : ToolsRow {
        override val key: String get() = "tools_header:${category.id}"
    }

    data class Tool(val tool: ToolDef) : ToolsRow {
        override val key: String get() = tool.id
    }
}

/**
 * Pulls the individual terms out of the translated example string, which is
 * written as “one”, “two”, “three” … in every locale. Quotes are presentation,
 * not part of a query, and the trailing ellipsis is not a term either.
 */
private fun exampleSearchTerms(text: String): List<String> = text
    .split(',')
    .map { raw ->
        raw.trim()
            .removeSuffix("…")
            .removeSuffix("...")
            .trim()
            .trim('“', '”', '\"', '\'')
            .trim()
    }
    .filter { it.isNotBlank() }

/**
 * Ranked search results. ToolRegistry.search remains the canonical English
 * source; its results are merged with matches against the current locale's
 * labels so localized tool and category names are searchable too.
 */
@Composable
private fun ToolResults(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenTool: (String) -> Unit,
    bottomContentPadding: Dp,
) {
    val locale = LocalConfiguration.current.locales[0]
    val labels = localizedSearchLabels()
    val results = remember(query, locale) {
        LocalizedSearch.search(
            query = query,
            canonicalIds = ToolRegistry.search(query).map { it.id },
            allIds = ToolRegistry.all.map { it.id },
            labels = labels,
        ).mapNotNull(ToolRegistry::byId)
    }
    // Hoist the group boundaries into keys the lazy list can see. Mutating a
    // captured "last category" from item content is unreliable during lazy
    // composition and can duplicate or drop headers. Grouping keeps the order
    // ToolRegistry.search returned inside each category, and the order of the
    // categories themselves is the order of their first result.
    val rows = remember(results) {
        buildList<ToolsRow> {
            results.groupBy { it.category }.forEach { (category, tools) ->
                add(ToolsRow.Header(category))
                tools.forEach { add(ToolsRow.Tool(it)) }
            }
        }
    }

    if (rows.isEmpty()) {
        // The example terms are already translated in screen_search_examples_terms.
        // They used to be shown only by the legacy SearchScreen, which is now
        // reachable only through deep links; show them here as tappable chips so
        // a search that finds nothing always offers a way forward. Tapping one
        // fills the query, which runs the same localized search as typing it.
        val exampleTerms = exampleSearchTerms(stringResource(R.string.screen_search_examples_terms))
        Column(
            Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.screen_tools_no_results, query),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.screen_tools_no_results_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (exampleTerms.isNotEmpty()) {
                // Wrapped rows keep every translated suggestion fully visible;
                // a single horizontal row can clip a later chip such as Russian ИМТ.
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    exampleTerms.forEach { term ->
                        Surface(
                            modifier = Modifier
                                .clickableRow { onQueryChange(term) }
                                .testTag("tools_example_$term"),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                term,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(rows, key = { it.key }) { row ->
            val animated = Modifier.animateItem(
                fadeInSpec = tween(200),
                placementSpec = tween(200),
                fadeOutSpec = tween(200),
            )
            when (row) {
                is ToolsRow.Header -> Text(
                    categoryLabel(row.category).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = animated
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
                )

                is ToolsRow.Tool -> ToolResultRow(
                    tool = row.tool,
                    modifier = animated.testTag("tools_result_${row.tool.id}"),
                    onClick = { onOpenTool(row.tool.id) },
                )
            }
        }
    }
}

@Composable
private fun ToolResultRow(
    tool: ToolDef,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickableRow(onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                Text(toolTitle(tool), style = MaterialTheme.typography.titleSmall)
                Text(
                    toolDescription(tool),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
    }
}
