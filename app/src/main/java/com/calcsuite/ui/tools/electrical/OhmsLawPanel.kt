package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.core.map
import com.calcsuite.engine.other.OhmsLawEngine
import com.calcsuite.engine.other.Quantity
import com.calcsuite.ui.components.Fmt
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.i18n.localizedOtherError
import com.calcsuite.ui.i18n.localizedOtherText
import com.calcsuite.ui.i18n.localizedQuantity
import com.calcsuite.ui.i18n.localizedText
import com.calcsuite.ui.tools.ToolArgs
import java.math.BigDecimal

/**
 * Ohm's law solver: pick any two of voltage, current, resistance and power,
 * enter their SI-prefixed values, and all four are reported.
 *
 * This is the calculator that was in the app before the circuit builder, kept
 * exactly as it was and now one of the calculators inside Electrical
 * Circuits.
 *
 * A small Canvas diagram shows the circuit quantities (voltage source,
 * resistor, current direction, power) and every relationship is listed in the
 * formula card. Degenerate combinations (zero resistance with voltage, an
 * inconsistent third value, underdetermined pairs) are reported by the engine.
 */
@Composable
fun OhmsLawPanel(args: ToolArgs) {
    val fmt = rememberFmt()

    var q1 by rememberSaveable { mutableStateOf(Quantity.VOLTAGE) }
    var value1 by rememberSaveable { mutableStateOf("") }
    var prefix1 by rememberSaveable { mutableStateOf("none") }
    var q2 by rememberSaveable { mutableStateOf(Quantity.RESISTANCE) }
    var value2 by rememberSaveable { mutableStateOf("") }
    var prefix2 by rememberSaveable { mutableStateOf("none") }

    val si1 = toSi(Num.parseOrNull(value1), prefix1)
    val si2 = toSi(Num.parseOrNull(value2), prefix2)

    val computed: CalcResult<OhmsResultView>? = if (q1 == q2 || si1 == null || si2 == null) {
        null
    } else {
        OhmsLawEngine.solve(linkedMapOf(q1 to si1, q2 to si2)).map { solved ->
            OhmsResultView(
                voltage = solved.voltage,
                current = solved.current,
                resistance = solved.resistance,
                power = solved.power,
                formulas = solved.formulas,
                assumptions = solved.assumptions,
                notes = solved.notes,
            )
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val error = when {
        q1 == q2 -> stringResource(R.string.tools_electrical_ohms_error_same)
        value1.isNotBlank() && Num.parseOrNull(value1) == null -> stringResource(R.string.tools_electrical_ohms_error_first)
        value2.isNotBlank() && Num.parseOrNull(value2) == null -> stringResource(R.string.tools_electrical_ohms_error_second)
        else -> (computed as? CalcResult.Err)?.error?.message
    }
    // Additive carrier from the Other-category engine; English `error` is the fallback.
    val errorL10n = (computed as? CalcResult.Err)?.error?.l10n

    SectionCard(title = stringResource(R.string.tools_electrical_ohms_known_title)) {
        QuantityPicker(
            label = stringResource(R.string.tools_electrical_ohms_first_known),
            quantity = q1,
            onQuantity = { q1 = it },
            value = value1,
            onValue = { value1 = it },
            prefixId = prefix1,
            onPrefix = { prefix1 = it },
        )
        Spacer(Modifier.height(4.dp))
        QuantityPicker(
            label = stringResource(R.string.tools_electrical_ohms_second_known),
            quantity = q2,
            onQuantity = { q2 = it },
            value = value2,
            onValue = { value2 = it },
            prefixId = prefix2,
            onPrefix = { prefix2 = it },
        )
    }

    CircuitDiagram(result)

    val recordLabel = stringResource(
        R.string.tools_electrical_ohms_record_label,
        localizedQuantity(q1),
        si1?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) } ?: "",
        unitSymbol(q1),
        localizedQuantity(q2),
        si2?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) } ?: "",
        unitSymbol(q2),
    )

    ResultCard(
        label = stringResource(R.string.tools_electrical_ohms_derived_label),
        value = result?.let { r ->
            derivedQuantities(q1, q2).joinToString(" · ") { q ->
                "${q.symbol} = ${fmt.num(valueOf(r, q), precision = maxOf(fmt.precision, 10))} ${unitSymbol(q)}"
            }
        },
        caption = result?.let { r -> r.formulas.joinToString("   ·   ") },
        error = localizedOtherError(errorL10n, error),
        onSave = if (result != null && si1 != null && si2 != null) {
            {
                args.onRecord(
                    recordLabel,
                    Quantity.entries.joinToString(", ") { q ->
                        "${q.symbol} = ${fmt.num(valueOf(result, q), precision = maxOf(fmt.precision, 10))} ${unitSymbol(q)}"
                    },
                )
            }
        } else {
            null
        },
    )

    if (result != null) {
        ResultRow(
            label = stringResource(R.string.tools_electrical_ohms_row_voltage),
            value = fmt.num(result.voltage, precision = maxOf(fmt.precision, 10)),
            unit = "V",
        )
        ResultRow(
            label = stringResource(R.string.tools_electrical_ohms_row_current),
            value = fmt.num(result.current, precision = maxOf(fmt.precision, 10)),
            unit = "A",
        )
        ResultRow(
            label = stringResource(R.string.tools_electrical_ohms_row_resistance),
            value = fmt.num(result.resistance, precision = maxOf(fmt.precision, 10)),
            unit = "Ω",
        )
        ResultRow(
            label = stringResource(R.string.tools_electrical_ohms_row_power),
            value = fmt.num(result.power, precision = maxOf(fmt.precision, 10)),
            unit = "W",
            emphasis = true,
        )
        SectionCard(title = stringResource(R.string.tools_electrical_ohms_assumptions_title)) {
            result.assumptions.forEachIndexed { index, assumption ->
                Text(
                    "• " + (
                        localizedText(
                            ElectricalExplanationL10n.ohmsAssumption(index),
                            assumption,
                        ) ?: assumption
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        result.notes.forEach { note ->
            InfoNote(
                localizedOtherText(ElectricalExplanationL10n.ohmsNote(note), note) ?: note,
            )
        }
    }

    val ohmsExplanation = "Ohm's law relates voltage, current and resistance; the power law " +
        "combines them. Enter any two quantities and the other two are solved from these " +
        "relationships. SI prefixes (µ, m, k, M) are applied before the engine runs, so " +
        "5 kΩ is passed as 5000 Ω."
    FormulaCard(
        formula = "V = I × R\nP = V × I = I² × R = V² ÷ R",
        explanation = localizedText(
            ElectricalExplanationL10n.ohmsExplanation(),
            ohmsExplanation,
        ) ?: ohmsExplanation,
        variables = listOf(
            "V" to stringResource(R.string.tools_electrical_ohms_var_voltage),
            "I" to stringResource(R.string.tools_electrical_ohms_var_current),
            "R" to stringResource(R.string.tools_electrical_ohms_var_resistance),
            "P" to stringResource(R.string.tools_electrical_ohms_var_power),
        ),
    )

    if (result == null) {
        InfoNote(stringResource(R.string.tools_electrical_ohms_enter_two))
    }
}

/** Engine result flattened for the screen (no derived/known distinction needed). */
private data class OhmsResultView(
    val voltage: BigDecimal,
    val current: BigDecimal,
    val resistance: BigDecimal,
    val power: BigDecimal,
    val formulas: List<String>,
    val assumptions: List<String>,
    val notes: List<String>,
)

@Composable
private fun QuantityPicker(
    label: String,
    quantity: Quantity,
    onQuantity: (Quantity) -> Unit,
    value: String,
    onValue: (String) -> Unit,
    prefixId: String,
    onPrefix: (String) -> Unit,
) {
    SegmentedChoice(
        options = Quantity.entries.map { it to localizedQuantity(it) },
        selected = quantity,
        onSelect = onQuantity,
        label = label,
    )
    NumberField(
        label = stringResource(R.string.tools_electrical_ohms_value_label, unitSymbol(quantity)),
        value = value,
        onValueChange = onValue,
        placeholder = if (quantity == Quantity.RESISTANCE) "6" else "12",
        error = if (value.isNotBlank() && Num.parseOrNull(value) == null) {
            stringResource(R.string.tools_electrical_enter_valid_number)
        } else {
            null
        },
    )
    SegmentedChoice(
        options = siPrefixes.map { it.id to it.shortLabel },
        selected = prefixId,
        onSelect = onPrefix,
        label = stringResource(R.string.tools_electrical_si_prefix),
    )
}

/** Simple labelled circuit loop: battery (V), resistor (R), current arrow (I), power in the middle. */
@Composable
private fun CircuitDiagram(result: OhmsResultView?) {
    val fmt = rememberFmt()
    val lineColor = MaterialTheme.colorScheme.primary
    val labelBackground = MaterialTheme.colorScheme.surfaceContainerLow

    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp),
    ) {
        // 16-F15: inset the rectangle inside the unpadded canvas. Padding the
        // Canvas modifier left the drawing at the padded origin while the
        // symbols extend outside it, so peaks/plates/arrow tips clipped flat.
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            val margin = 28.dp.toPx()
            val top = margin
            val bottom = size.height - margin
            val left = margin
            val right = size.width - margin

            drawRect(
                color = lineColor,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                style = Stroke(width = stroke),
            )

            // Resistor zig-zag on the top edge.
            val zigWidth = (right - left) * 0.32f
            val zigStart = (left + right) / 2 - zigWidth / 2
            val segments = 6
            val segmentWidth = zigWidth / segments
            val amplitude = 10.dp.toPx()
            val resistor = Path()
            resistor.moveTo(zigStart, top)
            for (i in 1..segments) {
                val x = zigStart + segmentWidth * i
                val y = if (i % 2 == 1) top - amplitude else top + amplitude
                resistor.lineTo(x, y)
            }
            resistor.lineTo(zigStart + zigWidth, top)
            drawPath(resistor, lineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))

            // Battery symbol on the left edge (long + short plate).
            val midY = (top + bottom) / 2
            drawLine(lineColor, Offset(left - 12.dp.toPx(), midY - 9.dp.toPx()), Offset(left + 12.dp.toPx(), midY - 9.dp.toPx()), stroke, StrokeCap.Round)
            drawLine(lineColor, Offset(left - 7.dp.toPx(), midY + 9.dp.toPx()), Offset(left + 7.dp.toPx(), midY + 9.dp.toPx()), stroke, StrokeCap.Round)

            // Current arrow on the bottom edge, pointing clockwise.
            val arrowEnd = left + (right - left) * 0.78f
            drawLine(lineColor, Offset(left + (right - left) * 0.30f, bottom), Offset(arrowEnd, bottom), stroke, StrokeCap.Round)
            drawLine(lineColor, Offset(arrowEnd - 9.dp.toPx(), bottom - 7.dp.toPx()), Offset(arrowEnd, bottom), stroke, StrokeCap.Round)
            drawLine(lineColor, Offset(arrowEnd - 9.dp.toPx(), bottom + 7.dp.toPx()), Offset(arrowEnd, bottom), stroke, StrokeCap.Round)
        }

        Text(
            text = "R = " + quantityLabel(result?.resistance, "Ω", fmt),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .background(labelBackground)
                .padding(horizontal = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = lineColor,
        )
        Text(
            text = "V = " + quantityLabel(result?.voltage, "V", fmt),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .background(labelBackground)
                .padding(horizontal = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = lineColor,
        )
        Text(
            text = "I = " + quantityLabel(result?.current, "A", fmt),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(labelBackground)
                .padding(horizontal = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = lineColor,
        )
        Text(
            text = "P = " + quantityLabel(result?.power, "W", fmt),
            modifier = Modifier.align(Alignment.Center),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun quantityLabel(value: BigDecimal?, unit: String, fmt: Fmt): String =
    if (value == null) "?" else fmt.num(value, precision = maxOf(fmt.precision, 8)) + " " + unit

private data class SiPrefix(val id: String, val shortLabel: String, val exponent: Int)

private val siPrefixes = listOf(
    SiPrefix("micro", "µ", -6),
    SiPrefix("milli", "m", -3),
    SiPrefix("none", "—", 0),
    SiPrefix("kilo", "k", 3),
    SiPrefix("mega", "M", 6),
)

private fun toSi(value: BigDecimal?, prefixId: String): BigDecimal? {
    val prefix = siPrefixes.firstOrNull { it.id == prefixId } ?: return null
    return value?.scaleByPowerOfTen(prefix.exponent)
}

private fun unitSymbol(quantity: Quantity): String = when (quantity) {
    Quantity.VOLTAGE -> "V"
    Quantity.CURRENT -> "A"
    Quantity.RESISTANCE -> "Ω"
    Quantity.POWER -> "W"
}

private fun valueOf(view: OhmsResultView, quantity: Quantity): BigDecimal = when (quantity) {
    Quantity.VOLTAGE -> view.voltage
    Quantity.CURRENT -> view.current
    Quantity.RESISTANCE -> view.resistance
    Quantity.POWER -> view.power
}

private fun derivedQuantities(q1: Quantity, q2: Quantity): List<Quantity> =
    Quantity.entries.filter { it != q1 && it != q2 }
