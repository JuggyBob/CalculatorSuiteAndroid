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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One-shot calculator expression restore (27-F13), handed over when the
 * calculator is reopened from a History entry. [nonce] distinguishes
 * successive taps inside one process; the panel records the last nonce it
 * consumed in saved state, so returning to the calculator later (tab switch,
 * back) never re-applies an older restore over the user's newer edits.
 */
data class CalculatorExpressionRestore(val expression: String, val nonce: Long)

/** Pure consume-once decision for [CalculatorExpressionRestore]; JVM-testable. */
internal fun shouldApplyCalculatorRestore(
    expression: String?,
    nonce: Long,
    consumedNonce: Long,
): Boolean = !expression.isNullOrBlank() && nonce != 0L && nonce != consumedNonce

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
 * - 18-20: expression/memory/Ans/2nd-layer state is per panel instance.
 *   The Main and Scientific hosts each own a panel, so they do not share
 *   expr/memory/lastAnswer (angle/precision/separators come from shared
 *   settings). This per-surface behaviour is the documented intent here;
 *   hoisting session state to the app level is out of this slice's scope.
 *
 * @param scientific initial state of the scientific pad. The panel owns the
 *   saved toggle afterwards, so the `fx` chip works even when a host does not
 *   pass [onToggleScientific].
 * @param containerColor outer Surface color; the full-page calculator passes
 *   `MaterialTheme.colorScheme.background` so AMOLED stays #000000, while other
 *   hosts keep the default `surfaceContainerLow` container tone.
 * @param onRecord receives (expression, formatted result) on every "=".
 * @param restoreExpression optional one-shot expression to load on entry
 * (27-F13, History reopen); applied once per nonce, then ignored.
 */
@Composable
fun CalculatorPanel(
    modifier: Modifier = Modifier,
    scientific: Boolean = false,
    onToggleScientific: (() -> Unit)? = null,
    onCycleAngleMode: (() -> Unit)? = null,
    onRecord: (String, String) -> Unit = { _, _ -> },
    restoreExpression: CalculatorExpressionRestore? = null,
    onOpenHistory: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val fmt = rememberFmt()
    val settings = LocalSettings.current
    val haptic = LocalHapticFeedback.current
    val copy = rememberCopyAction()
    // Hoisted: the copy button's onClick is a plain (non-composable) lambda.
    val copyLabel = stringResource(R.string.calc_copy_label)
    val tooLargeText = stringResource(R.string.calc_preview_too_large)
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    // `expr` stays the string the engine consumes; `caret` travels with it so
    // function keys (notably the root template) insert at the cursor rather
    // than always appending. Both are saved across rotation.
    var expr by rememberSaveable { mutableStateOf("") }
    var caret by rememberSaveable { mutableStateOf(0) }
    // 18-13: the field's real selection and IME composition range, fed back
    // into the rebuilt TextFieldValue instead of collapsing to the caret on
    // every recomposition (which discarded shift-selections and restarted
    // IME composing regions while typing).
    var selStart by rememberSaveable { mutableStateOf(0) }
    var selEnd by rememberSaveable { mutableStateOf(0) }
    var compStart by remember { mutableStateOf(-1) }
    var compEnd by remember { mutableStateOf(-1) }
    // 18-11: last angle mode seen, so a change can drop committed/error state.
    var previousAngle by remember { mutableStateOf(settings.angleMode) }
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
    // 27-F13: last History restore nonce this panel consumed. Saved with the
    // panel state so re-entering the destination does not re-apply it.
    var consumedRestoreNonce by rememberSaveable { mutableStateOf(0L) }
    var showRootDialog by rememberSaveable { mutableStateOf(false) }
    var rootIndexInput by rememberSaveable {
        mutableStateOf(CalculatorKeyLogic.ROOT_DEFAULT_INDEX.toString())
    }


    fun tap() {
        if (settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun setField(text: String, caretPosition: Int = text.length) {
        val position = caretPosition.coerceIn(0, text.length)
        expr = text
        caret = position
        // Programmatic edits collapse the selection (18-13) and end any IME
        // composition; direct field edits preserve both via onValueChange.
        selStart = position
        selEnd = position
        compStart = -1
        compEnd = -1
    }

    /**
     * The value handed to [BasicTextField] carries the hoisted selection and
     * IME composition (18-13), including right after the root dialog inserts
     * `root(, n)`; the field must never silently collapse it to the end.
     */
    fun fieldValue(): TextFieldValue = TextFieldValue(
        text = expr,
        selection = TextRange(
            selStart.coerceIn(0, expr.length),
            selEnd.coerceIn(selStart.coerceIn(0, expr.length), expr.length),
        ),
        composition = if (compStart in 0..expr.length && compEnd >= compStart) {
            TextRange(compStart, compEnd.coerceAtMost(expr.length))
        } else {
            null
        },
    )

    fun clearTransientAfterInput() {
        justEvaluated = false
        committed = null
        // 18-2: also drop the copyable committed value, or Copy keeps copying
        // the old answer after ±/⌫/any edit. Callers capture committedCopy
        // (inputPoint) before routing through here, so this cannot lose it.
        committedCopy = null
        errorText = null
        errorL10n = null
    }

    // 27-F13: load a History expression exactly once per handoff nonce.
    // setField also collapses any restored selection; clearing the transient
    // committed/error state stops the previous result showing over the
    // restored expression. Nothing is auto-evaluated or re-recorded.
    LaunchedEffect(restoreExpression?.nonce) {
        val request = restoreExpression
        if (request != null &&
            shouldApplyCalculatorRestore(request.expression, request.nonce, consumedRestoreNonce)
        ) {
            consumedRestoreNonce = request.nonce
            setField(request.expression)
            clearTransientAfterInput()
        }
    }

    /** Where a keypad insertion starts: after the committed result, or over the field selection (18-13). */
    fun inputPoint(): Triple<String, Int, Int> = if (justEvaluated && committedCopy != null) {
        val base = committedCopy!!
        Triple(base, base.length, base.length)
    } else {
        val from = selStart.coerceIn(0, expr.length)
        Triple(expr, from, selEnd.coerceIn(from, expr.length))
    }

    fun applyEdit(edit: CalculatorKeyLogic.Edit) {
        setField(edit.text, edit.caret)
        clearTransientAfterInput()
    }

    fun append(text: String) {
        // Keypad digits/functions respect the caret/selection carried by the
        // field. The old `base + text` always appended, so typing after the
        // long-press root template produced `root(, 4)16` instead of
        // `root(16, 4)`. Function snippets pair their closing paren (18-15).
        val (base, start, end) = inputPoint()
        applyEdit(CalculatorKeyLogic.pairedInsert(base, start, end, text))
    }

    /** 18-15: `)` steps over an existing auto-paired paren instead of doubling it. */
    fun appendCloseParen() {
        val (base, start, end) = inputPoint()
        applyEdit(CalculatorKeyLogic.closeParen(base, start, end))
    }

    /** 18-12: `e` after a value inserts `×e`, never the `2e3` notation token. */
    fun appendEuler() {
        val (base, start, end) = inputPoint()
        val snippet = CalculatorKeyLogic.eulerSnippet(base.getOrNull(start - 1))
        applyEdit(CalculatorKeyLogic.insert(base, start, end, snippet))
    }

    fun clearAll() {
        setField("")
        committed = null
        committedCopy = null
        justEvaluated = false
        errorText = null
        errorL10n = null
        // lastAnswer deliberately survives AC, like on a physical calculator;
        // Ans on a blank field inserts it (18-6).
    }

    fun evaluate() {
        // 18-17: a repeated "=" on an already-committed result neither
        // re-evaluates nor records a duplicate history row.
        if (!CalculatorUiLogic.shouldRecordHistory(justEvaluated, committed)) return
        when (val result = ExpressionEngine.evaluate(expr, settings.angleMode)) {
            is CalcResult.Ok -> {
                val rendered = fmt.num(result.value.value, precision = maxOf(fmt.precision, 10))
                committed = (if (result.value.exact) "" else "≈ ") + rendered
                committedCopy = Num.formatForCopy(result.value.value)
                lastAnswer = committedCopy
                justEvaluated = true
                errorText = null
                errorL10n = null
                // Record exactly what is displayed, ≈ marker included (18-17).
                onRecord(expr, committed ?: rendered)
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
        // 18-1: after '=', ± negates the committed result itself, not the
        // last operand of the old expression.
        if (justEvaluated && committedCopy != null) {
            val committedValue = Num.parseOrNull(committedCopy.orEmpty())
            if (committedValue != null) {
                val plain = committedValue.negate().stripTrailingZeros().toPlainString()
                setField("−" + plain.removePrefix("-"))
                clearTransientAfterInput()
                return
            }
        }
        val pos = selEnd.coerceIn(0, expr.length)
        if (expr.isEmpty() || pos == 0) {
            applyEdit(CalculatorKeyLogic.insertAtCaret(expr, pos, "−"))
            return
        }
        fun parenOperandStart(closePos: Int): Int {
            var depth = 0
            var i = closePos
            while (i >= 0) {
                val ch = expr[i]
                if (ch == ')') depth++ else if (ch == '(') {
                    depth--
                    if (depth == 0) break
                }
                i--
            }
            var s = if (i < 0) 0 else i
            while (s > 0 && expr[s - 1].isLetter()) s--
            return s
        }
        fun isUnaryMinusAt(minusIdx: Int): Boolean {
            if (minusIdx <= 0) return minusIdx == 0
            val prev = expr[minusIdx - 1]
            return prev in "+−-×÷*/%^,(=" || prev.isWhitespace()
        }
        // Operand ending at the caret (18-1: the old code always edited the
        // string end, ignored the caret, and mistook a binary minus for a sign).
        var start = pos
        val last = expr[pos - 1]
        when {
            last.isDigit() || last == '.' || last == ',' -> {
                while (start > 0 && (expr[start - 1].isDigit() || expr[start - 1] == '.' || expr[start - 1] == ',')) start--
            }
            last == ')' -> start = parenOperandStart(pos - 1)
            last == '%' || last == '!' -> {
                val beforePostfix = expr.getOrNull(pos - 2)
                start = when {
                    beforePostfix != null && (beforePostfix.isDigit() || beforePostfix == '.' || beforePostfix == ',') -> {
                        var s = pos - 1
                        while (s > 0 && (expr[s - 1].isDigit() || expr[s - 1] == '.' || expr[s - 1] == ',')) s--
                        s
                    }
                    beforePostfix == ')' -> parenOperandStart(pos - 2)
                    else -> {
                        var s = pos - 1
                        while (s > 0 && expr[s - 1].isLetter()) s--
                        s
                    }
                }
            }
            else -> {
                while (start > 0 && expr[start - 1].isLetter()) start--
                if (start == pos) {
                    applyEdit(CalculatorKeyLogic.insertAtCaret(expr, pos, "−"))
                    return
                }
            }
        }
        if (start == pos) {
            applyEdit(CalculatorKeyLogic.insertAtCaret(expr, pos, "−"))
            return
        }
        val minusIdx = start - 1
        val hasUnaryMinus = minusIdx >= 0 &&
            (expr[minusIdx] == '−' || expr[minusIdx] == '-') && isUnaryMinusAt(minusIdx)
        if (hasUnaryMinus) {
            setField(expr.removeRange(minusIdx, minusIdx + 1), pos - 1)
        } else {
            setField(expr.substring(0, start) + "−" + expr.substring(start), pos + 1)
        }
        clearTransientAfterInput()
    }

    fun insertRoot(index: Int?) {
        val (base, start, end) = inputPoint()
        applyEdit(CalculatorKeyLogic.root(base, start, end, index))
    }

    /**
     * 18-5: insert a recalled value (Ans/MR) without digit merging or sign
     * flips. After a value-ending character an explicit ×(value) is inserted;
     * a negative value is parenthesised; after '=' with a committed result the
     * value starts a fresh entry instead of concatenating onto the result.
     */
    fun insertValueLiteral(rawValue: String) {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return
        val value = if (trimmed.startsWith("-")) "−" + trimmed.substring(1) else trimmed
        if (justEvaluated && committedCopy != null) {
            setField(value)
            clearTransientAfterInput()
            return
        }
        val from = selStart.coerceIn(0, expr.length)
        val to = selEnd.coerceIn(from, expr.length)
        val left = expr.getOrNull(from - 1)
        val right = expr.getOrNull(to)
        val leftEndsValue = left != null &&
            (left.isDigit() || left == '.' || left == ')' || left == '%' || left == '!')
        val rightStartsValue = right != null &&
            (right.isDigit() || right == '.' || right == '(' || right.isLetter())
        val snippet = when {
            leftEndsValue -> "×($value)"
            value.startsWith("−") || rightStartsValue -> "($value)"
            else -> value
        }
        applyEdit(CalculatorKeyLogic.insert(expr, from, to, snippet))
    }

    fun insertAns() {
        // 18-6: Ans inserts the last answer even on a blank field (its label
        // promises it); with none yet it inserts 0. After an error it inserts
        // at the caret instead of replacing the expression being debugged —
        // insertValueLiteral only replaces when a result was committed.
        insertValueLiteral(CalculatorUiLogic.answerFor(lastAnswer))
    }

    /**
     * Value M+/M− add: the committed result when just evaluated (18-11, so
     * the number added is the number displayed), else the current expression
     * evaluated at the current angle.
     */
    fun memoryAddend(): BigDecimal? =
        if (justEvaluated && committedCopy != null) {
            CalculatorUiLogic.parseMemory(committedCopy) ?: evaluateQuiet(expr, settings.angleMode)
        } else {
            evaluateQuiet(expr, settings.angleMode)
        }

    fun addToMemory(subtract: Boolean) {
        val addend = memoryAddend()
        if (addend == null) {
            // 18-18: surface the evaluation error instead of silently doing
            // nothing (the haptic already fired). No commit, no history.
            when (val r = ExpressionEngine.evaluate(expr, settings.angleMode)) {
                is CalcResult.Err -> {
                    committed = null
                    committedCopy = null
                    justEvaluated = false
                    errorText = r.error.message
                    errorL10n = r.error.l10n
                }
                is CalcResult.Ok -> Unit
            }
            return
        }
        val base = CalculatorUiLogic.parseMemory(memory) ?: BigDecimal.ZERO
        val updated = if (subtract) base.subtract(addend) else base.add(addend)
        // 18-10: store bounded (rounded, engineering form), never a plain dump.
        memory = CalculatorUiLogic.formatMemory(updated)
    }

    fun handleLongKey(key: CalcKey) {
        tap()
        if (key.id == "root") {
            rootIndexInput = CalculatorKeyLogic.ROOT_DEFAULT_INDEX.toString()
            showRootDialog = true
        }
    }

    /** Decimal edit at the insertion point (committed result after "="), or null when rejected (18-4). */
    fun decimalEditOrNull(): CalculatorKeyLogic.Edit? {
        val (base, start, end) = inputPoint()
        return CalculatorKeyLogic.decimal(base, start, end)
    }

    fun handleKey(key: CalcKey) {
        // Dead presses (blank/repeated "=", rejected decimal, backspace with
        // nothing to delete) must not fire haptics for doing nothing (18-3/4/17).
        if (key.action == "equals" &&
            (expr.isBlank() || !CalculatorUiLogic.shouldRecordHistory(justEvaluated, committed))
        ) return
        if (key.action == "decimal" && decimalEditOrNull() == null) return
        if (key.action == "backspace" && !(justEvaluated && committedCopy != null) &&
            CalculatorKeyLogic.backspace(expr, selStart, selEnd) == null
        ) return
        tap()
        val wasSecond = second
        when (key.action) {
            "clear" -> clearAll()
            "backspace" -> {
                // 18-3: after a successful "=" ⌫ clears (existing convention);
                // after an error, or mid-expression, it deletes left of the
                // caret / the selection and never wipes the expression.
                if (justEvaluated && committedCopy != null) {
                    clearAll()
                } else {
                    CalculatorKeyLogic.backspace(expr, selStart, selEnd)?.let {
                        setField(it.text, it.caret)
                        committed = null
                        committedCopy = null
                        justEvaluated = false
                        errorText = null
                        errorL10n = null
                    }
                }
            }
            "sign" -> toggleSign()
            "equals" -> if (expr.isNotBlank()) evaluate()
            "decimal" -> decimalEditOrNull()?.let { applyEdit(it) }
            "second" -> second = !second
            "root" -> insertRoot(null)
            "ans" -> insertAns()
            "euler" -> appendEuler()
            else -> if (key.id == "paren_right") appendCloseParen() else append(key.insert)
        }
        // 18-16: a second-layer function press unlatches back to the 1st layer.
        if (CalculatorKeyLogic.shouldUnlatchSecond(key.id, wasSecond)) second = false
    }

    // 18-11: cycling DEG/RAD/GRAD drops the committed result and error that
    // were computed in the old mode; the preview (below) then recomputes the
    // expression at the new angle instead of leaving a stale value on screen.
    LaunchedEffect(settings.angleMode) {
        if (previousAngle != settings.angleMode) {
            previousAngle = settings.angleMode
            committed = null
            committedCopy = null
            justEvaluated = false
            errorText = null
            errorL10n = null
        }
    }

    // 18-14: cheap expressions evaluate synchronously in composition so the
    // preview lands in the same frame as the keystroke (no blank gap, no
    // stale value). Expensive ones (long, power, factorial) keep the async
    // tagged-snapshot path below; LaunchedEffect cancels pending work when
    // expr/settings change.
    fun computePreview(): String? = when (val r = ExpressionEngine.evaluate(expr, settings.angleMode)) {
        is CalcResult.Ok -> (if (r.value.exact) "" else "≈ ") +
            fmt.num(r.value.value, precision = maxOf(fmt.precision, 10))
        is CalcResult.Err -> CalculatorUiLogic.overflowPreviewText(r.error.kind, tooLargeText)
    }

    val syncPreview: String? = remember(
        expr,
        settings.angleMode,
        settings.precision,
        settings.grouping,
        settings.thousandsSeparator,
        committed,
    ) {
        if (committed == null &&
            CalculatorUiLogic.shouldPreview(expr, committed) &&
            CalculatorUiLogic.isCheapForSyncPreview(expr)
        ) {
            computePreview()
        } else {
            null
        }
    }
    var lastSyncPreview by remember { mutableStateOf<String?>(null) }
    SideEffect {
        if (syncPreview != null) lastSyncPreview = syncPreview
    }

    // Preview tagged with the expression it was computed for (see previewToShow).
    var livePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(
        expr,
        settings.angleMode,
        settings.precision,
        settings.grouping,
        settings.thousandsSeparator,
        committed,
        fmt,
    ) {
        if (!CalculatorUiLogic.shouldPreview(expr, committed)) {
            livePreview = null
        } else if (!CalculatorUiLogic.isCheapForSyncPreview(expr)) {
            val computed = withContext(Dispatchers.Default) { computePreview() }
            // Incomplete expressions (trailing operator, open parenthesis)
            // keep the last good preview rather than flickering it away
            // between keystrokes; a complete-but-invalid one clears it.
            if (computed != null) {
                livePreview = expr to computed
            } else if (!CalculatorUiLogic.isIncompleteExpression(expr)) {
                livePreview = null
            }
        }
    }

    val scientificRows: List<List<CalcKey>> = remember(second) { CalculatorKeymap.scientificRows(second) }
    // 18-4: the decimal key face matches the inserted engine-syntax "."
    // (expression numbers always use "."; a locale "," is an argument
    // separator to the parser, so inserting it would break DE entry).
    val basicRows: List<List<CalcKey>> = remember { CalculatorKeymap.basicRows(".") }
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
                // 18-9: shrink the viewport for the IME here (MainScreen has no
                // imePadding of its own; the Scientific scaffold consumes the
                // inset already, making this a no-op there).
                .imePadding()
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
                    // 18-10: bounded share of the toolbar row, ellipsis floor
                    // instead of clipping whatever the chips leave behind.
                    Text(
                        "M $memory",
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        textAlign = TextAlign.End,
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

            // 18-9: everything below the toolbar lives in a viewport that
            // scrolls when the content is taller than the window (split
            // screen, small phones, IME open, fx rows open at a large font
            // scale), so the bottom rows including = stay reachable by
            // scrolling instead of being laid out past the bounds and
            // clipped. When the content fits, Arrangement.Bottom packs it
            // against the bottom of the viewport: the keypad stays pinned
            // to the bottom and the slack lives above the display, exactly
            // as the old weight spacer arranged it (a weight spacer has no
            // effect inside a scrollable column). Hosts that already scroll
            // (non-expanded Scientific) measure this panel with unbounded
            // height; there the inner scroll is omitted and the page scroll
            // owns the overflow.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val boundedHeight = maxHeight.value.isFinite()
                val panelScrollState = rememberScrollState()
                // Panel padding 12 + display padding 6 + field/answer inset 8,
                // on each side.
                val displayWidthPx = with(density) { (maxWidth - 52.dp).roundToPx() }
                val exprBaseSize = MaterialTheme.typography.headlineMedium.fontSize
                val answerBaseSize = MaterialTheme.typography.headlineLarge.fontSize
                // 18-7: shrink long expressions so all three lines stay visible
                // instead of the start scrolling out of the field, and shrink
                // the answer to a single line instead of wrapping mid-value.
                // Measured once per expression value (not per recomposition):
                // re-measuring a several-hundred-digit expression on every
                // frame made long-number typing pulse and drop frames.
                val numberStyle = LocalNumberTextStyle.current
                val exprFontScale = remember(expr, exprBaseSize, displayWidthPx, numberStyle) {
                    if (expr.length > CalculatorUiLogic.EXPRESSION_MEASURE_MIN_CHARS) {
                        val intrinsicPx = textMeasurer.measure(
                            expr,
                            numberStyle.copy(fontSize = exprBaseSize),
                        ).size.width
                        CalculatorUiLogic.fitFontScaleForLines(
                            intrinsicPx,
                            displayWidthPx,
                            CalculatorUiLogic.EXPRESSION_MAX_LINES,
                            CalculatorUiLogic.MIN_EXPRESSION_FONT_SCALE,
                        )
                    } else {
                        1f
                    }
                }
                val displayedPreview = syncPreview
                    ?: if (CalculatorUiLogic.isCheapForSyncPreview(expr) &&
                        CalculatorUiLogic.isIncompleteExpression(expr)
                    ) {
                        lastSyncPreview
                    } else {
                        CalculatorUiLogic.previewToShow(
                            expr,
                            livePreview?.first,
                            livePreview?.second,
                        )
                    }
                val answerShown = committed ?: displayedPreview
                val answerFontScale = remember(answerShown, answerBaseSize, displayWidthPx, numberStyle) {
                    if (answerShown.isNullOrEmpty()) {
                        1f
                    } else {
                        val intrinsicPx = textMeasurer.measure(
                            answerShown,
                            numberStyle.copy(
                                fontSize = answerBaseSize,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        ).size.width
                        CalculatorUiLogic.fitFontScale(
                            intrinsicPx,
                            displayWidthPx,
                            CalculatorUiLogic.MIN_ANSWER_FONT_SCALE,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (boundedHeight) Modifier.verticalScroll(panelScrollState) else Modifier)
                        .heightIn(min = if (boundedHeight) maxHeight else 0.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {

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
                        // 18-13: keep the field's selection and IME composition
                        // instead of collapsing to selection.min every frame.
                        expr = it.text
                        caret = it.selection.end
                        selStart = it.selection.min
                        selEnd = it.selection.max
                        compStart = it.composition?.start ?: -1
                        compEnd = it.composition?.end ?: -1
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
                        fontSize = exprBaseSize * exprFontScale,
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
                val answerText = committed ?: displayedPreview
                val answerVisible = CalculatorUiLogic.showAnswer(expr, committed, displayedPreview)
                // The answer slot always occupies its line (placeholder glyph
                // when hidden): preview appearing/disappearing must not shift
                // the expression above it.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = with(density) {
                                MaterialTheme.typography.headlineLarge.lineHeight.toDp()
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("calc_answer")
                        .then(
                            if (answerVisible) {
                                Modifier.semantics(mergeDescendants = true) {
                                    contentDescription = "$answerLabel, ${answerText ?: ""}"
                                }
                            } else {
                                Modifier.clearAndSetSemantics { }
                            },
                        ),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = if (answerVisible) (answerText ?: "") else "\u00A0",
                        style = LocalNumberTextStyle.current.copy(
                            fontSize = answerBaseSize * answerFontScale,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (answerVisible) answerColor else Color.Transparent,
                            // 18-7: one shrink-to-fit line, never a wrap
                            // mid-value; ellipsis is the floor when even the
                            // minimum size cannot fit a very wide custom font
                            // at a large system font scale.
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                            textAlign = TextAlign.End,
                        )
                    }
                Text(
                    text = errorText?.let { localizedCalculatorError(errorL10n, it) ?: it }
                        ?: "\u00A0",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorText != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        Color.Transparent
                    },
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = with(density) {
                                MaterialTheme.typography.bodySmall.lineHeight.toDp()
                            },
                        )
                        .testTag("calc_error")
                        .then(
                            if (errorText == null) Modifier.clearAndSetSemantics { } else Modifier,
                        ),
                )
            }

            Spacer(Modifier.height(CalculatorUiLogic.DISPLAY_GAP_DP.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MemoryKey("MC", Modifier.weight(1f)) { tap(); memory = "0" }
                // 18-18: MR is disabled/dimmed while memory is empty ("0");
                // 18-10: recall goes through the bounded stored form.
                MemoryKey("MR", Modifier.weight(1f), enabled = memory != "0") {
                    tap()
                    CalculatorUiLogic.parseMemory(memory)?.let {
                        insertValueLiteral(CalculatorUiLogic.formatMemory(it))
                    }
                }
                // 18-18: M± need a value to add; blank field dims them.
                MemoryKey("M+", Modifier.weight(1f), enabled = expr.isNotBlank()) {
                    tap(); addToMemory(subtract = false)
                }
                MemoryKey("M−", Modifier.weight(1f), enabled = expr.isNotBlank()) {
                    tap(); addToMemory(subtract = true)
                }
            }

            // One animated gate for all three fx rows. The slack above the
            // display shrinks as these rows expand (the viewport packs its
            // content to the bottom), lifting the expression and answer
            // while the basic keypad stays bottom-anchored.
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
    val density = LocalDensity.current
    val keyTextMeasurer = rememberTextMeasurer()
    // One shape and one height for every key: the old 48 dp function keys sat
    // lower than the 50 dp digits, and the double-wide `2nd` broke the fx grid.
    // The radius is local to this panel; global theme shapes are untouched.
    val keyShape = RoundedCornerShape(14.dp)
    val ansDescription = stringResource(R.string.calc_ans_cd)
    // 18-21: the root key's existing content-description string, now wired.
    val rootDescription = stringResource(R.string.sci_root_cd)
    val tagged = modifier
        .testTag("calc_key_${key.id}")
        // The existing `calc_ans_cd` string was defined but unused, so Ans could
        // not be found by description. Keep the tag stable across layer flips.
        .then(
            if (key.action == "ans") Modifier.semantics { contentDescription = ansDescription }
            else if (key.id == "root") Modifier.semantics { contentDescription = rootDescription }
            else Modifier,
        )
    val height = CalculatorUiLogic.KEY_HEIGHT_DP.dp
    val content: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (key.label == "⌫") {
                Icon(
                    Icons.Filled.Backspace,
                    contentDescription = stringResource(R.string.calc_backspace_cd),
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                val baseSize = MaterialTheme.typography.titleMedium.fontSize
                val labelStyle = LocalNumberTextStyle.current.copy(
                    fontSize = baseSize,
                    fontWeight = if (key.kind == KeyKind.Equals) FontWeight.Bold else FontWeight.Medium,
                )
                // 18-8: shrink to fit instead of hard-clipping mid-glyph at
                // large font scales or with wide custom fonts; ellipsis is
                // the floor past the minimum size.
                val labelWidthPx = keyTextMeasurer.measure(key.label, labelStyle).size.width
                val labelAvailablePx = with(density) { (maxWidth - 8.dp).roundToPx() }
                val labelScale = CalculatorUiLogic.fitFontScale(
                    labelWidthPx,
                    labelAvailablePx,
                    CalculatorUiLogic.MIN_KEY_FONT_SCALE,
                )
                Text(
                    key.label,
                    style = labelStyle.copy(fontSize = baseSize * labelScale),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    textAlign = TextAlign.Center,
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
                .combinedClickable(
                    onClick = { onClick(key) },
                    onLongClick = onLongClick,
                    // 18-21: TalkBack announces the long-press action on ⁿ√.
                    onLongClickLabel = if (key.id == "root") rootDescription else null,
                ),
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
private fun MemoryKey(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.heightIn(min = CalculatorUiLogic.KEY_HEIGHT_DP.dp),
        shape = MaterialTheme.shapes.extraSmall,
        color = Color.Transparent,
        // 18-18: disabled keys do not fire; the label dims instead of the
        // key silently buzzing and doing nothing.
        onClick = { if (enabled) onClick() },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
        // 18 dp icon. Both chips share one minimum width so DEG / RAD / GRAD and fx
        // are the same size at normal font scales. The content is centred in that
        // width: with only a minimum width, the shorter DEG text stayed
        // left-aligned inside the pill.
        modifier = modifier
            // 18-8: the 64.dp minimum width lives on the inner Box (below),
            // not here. On the Surface it let the content Box's fillMaxWidth
            // expand the chip to the whole toolbar row, pushing the History
            // and scientific-toggle buttons offscreen (device-verified).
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
            // 18-8: minimum (not fixed) width so GRAD at a large font scale
            // grows the chip instead of clipping; the Box wraps its content
            // above 64.dp and centres it at every size.
            Modifier
                .widthIn(min = 64.dp)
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
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
