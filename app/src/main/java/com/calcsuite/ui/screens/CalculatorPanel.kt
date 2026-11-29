package com.calcsuite.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.Num
import com.calcsuite.ui.i18n.localizedCalculatorError
import com.calcsuite.expr.AngleMode
import com.calcsuite.expr.ExpressionEngine
import com.calcsuite.ui.components.LocalSettings
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.theme.LocalNumberTextStyle
import java.math.BigDecimal

/**
 * The standard / scientific calculator used by the main screen (standard pad
 * with an expandable scientific pad) and by the dedicated scientific screen.
 *
 * [containerColor] lets the full-page calculator pass `background` so AMOLED
 * stays #000000; other hosts keep the default container tone.
 *
 * Behaviour notes:
 * - Expressions are evaluated by [ExpressionEngine] (decimal arithmetic).
 * - `%` follows the everyday convention `200 + 10% = 220`.
 * - After "=" the next digit/function starts a new expression from the result.
 *
 * @param scientific initial state of the scientific pad. The panel owns the
 *   saved toggle afterwards, so the `fx` chip works even when a host does not
 *   pass [onToggleScientific].
 * @param containerColor outer Surface color; the full-page calculator passes
 *   `MaterialTheme.colorScheme.background` so AMOLED stays #000000, while other
 *   hosts keep the default `surfaceContainerLow` container tone.
 * @param onRecord receives (expression, formatted result) on every "=".
 */
@Composable
fun CalculatorPanel(
    modifier: Modifier = Modifier,
    scientific: Boolean = false,
    onToggleScientific: (() -> Unit)? = null,
    onCycleAngleMode: (() -> Unit)? = null,
    onRecord: (String, String) -> Unit = { _, _ -> },
    onOpenHistory: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val fmt = rememberFmt()
    val settings = LocalSettings.current
    val haptic = LocalHapticFeedback.current
    val copy = rememberCopyAction()
    // Hoisted: the copy button's onClick is a plain (non-composable) lambda.
    val copyLabel = stringResource(R.string.calc_copy_label)

    // `expr` stays the string the engine consumes; `caret` travels with it so
    // function keys (notably the root template) insert at the cursor rather
    // than always appending. Both are saved across rotation.
    var expr by rememberSaveable { mutableStateOf("") }
    var caret by rememberSaveable { mutableStateOf(0) }
    var committed by rememberSaveable { mutableStateOf<String?>(null) }
    var committedCopy by rememberSaveable { mutableStateOf<String?>(null) }
    var justEvaluated by rememberSaveable { mutableStateOf(false) }
    // Error state is transient: the saved expression is enough to recompute it.
    // Saving only the English fallback across Activity recreation (language changes
    // call recreate()) would show that stale fallback because errorL10n is in-memory.
    var errorText by remember { mutableStateOf<String?>(null) }
    var errorL10n by remember { mutableStateOf<EngineErrorMessage?>(null) }
    var second by rememberSaveable { mutableStateOf(false) }
    var memory by rememberSaveable { mutableStateOf("0") }
    var sciVisible by rememberSaveable {
        mutableStateOf(CalculatorKeyLogic.initialScientificVisible(scientific))
    }
    var lastAnswer by rememberSaveable { mutableStateOf<String?>(null) }
    var showRootDialog by rememberSaveable { mutableStateOf(false) }
    var rootIndexInput by rememberSaveable {
        mutableStateOf(CalculatorKeyLogic.ROOT_DEFAULT_INDEX.toString())
    }

    fun tap() {
        if (settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun setField(text: String, caretPosition: Int = text.length) {
        expr = text
        caret = caretPosition.coerceIn(0, text.length)
    }

    /**
     * The value handed to [BasicTextField] always carries the hoisted caret as
     * its collapsed selection, including right after the root dialog inserts
     * `root(, n)`; the field must never silently move it back to the end.
     */
    fun fieldValue(): TextFieldValue =
        TextFieldValue(expr, TextRange(caret.coerceIn(0, expr.length)))

    fun clearTransientAfterInput() {
        justEvaluated = false
        committed = null
        errorText = null
        errorL10n = null
    }

    /** Where a keypad insertion starts: after the committed result, or at the caret. */
    fun inputPoint(): Triple<String, Int, Int> = if (justEvaluated && committedCopy != null) {
        val base = committedCopy!!
        Triple(base, base.length, base.length)
    } else {
        val position = caret.coerceIn(0, expr.length)
        Triple(expr, position, position)
    }

    fun applyEdit(edit: CalculatorKeyLogic.Edit) {
        setField(edit.text, edit.caret)
        clearTransientAfterInput()
    }

    fun append(text: String) {
        // Keypad digits/functions respect the caret carried by the field. The
        // old `base + text` always appended, so typing after the long-press
        // root template produced `root(, 4)16` instead of `root(16, 4)`.
        val (base, start, _) = inputPoint()
        applyEdit(CalculatorKeyLogic.insertAtCaret(base, start, text))
    }

    fun clearAll() {
        setField("")
        committed = null
        committedCopy = null
        justEvaluated = false
        errorText = null
        errorL10n = null
        // lastAnswer deliberately survives AC, like on a physical calculator.
        // The blank-field Ans rule in CalculatorUiLogic keeps that stale value
        // from being inserted into an empty expression.
    }

    fun evaluate() {
        when (val result = ExpressionEngine.evaluate(expr, settings.angleMode)) {
            is CalcResult.Ok -> {
                val rendered = fmt.num(result.value.value, precision = maxOf(fmt.precision, 10))
                committed = (if (result.value.exact) "" else "≈ ") + rendered
                committedCopy = Num.formatForCopy(result.value.value)
                lastAnswer = committedCopy
                justEvaluated = true
                errorText = null
                errorL10n = null
                onRecord(expr, rendered)
            }
            is CalcResult.Err -> {
                committed = null
                committedCopy = null
                errorText = result.error.message
                errorL10n = result.error.l10n
                justEvaluated = true
            }
        }
    }

    fun toggleSign() {
        val trimmed = expr.trimEnd()
        if (trimmed.isEmpty()) {
            append("−")
            return
        }
        val match = Regex("(\\d+\\.?\\d*|\\d*\\.?\\d+)$").find(trimmed)
        if (match == null) {
            append("−")
            return
        }
        val before = trimmed.substring(0, match.range.first)
        val number = match.value
        setField(if (before.endsWith("−")) before.dropLast(1) + number else before + "−" + number)
        justEvaluated = false
        committed = null
    }

    fun insertRoot(index: Int?) {
        val (base, start, end) = inputPoint()
        applyEdit(CalculatorKeyLogic.root(base, start, end, index))
    }

    fun insertAns() {
        // Blank field with no just-evaluated result inserts `0`, never a stale
        // previous answer; every other case keeps the existing Ans behaviour.
        val answer = CalculatorUiLogic.answerFor(expr, lastAnswer, justEvaluated)
        val position = caret.coerceIn(0, expr.length)
        applyEdit(
            CalculatorKeyLogic.answer(
                text = expr,
                start = position,
                end = position,
                answer = answer,
                replaceAll = justEvaluated,
            ),
        )
    }

    fun handleLongKey(key: CalcKey) {
        tap()
        if (key.id == "root") {
            rootIndexInput = CalculatorKeyLogic.ROOT_DEFAULT_INDEX.toString()
            showRootDialog = true
        }
    }

    fun handleKey(key: CalcKey) {
        tap()
        when (key.action) {
            "clear" -> clearAll()
            "backspace" -> {
                if (justEvaluated) clearAll()
                else setField(expr.dropLast(1))
                errorText = null
                errorL10n = null
            }
            "sign" -> toggleSign()
            "equals" -> if (expr.isNotBlank()) evaluate()
            "second" -> second = !second
            "decimal" -> {
                val tail = Regex("[0-9.]*$").find(expr)?.value ?: ""
                if (!tail.contains('.')) append(".")
            }
            "root" -> insertRoot(null)
            "ans" -> insertAns()
            else -> append(key.insert)
        }
    }

    val livePreview: String? = remember(
        expr,
        settings.angleMode,
        settings.precision,
        settings.grouping,
        settings.thousandsSeparator,
        committed,
    ) {
        if (expr.isBlank() || committed != null) {
            null
        } else {
            when (val r = ExpressionEngine.evaluate(expr, settings.angleMode)) {
                is CalcResult.Ok -> (if (r.value.exact) "" else "≈ ") +
                    fmt.num(r.value.value, precision = maxOf(fmt.precision, 10))
                is CalcResult.Err -> null
            }
        }
    }

    val scientificRows: List<List<CalcKey>> = CalculatorKeymap.scientificRows(second)
    val basicRows: List<List<CalcKey>> = CalculatorKeymap.basicRows(fmt.decimalSeparator.toString())
    val parsedRootIndex = CalculatorKeyLogic.parseRootIndex(rootIndexInput)

    if (showRootDialog) {
        AlertDialog(
            onDismissRequest = { showRootDialog = false },
            modifier = Modifier.testTag("root_index_dialog"),
            title = { Text(stringResource(R.string.sci_root_dialog_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = rootIndexInput,
                        onValueChange = { rootIndexInput = it },
                        label = { Text(stringResource(R.string.sci_root_index_label)) },
                        singleLine = true,
                        isError = rootIndexInput.isNotBlank() && parsedRootIndex == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("root_index_field"),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.sci_root_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        parsedRootIndex?.let { insertRoot(it) }
                        showRootDialog = false
                    },
                    enabled = parsedRootIndex != null,
                    modifier = Modifier.testTag("root_insert_button"),
                ) {
                    Text(stringResource(R.string.sci_root_insert))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRootDialog = false },
                    modifier = Modifier.testTag("root_cancel_button"),
                ) {
                    Text(stringResource(R.string.sci_root_cancel))
                }
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                // 4.dp at the top: the page already applies the camera/status safe inset,
                // and the toolbar must sit at the same height as the Tools/Settings titles.
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(
                    text = when (settings.angleMode) {
                        AngleMode.DEG -> "DEG"
                        AngleMode.RAD -> "RAD"
                        AngleMode.GRAD -> "GRAD"
                    },
                    onClick = { tap(); onCycleAngleMode?.invoke() },
                    testTag = "calc_angle_chip",
                )
                // 8.dp: was 6.dp and read as cramped between the DEG / fx chips
                Spacer(Modifier.width(8.dp))
                StatusChip(
                    text = "fx",
                    selected = sciVisible,
                    onClick = {
                        tap()
                        sciVisible = CalculatorKeyLogic.toggleScientific(sciVisible)
                        onToggleScientific?.invoke()
                    },
                    icon = true,
                    contentDescription = stringResource(R.string.calc_fx_cd),
                    testTag = "calc_fx_chip",
                )
                Spacer(Modifier.weight(1f))
                if (memory != "0") {
                    Text(
                        "M $memory",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = { onOpenHistory?.invoke() },
                    // No fixed size => keeps the default 48.dp touch target; CircleShape rounds its background
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                    enabled = onOpenHistory != null,
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = stringResource(R.string.calc_history_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                // The two circles used to touch edge to edge; a real gap keeps their
                // borders visually separate without shrinking their touch targets.
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        tap()
                        val toCopy = committedCopy ?: expr
                        if (toCopy.isNotBlank()) copy(toCopy, copyLabel)
                    },
                    // Circular background on the default 48.dp IconButton target (was a square 32.dp)
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                    enabled = committedCopy != null || expr.isNotBlank(),
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.calc_copy_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // The slack lives *above* the display, not below it: the keypad stays
            // pinned to the bottom while the expression/answer block sits right
            // on top of it. As the fx rows expand this spacer shrinks frame by
            // frame, so the display slides upward instead of standing still.
            Spacer(Modifier.weight(1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(
                        y = animateDpAsState(
                            targetValue = if (sciVisible) (-CalculatorUiLogic.DISPLAY_LIFT_DP).dp else 0.dp,
                            label = "calcDisplayLift",
                        ).value,
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.End,
            ) {
                BasicTextField(
                    value = fieldValue(),
                    onValueChange = {
                        expr = it.text
                        caret = it.selection.min
                        committed = null
                        committedCopy = null
                        justEvaluated = false
                        errorText = null
                        errorL10n = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("calc_expr_field"),
                    textStyle = LocalNumberTextStyle.current.copy(
                        fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    maxLines = 3,
                    decorationBox = { innerTextField ->
                        // BasicTextField requires innerTextField() to be called exactly
                        // once, in every state. Without it the text node, caret and IME
                        // layout disappear while the expression is empty, so typing
                        // from a keyboard does nothing. Draw the zero as a placeholder
                        // behind the real field instead of replacing the field.
                        //
                        // The framework-owned inner node measures itself to the glyph
                        // width (~550 px for a long expression). A fillMaxWidth Box
                        // alone still leaves that node left-anchored, so TextAlign.End
                        // only right-aligns glyphs inside the narrow node. Force the
                        // node to measure at the full box width with a Layout, then
                        // end-anchor it as well: the paragraph lays every line out at
                        // the final width and the glyph edge sits at the far right.
                        // The 8.dp inset is the answer's inset, so expression and
                        // preview stop at the same x on screen.
                        val inner: @Composable (Modifier) -> Unit = { innerModifier ->
                            Layout(
                                modifier = innerModifier,
                                content = {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                        innerTextField()
                                    }
                                },
                            ) { measurables, constraints ->
                                val placeable = measurables.first().measure(
                                    constraints.copy(minWidth = constraints.maxWidth),
                                )
                                layout(constraints.maxWidth, placeable.height) {
                                    placeable.placeRelative(0, 0)
                                }
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            if (expr.isEmpty()) {
                                Text(
                                    "0",
                                    style = LocalNumberTextStyle.current.copy(
                                        fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.End,
                                )
                            }
                            inner(Modifier.fillMaxWidth())
                        }
                    },
                )
                // "=" only changes the answer's text colour. No container flash,
                // scale or offset: the preview keeps its exact position and size.
                val answerColor = if (committed != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
                val answerLabel = stringResource(R.string.calc_answer_cd)
                val answerText = committed ?: livePreview
                if (CalculatorUiLogic.showAnswer(expr, committed, livePreview)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("calc_answer")
                            .semantics(mergeDescendants = true) {
                                contentDescription = "$answerLabel, ${answerText ?: ""}"
                            },
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            text = answerText ?: "",
                            style = LocalNumberTextStyle.current.copy(
                                fontSize = MaterialTheme.typography.headlineLarge.fontSize,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = answerColor,
                            maxLines = 2,
                            textAlign = TextAlign.End,
                        )
                    }
                }
                if (errorText != null) {
                    Text(
                        localizedCalculatorError(errorL10n, errorText!!) ?: errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().testTag("calc_error"),
                    )
                }
            }

            Spacer(Modifier.height(CalculatorUiLogic.DISPLAY_GAP_DP.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MemoryKey("MC", Modifier.weight(1f)) { tap(); memory = "0" }
                MemoryKey("MR", Modifier.weight(1f)) { tap(); if (memory != "0") append(memory) }
                MemoryKey("M+", Modifier.weight(1f)) {
                    tap()
                    evaluateQuiet(expr, settings.angleMode)?.let {
                        memory = (Num.parseOrNull(memory) ?: BigDecimal.ZERO).add(it).stripTrailingZeros().toPlainString()
                    }
                }
                MemoryKey("M−", Modifier.weight(1f)) {
                    tap()
                    evaluateQuiet(expr, settings.angleMode)?.let {
                        memory = (Num.parseOrNull(memory) ?: BigDecimal.ZERO).subtract(it).stripTrailingZeros().toPlainString()
                    }
                }
            }

            // One animated gate for all three fx rows. The flexible spacer above
            // the display shrinks as these rows expand, lifting the expression
            // and answer while the basic keypad stays bottom-anchored.
            //
            // AnimatedVisibility sizes itself from its largest *direct* child and
            // places every direct child at (0,0). Emitting three sibling Rows here
            // therefore stacked them on top of each other: the gate was one row
            // tall and only the last row (√ x⁻¹ ⁿ√ Ans n! mod) was visible, making
            // 2nd unreachable. Wrap all rows in one Column with an explicit
            // min-height so the gate reserves the full 3-row block.
            AnimatedVisibility(
                visible = sciVisible,
                enter = fadeIn(animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS)) +
                    expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS),
                    ) +
                    slideInVertically(
                        initialOffsetY = { it / 4 },
                        animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS),
                    ),
                exit = fadeOut(animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS)) +
                    shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS),
                    ) +
                    slideOutVertically(
                        targetOffsetY = { it / 4 },
                        animationSpec = tween(CalculatorUiLogic.FX_ANIMATION_MS),
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = CalculatorUiLogic.FX_TOTAL_HEIGHT_DP.dp)
                        .testTag("calc_fx_rows"),
                ) {
                    scientificRows.forEachIndexed { index, row ->
                        CalcRow(
                            row,
                            ::handleKey,
                            ::handleLongKey,
                            secondLayer = second,
                            testTag = "calc_fx_row_$index",
                        )
                    }
                }
            }
            basicRows.forEach { row -> CalcRow(row, ::handleKey) }
        }
    }
}

private fun evaluateQuiet(expr: String, angle: AngleMode): BigDecimal? {
    if (expr.isBlank()) return null
    return when (val r = ExpressionEngine.evaluate(expr, angle)) {
        is CalcResult.Ok -> r.value.value
        is CalcResult.Err -> null
    }
}

@Composable
private fun CalcRow(
    row: List<CalcKey>,
    onKey: (CalcKey) -> Unit,
    onLongKey: (CalcKey) -> Unit = {},
    secondLayer: Boolean = false,
    testTag: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        row.forEach { key ->
            KeyButton(
                key,
                // Equal weights give every key one share of its row: no
                // double-wide `2nd`, no mixed heights, in either layer.
                Modifier.weight(1f),
                selected = secondLayer && key.id == "second",
                onClick = onKey,
                onLongClick = if (key.longPress) {
                    { onLongKey(key) }
                } else null,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyButton(
    key: CalcKey,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (CalcKey) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bg = when (key.kind) {
        KeyKind.Digit -> MaterialTheme.colorScheme.surfaceContainerHighest
        KeyKind.Operator -> MaterialTheme.colorScheme.secondaryContainer
        KeyKind.Function -> MaterialTheme.colorScheme.surfaceContainerHigh
        KeyKind.Equals -> MaterialTheme.colorScheme.primary
        KeyKind.Utility -> MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = when (key.kind) {
        KeyKind.Equals -> MaterialTheme.colorScheme.onPrimary
        KeyKind.Operator -> MaterialTheme.colorScheme.onSecondaryContainer
        KeyKind.Function -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    // One shape and one height for every key: the old 48 dp function keys sat
    // lower than the 50 dp digits, and the double-wide `2nd` broke the fx grid.
    // The radius is local to this panel; global theme shapes are untouched.
    val keyShape = RoundedCornerShape(14.dp)
    val ansDescription = stringResource(R.string.calc_ans_cd)
    val tagged = modifier
        .testTag("calc_key_${key.id}")
        // The existing `calc_ans_cd` string was defined but unused, so Ans could
        // not be found by description. Keep the tag stable across layer flips.
        .then(if (key.action == "ans") Modifier.semantics { contentDescription = ansDescription } else Modifier)
    val height = CalculatorUiLogic.KEY_HEIGHT_DP.dp
    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (key.label == "⌫") {
                Icon(
                    Icons.Filled.Backspace,
                    contentDescription = stringResource(R.string.calc_backspace_cd),
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    key.label,
                    style = LocalNumberTextStyle.current.copy(
                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                        fontWeight = if (key.kind == KeyKind.Equals) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
    val color = if (selected) MaterialTheme.colorScheme.primaryContainer else bg
    if (onLongClick != null) {
        Surface(
            // combinedClickable keeps the regular tap and adds the long press.
            modifier = tagged
                .heightIn(min = height)
                .combinedClickable(onClick = { onClick(key) }, onLongClick = onLongClick),
            shape = keyShape,
            color = color,
        ) { content() }
    } else {
        Surface(
            // One 50.dp minimum on every key, above the 48.dp touch target.
            modifier = tagged.heightIn(min = height),
            shape = keyShape,
            color = color,
            onClick = { onClick(key) },
        ) { content() }
    }
}

@Composable
private fun MemoryKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.heightIn(min = CalculatorUiLogic.KEY_HEIGHT_DP.dp),
        shape = MaterialTheme.shapes.extraSmall,
        color = Color.Transparent,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: Boolean = false,
    contentDescription: String? = null,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val isSelected = selected
    val chipDescription = contentDescription
    Surface(
        // The fx chip is intrinsically wider than a text-only DEG chip because of its
        // 18 dp icon. Both chips share one fixed width so DEG / RAD / GRAD and fx are
        // exactly the same size. The content is centred in that width: with only a
        // minimum width, the shorter DEG text stayed left-aligned inside the pill.
        modifier = modifier
            .width(64.dp)
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            // The green tint used to be the only hint that scientific rows were
            // on. Expose the toggle state as semantics so TalkBack announces it
            // and UIAutomator can assert `selected="true"` instead of guessing
            // from the container colour.
            .semantics(mergeDescendants = true) {
                if (chipDescription != null) this.contentDescription = chipDescription
                this.selected = isSelected
            },
        // 10.dp: locally rounder chip; no edit to ui/theme/Shape.kt
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onClick,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (icon) {
                    Icon(
                        Icons.Filled.Functions,
                        contentDescription = contentDescription,
                        // 18.dp (was 14): larger glyph stays legible on AMOLED; tint remains theme-driven
                        modifier = Modifier.size(18.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
