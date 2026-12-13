package com.calcsuite.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.calcsuite.R

/**
 * 19-21: subtitle line budget for the fixed-height [ToolScaffold] app bar.
 * At accessibility font scales (or with a wrapping title) a two-line
 * subtitle overflows the bar and its second line clips, so cap it to one
 * line there; otherwise keep the existing two.
 */
internal fun toolScaffoldSubtitleMaxLines(fontScale: Float, titleMaxLines: Int): Int =
    if (fontScale >= 1.3f || titleMaxLines > 1) 1 else 2

/**
 * Standard screen frame for every tool: title, short description, favourite
 * toggle, consistent padding, keyboard-aware scrolling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    favorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    scrollable: Boolean = true,
    /** Optional compact subtitle style for long localized descriptions. */
    subtitleFontSize: TextUnit? = null,
    /**
     * Number of lines the title may wrap to before it ellipsizes. Defaults to
     * one, which keeps every existing tool header unchanged; a screen with a
     * long localized name and header actions can raise it so the whole title
     * fits beside those actions instead of being cut to "Circuit …".
     */
    titleMaxLines: Int = 1,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val subtitleMaxLines = toolScaffoldSubtitleMaxLines(LocalDensity.current.fontScale, titleMaxLines)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = titleMaxLines,
                            // Long localized tool names must end in an ellipsis,
                            // not a hard clip at the edge of the top bar.
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = if (subtitleFontSize == null) {
                                    MaterialTheme.typography.bodySmall
                                } else {
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontSize = subtitleFontSize,
                                    )
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = subtitleMaxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back_cd),
                        )
                    }
                },
                actions = {
                    actions()
                    if (favorite != null && onToggleFavorite != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = stringResource(
                                    if (favorite) R.string.common_favourite_remove_cd
                                    else R.string.common_favourite_add_cd,
                                ),
                                tint = if (favorite) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        val columnModifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .imePadding()
        Column(
            modifier = if (scrollable) {
                columnModifier.verticalScroll(rememberScrollState())
            } else {
                columnModifier
            }
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ScreenGap),
        ) {
            content()
            Spacer(Modifier.height(28.dp))
        }
    }
}

/**
 * The one header used by the three dock-root pages.
 *
 * It applies the top safe inset itself (status bar plus display cutout), so the
 * title can sit close to the top of the screen without ever being covered by a
 * punch-hole camera. The 56 dp row puts the title at the same height as a tool
 * screen's TopAppBar title and the calculator's DEG / fx toolbar.
 *
 * [onBack] is null on a root page. Settings passes it on the hub and on every
 * subpage; the arrow is a 48 dp target and the title is still a full-height
 * clickable area because the row itself is 56 dp tall.
 */
@Composable
fun PageTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            // 19-18: side safe insets too (landscape cutout if the portrait
            // lock is ignored on large screens); zero-height in portrait.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .height(56.dp)
            .padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back_cd),
                )
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack != null) 4.dp else 0.dp),
        )
        actions()
    }
}

/** Grouped block used for results, formulas and step lists. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    /**
     * True when the card is used inside another card. Its content then
     * starts at the same edge as the content around it, instead of being
     * indented a second time.
     */
    nested: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = if (nested) Modifier else Modifier.padding(ContentIndent),
            verticalArrangement = Arrangement.spacedBy(PanelGap),
        ) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

/**
 * The left indent of the content inside a card or a panel.
 *
 * It is the one rule for the horizontal spacing, so that content at the same
 * level always starts at the same place, whichever component draws it. A
 * component that is used inside another one says so, and then its content
 * starts at the same edge as the content around it.
 */
val ContentIndent = 16.dp

/**
 * The vertical gap between the parts of a card or a panel.
 *
 * It is the one rule for the spacing inside a card, so that a group of parts
 * looks the same wherever it appears.
 */
val PanelGap = 8.dp

/**
 * The vertical gap between the blocks of a screen.
 *
 * The expandable sections of the newer tools are separated by this gap, which
 * is the same one the older tools get from the screen they sit in, so a group
 * of them looks the same in every tool.
 */
val ScreenGap = 12.dp

/** Collapsible advanced panel: keeps the default screen simple. */
@Composable
fun ExpandablePanel(
    title: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 19-11: saveable, keyed by title, so expansion survives recreation
    // and a reused slot cannot bleed another panel's state.
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val expandClickLabel = stringResource(
        if (expanded) R.string.common_collapse_cd else R.string.common_expand_cd,
    )
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "expand")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 19-23: at least a 48dp touch target, and the
                    // expanded/collapsed state is announced on the control
                    // itself via its click label (the chevron is decorative).
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = expandClickLabel, role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = ContentIndent, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.rotate(rotation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(
                        start = ContentIndent,
                        end = ContentIndent,
                        bottom = ContentIndent,
                    ),
                    verticalArrangement = Arrangement.spacedBy(PanelGap),
                ) {
                    content()
                }
            }
        }
    }
}

/** Quiet informational line, e.g. assumptions and disclaimers. */
@Composable
fun InfoNote(
    text: String,
    icon: ImageVector = Icons.Filled.Info,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = tint)
    }
}

/** Inline validation / error message. */
@Composable
fun ErrorNotice(message: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "!",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

/** Small outlined pill used for tags and category labels. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.secondary) {
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 4.dp),
    )
}
