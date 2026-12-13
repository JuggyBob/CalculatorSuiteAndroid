package com.calcsuite.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.ui.theme.LocalNumberTextStyle

/** Maximum number of steps rendered in one [StepsCard]; the rest are counted. */
private const val MAX_VISIBLE_STEPS = 200

/** Copies text to the system clipboard and confirms with a toast. */
@Composable
fun rememberCopyAction(): (String, String?) -> Unit {
    val context = LocalContext.current
    val clipboardLabel = stringResource(R.string.common_clipboard_label)
    val copiedMessage = stringResource(R.string.common_copied)
    return remember(context, clipboardLabel, copiedMessage) { { text: String, label: String? ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // The label names the copied value for other apps; callers pass a
        // localized name when they have one. Fall back to the generic,
        // resource-backed label when they do not. The copied text is unchanged.
        clipboard.setPrimaryClip(ClipData.newPlainText(label ?: clipboardLabel, text))
        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
    } }
}

@Composable
fun CopyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.common_copy_result_cd),
) {
    IconButton(onClick = onClick, modifier = modifier.size(36.dp)) {
        Icon(
            Icons.Filled.ContentCopy,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * The prominent result block. Shows either a value or an error message so a
 * screen never looks empty while the user types.
 */
@Composable
fun ResultCard(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    unit: String? = null,
    approx: Boolean = false,
    caption: String? = null,
    error: String? = null,
    onCopy: ((String) -> Unit)? = null,
    copyValue: String? = null,
    onSave: (() -> Unit)? = null,
    /**
     * True when the card is used inside another card. Its content then
     * starts at the same edge as the content around it, instead of being
     * indented a second time.
     */
    nested: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(if (nested) Modifier else Modifier.padding(ContentIndent)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (value != null && onSave != null) {
                    IconButton(onClick = onSave, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.BookmarkAdd,
                            contentDescription = stringResource(R.string.common_save_to_history_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (value != null && onCopy != null) {
                    CopyIconButton(onClick = { onCopy(copyValue ?: value) })
                }
            }
            Spacer(Modifier.size(6.dp))
            when {
                error != null -> Text(
                    error,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                value != null -> SelectionContainer {
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (approx) {
                            Text(
                                "≈ ",
                                style = LocalNumberTextStyle.current.copy(
                                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            value,
                            style = LocalNumberTextStyle.current.copy(
                                fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            // 21-F17: value yields to the unit instead of
                            // pushing it off the card on extreme values.
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (unit != null) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                unit,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 3.dp),
                            )
                        }
                    }
                }
                else -> Text(
                    "—",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (caption != null) {
                Spacer(Modifier.size(4.dp))
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Below this width a [ResultRow] always stacks its label over its value. */
internal const val RESULT_ROW_MIN_SIDE_BY_SIDE_WIDTH_DP = 340f

/**
 * Average glyph advance as a fraction of the font size, used only as a
 * backstop estimate in [ResultRow] (finding 22-11): 0.55 of the effective
 * (font-scale-adjusted) size is deliberately a little wider than typical
 * text so wide chosen fonts stack instead of squeezing.
 */
internal const val RESULT_ROW_CHAR_WIDTH_FACTOR = 0.55f

/**
 * Estimated one-line width of [charCount] characters at [fontSizeSp] under
 * the system [fontScale][androidx.compose.ui.platform.LocalDensity.fontScale].
 * Pure so the stacking decision is unit-testable without Compose.
 */
internal fun estimatedResultTextWidthDp(charCount: Int, fontSizeSp: Float, fontScale: Float): Float {
    if (charCount <= 0 || fontSizeSp <= 0f || fontScale <= 0f) return 0f
    return charCount * fontSizeSp * fontScale * RESULT_ROW_CHAR_WIDTH_FACTOR
}

/**
 * Pure side-by-side decision for [ResultRow] (finding 22-11). The widths are
 * in dp and already reflect the effective text styles, the chosen font and
 * the system font scale (measured by the caller, with
 * [estimatedResultTextWidthDp] as a backstop). Side-by-side columns share
 * the width left after [trailingWidthDp] (unit + copy button) in the
 * 1 : 1.2 weights the row lays out with; if either text is wider than its
 * column, the row stacks instead of clipping.
 */
internal fun resultRowShouldStack(
    maxWidthDp: Float,
    labelWidthDp: Float,
    valueWidthDp: Float,
    trailingWidthDp: Float,
): Boolean {
    if (maxWidthDp < RESULT_ROW_MIN_SIDE_BY_SIDE_WIDTH_DP) return true
    val availableDp = maxWidthDp - trailingWidthDp
    if (availableDp <= 0f) return true
    val labelColumnDp = availableDp / 2.2f
    val valueColumnDp = availableDp * 1.2f / 2.2f
    return labelWidthDp > labelColumnDp || valueWidthDp > valueColumnDp
}

/** Compact label/value line for secondary results. */
@Composable
fun ResultRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    emphasis: Boolean = false,
    onCopy: ((String) -> Unit)? = null,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
    ) {
        // 22-11: a long value would otherwise take nearly all the width and
        // squeeze the weighted label into one-character-per-line wrapping (and
        // the old fixed 7.2dp/char estimate ignored the system font scale and
        // the chosen font, so large-text rows clipped). Measure both texts
        // with their effective styles at the actual font scale -- the
        // measurer uses the density, font scale and chosen font family -- and
        // back the measurement up with a font-scale-aware estimate; stack
        // when either text exceeds its side-by-side column.
        val density = LocalDensity.current
        val fontScale = density.fontScale
        val textMeasurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.bodyMedium
        val valueStyle = if (emphasis) {
            LocalNumberTextStyle.current.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            )
        } else {
            LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize)
        }
        val unitStyle = MaterialTheme.typography.bodySmall
        fun measuredWidthDp(text: String, style: TextStyle): Float {
            val measured = with(density) { textMeasurer.measure(text, style).size.width.toDp().value }
            val estimated = estimatedResultTextWidthDp(text.length, style.fontSize.value, fontScale)
            return maxOf(measured, estimated)
        }
        val trailingWidthDp = 36f + if (unit != null) {
            4f + measuredWidthDp(unit, unitStyle)
        } else {
            0f
        }
        val stack = resultRowShouldStack(
            maxWidthDp = maxWidth.value,
            labelWidthDp = measuredWidthDp(label, labelStyle),
            valueWidthDp = measuredWidthDp(value, valueStyle),
            trailingWidthDp = trailingWidthDp,
        )
        if (stack) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    label,
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        value,
                        style = valueStyle,
                        color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f),
                    )
                    if (unit != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(unit, style = unitStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (onCopy != null) {
                        CopyIconButton(
                            onClick = { onCopy(value) },
                            description = stringResource(R.string.common_copy_labelled, label),
                        )
                    } else {
                        Spacer(Modifier.width(36.dp))
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // No maxLines cap (22-11): a label that misses the stacking
                // estimate wraps onto extra lines instead of clipping.
                Text(
                    label,
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    value,
                    style = valueStyle,
                    color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.2f),
                )
                if (unit != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(unit, style = unitStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onCopy != null) {
                    CopyIconButton(
                        onClick = { onCopy(value) },
                        description = stringResource(R.string.common_copy_labelled, label),
                    )
                } else {
                    Spacer(Modifier.width(36.dp))
                }
            }
        }
    }
}

/**
 * Step-by-step explanation list. At most [MAX_VISIBLE_STEPS] steps are laid
 * out; any remainder is summarised by a trailing "… (N more)" line.
 */
@Composable
fun StepsCard(
    steps: List<String>,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.explain_steps_title),
    /**
     * True when the list is used inside a card. It is then a plain block
     * with a heading, so that it starts at the same edge as the rest of the
     * card's content instead of being a card inside a card.
     */
    nested: Boolean = false,
) {
    if (steps.isEmpty()) return
    val visible = steps.take(MAX_VISIBLE_STEPS)
    val hiddenCount = steps.size - visible.size
    val body: @Composable ColumnScope.() -> Unit = {
        visible.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    // 22-13: grow with font scale / wider fonts (was a
                    // fixed 20dp that wrapped "200." per character).
                    modifier = Modifier.widthIn(min = 20.dp),
                )
                Text(
                    step,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (hiddenCount > 0) {
            Text(
                pluralStringResource(R.plurals.common_more_count, hiddenCount, hiddenCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 30.dp),
            )
        }
    }
    if (nested) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(PanelGap)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            body()
        }
    } else {
        SectionCard(modifier, title = title) { body() }
    }
}

/** Formula with variable legend. */
@Composable
fun FormulaCard(
    formula: String,
    explanation: String,
    modifier: Modifier = Modifier,
    variables: List<Pair<String, String>> = emptyList(),
) {
    SectionCard(modifier, title = stringResource(R.string.explain_formula_title)) {
        FormulaText(formula)
        if (explanation.isNotBlank()) {
            Text(
                explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (variables.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            variables.forEach { (name, meaning) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        name,
                        style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        // 22-13: minimum only, so long names grow instead
                        // of squeezing/clipping at wide fonts/scales.
                        modifier = Modifier.widthIn(min = 70.dp),
                    )
                    Text(
                        meaning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
