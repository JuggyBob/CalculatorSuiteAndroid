package com.calcsuite.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.ui.i18n.localizedText

/** Stable test tags for the shared explainer; declared once, reused everywhere. */
object ExplainerTags {
    const val CARD = "explainer_card"
    fun row(index: Int) = "explainer_row_$index"
    fun body(index: Int) = "explainer_body_$index"
}

/**
 * One section of an [ExplainerCard].
 *
 * @property title the row label.
 * @property initiallyExpanded true for a section that should start open.
 * @property content the section body, rendered inside the shared card.
 */
class ExplainerEntry(
    val title: String,
    val initiallyExpanded: Boolean = false,
    val content: @Composable ColumnScope.() -> Unit,
)

/**
 * All explainer sections in one card.
 *
 * The old explainer layout used one `ExpandablePanel` surface per section, so a
 * page showed a stack of separate bordered cards. This card keeps the old
 * section titles and content but puts them in one surface at the normal page
 * width, separated by hairline dividers. One section is open at a time, and the
 * default `AnimatedVisibility` expand/shrink animation is kept, so opening a
 * section slides the content below down exactly as the old panel did.
 */
@Composable
fun ExplainerCard(
    entries: List<ExplainerEntry>,
    modifier: Modifier = Modifier,
    /** Optional localisation of row titles; index *i* maps to entry *i*. */
    titleL10n: List<LocalizedText> = emptyList(),
) {
    if (entries.isEmpty()) return

    // Titles are resolved at render time through the same seam as the other
    // explainer layouts. Callers that do not supply keys keep their titles.
    val titles = mutableListOf<String>()
    for (i in entries.indices) {
        titles.add(localizedText(titleL10n.getOrNull(i), entries[i].title) ?: entries[i].title)
    }

    // The entries list is rebuilt on every recomposition (its content lambdas
    // capture current numbers), so object identity is not a stable key. The
    // ordered titles are: opening a row must not reset the state, but a new
    // explanation with a different section set should start collapsed again.
    val signature = titles.joinToString(separator = "\u001F")
    var openIndex by remember(signature) {
        mutableIntStateOf(entries.indexOfFirst { it.initiallyExpanded })
    }

    Surface(
        // Stable tags live in the one shared accordion so every category can be
        // tested the same way; no per-tool tags or second accordion are needed.
        modifier = modifier.fillMaxWidth().testTag(ExplainerTags.CARD),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column {
                entries.forEachIndexed { index, entry ->
                    val expanded = openIndex == index
                    val rotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "explainer_chevron_${titles[index]}",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(ExplainerTags.row(index))
                            .clickable(
                                role = Role.Button,
                                onClick = {
                                    openIndex = if (expanded) -1 else index
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            titles[index],
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = stringResource(
                                if (expanded) R.string.common_collapse_cd else R.string.common_expand_cd,
                            ),
                            modifier = Modifier.rotate(rotation),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Default AnimatedVisibility enter/exit: fade + expand/shrink vertically,
                    // the same smooth motion the old ExpandablePanel used.
                    AnimatedVisibility(visible = expanded) {
                        Column(
                            modifier = Modifier
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = 16.dp,
                                )
                                .testTag(ExplainerTags.body(index)),
                        ) {
                            entry.content(this)
                        }
                    }

                    if (index < entries.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                    }
                }
        }
    }
}
