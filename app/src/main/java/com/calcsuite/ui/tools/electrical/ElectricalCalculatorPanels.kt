package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.electrical.CalculatorResult
import com.calcsuite.engine.electrical.ElectricalCalculators
import com.calcsuite.engine.electrical.ElectricalUnits
import com.calcsuite.ui.components.ActionButton
import com.calcsuite.ui.components.ActionRow
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.i18n.DeviceExplanationProse
import com.calcsuite.ui.i18n.localizedBandTokens
import com.calcsuite.ui.i18n.localizedDeviceString
import com.calcsuite.ui.i18n.localizedElectricalRowValue
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedText
import com.calcsuite.ui.tools.ToolArgs
import java.math.BigDecimal

/**
 * Resolve an electrical calculator error at the render seam.
 *
 * The colour-code band error already has a translated explanation key, so that
 * seam stays authoritative and no existing translation regresses. Every other
 * error goes through its additive carrier, with the canonical English message
 * as the fallback.
 */
@Composable
internal fun localizedElectricalError(error: CalcError): String {
    val known = DeviceExplanationProse.electricalError(error.message)
    if (known != null) return localizedText(known, error.message) ?: error.message
    return localizedEngineError(error.l10n, error.message) ?: error.message
}

/**
 * The result of a calculator, shown with the same sections as the circuit's
 * explanation.
 */
@Composable
fun CalculatorResultCard(result: CalculatorResult) {
    val l10n = remember(result) { ElectricalExplanationL10n.forCalculator(result) }
    val title = localizedText(l10n.title, result.title) ?: result.title
    val formula = localizedDeviceString(
        result.formula, DeviceExplanationProse::electricalFormula,
    )
    val rows = localizedElectricalRows(result.rows, l10n).map { (label, value) ->
        label to localizedElectricalRowValue(localizedBandTokens(value))
    }
    val meaning = rows.firstOrNull()?.let { (label, value) ->
        stringResource(R.string.explain_electrical_common_meaning, label, value)
    } ?: ""
    ResultCard(
        label = title,
        value = result.headline,
        caption = formula,
    )
    if (rows.isNotEmpty()) {
        SectionCard(title = stringResource(R.string.tools_electrical_values_title)) {
            for ((label, value) in rows) {
                com.calcsuite.ui.components.ResultRow(label = label, value = value)
            }
        }
    }
    ElectricalExplanationCards(
        value = result.headline,
        meaning = meaning,
        formula = formula,
        variables = result.variables,
        steps = result.steps,
        why = result.why,
        checkTitle = stringResource(R.string.tools_electrical_check_title),
        checks = result.checks,
        sectionsL10n = l10n,
    )
}

/**
 * A voltage divider.
 */
@Composable
fun DividerPanel(args: ToolArgs) {
    var voltage by rememberSaveable { mutableStateOf("12") }
    var top by rememberSaveable { mutableStateOf("10000") }
    var bottom by rememberSaveable { mutableStateOf("20000") }

    val v = Num.parseOrNull(voltage)
    val r1 = Num.parseOrNull(top)
    val r2 = Num.parseOrNull(bottom)
    val result = remember(v, r1, r2) {
        if (v == null || r1 == null || r2 == null) {
            null
        } else {
            ElectricalCalculators.voltageDivider(r1, r2, v)
        }
    }

    SectionCard(title = stringResource(R.string.tools_electrical_voltage_divider_title)) {
        NumberField(
            label = stringResource(R.string.tools_electrical_divider_input_voltage),
            value = voltage,
            onValueChange = { voltage = it },
        )
        NumberField(
            label = stringResource(R.string.tools_electrical_divider_top_resistor),
            value = top,
            onValueChange = { top = it },
        )
        NumberField(
            label = stringResource(R.string.tools_electrical_divider_bottom_resistor),
            value = bottom,
            onValueChange = { bottom = it },
        )
    }

    when (result) {
        null -> InfoNote(stringResource(R.string.tools_electrical_fill_values))
        is CalcResult.Err -> InfoNote(localizedElectricalError(result.error))
        is CalcResult.Ok -> CalculatorResultCard(result.value)
    }
}

/**
 * A current divider.
 */
@Composable
fun CurrentDividerPanel(args: ToolArgs) {
    var current by rememberSaveable { mutableStateOf("0.18") }
    var first by rememberSaveable { mutableStateOf("100") }
    var second by rememberSaveable { mutableStateOf("200") }

    val i = Num.parseOrNull(current)
    val r1 = Num.parseOrNull(first)
    val r2 = Num.parseOrNull(second)
    val result = remember(i, r1, r2) {
        if (i == null || r1 == null || r2 == null) {
            null
        } else {
            ElectricalCalculators.currentDivider(r1, r2, i)
        }
    }

    SectionCard(title = stringResource(R.string.tools_electrical_current_divider_title)) {
        NumberField(
            label = stringResource(R.string.tools_electrical_current_divider_total),
            value = current,
            onValueChange = { current = it },
        )
        NumberField(
            label = stringResource(R.string.tools_electrical_current_divider_first),
            value = first,
            onValueChange = { first = it },
        )
        NumberField(
            label = stringResource(R.string.tools_electrical_current_divider_second),
            value = second,
            onValueChange = { second = it },
        )
    }

    when (result) {
        null -> InfoNote(stringResource(R.string.tools_electrical_fill_values))
        is CalcResult.Err -> InfoNote(localizedElectricalError(result.error))
        is CalcResult.Ok -> CalculatorResultCard(result.value)
    }
}
