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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.ToolCategory
import com.calcsuite.data.ToolRegistry
import com.calcsuite.ui.components.ToolIcon
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.i18n.categoryLabel
import com.calcsuite.ui.i18n.toolDescription
import com.calcsuite.ui.i18n.toolTitle

/** 27-F20: the category for [categoryId], or null (no silent Algebra fallback). */
internal fun categoryForId(categoryId: String): ToolCategory? =
    ToolCategory.entries.firstOrNull { it.id == categoryId }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    categoryId: String,
    favorites: Set<String>,
    onBack: () -> Unit,
    onOpenTool: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    // 27-F20: unknown ids render the unavailable notice below instead of
    // silently substituting Algebra.
    val category = categoryForId(categoryId)
    if (category == null) {
        MissingToolRoute(toolId = categoryId, onBack = onBack)
        return
    }
    val tools = remember(category) { ToolRegistry.inCategory(category) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(categoryLabel(category)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.screen_category_back_cd),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 16.dp,
                vertical = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    pluralStringResource(R.plurals.screen_category_tool_count, tools.size, tools.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(tools, key = { it.id }) { tool ->
                val title = toolTitle(tool)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickableRow { onOpenTool(tool.id) }
                        // Do not let the row's clickable semantics merge the
                        // favourite IconButton into the row: TalkBack must be able
                        // to reach the star as its own action.
                        .semantics(mergeDescendants = false) {
                            contentDescription = title
                        },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ToolIcon(
                            tool,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleSmall,
                                // Already the row's accessible name.
                                modifier = Modifier.clearAndSetSemantics { },
                            )
                            Text(
                                toolDescription(tool),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onToggleFavorite(tool.id) }) {
                            Icon(
                                if (tool.id in favorites) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = stringResource(R.string.screen_category_favourite_cd),
                                tint = if (tool.id in favorites) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
