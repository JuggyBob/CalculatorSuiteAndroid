package com.calcsuite.ui.tools.convert

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.convert.UnitFamily
import com.calcsuite.engine.convert.families.FlowFamily
import com.calcsuite.engine.convert.families.FlowTimeEngine
import com.calcsuite.engine.convert.families.VolumeFamily
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal

@Composable
fun FlowToolScreen(args: ToolArgs) {
    LinearConverterScreen(
        args = args,
        family = FlowFamily,
        defaultFrom = "L_min",
        defaultTo = "us_gpm",
        formula = { from, to ->
            val f = FlowFamily.factorBetween(from.id, to.id).valueOrNull()
            if (f != null) {
                "1 ${from.symbol} = ${f.stripTrailingZeros().toPlainString()} ${to.symbol}   " +
                    "(base: ${from.factor.stripTrailingZeros().toPlainString()} m³/s per ${from.symbol})"
            } else {
                "value → m³/s → value"
            }
        },
        extraContent = { FlowTimePanels(args) },
    )
}

/** Volume ↔ time calculators built on the same flow family. */
@Composable
private fun FlowTimePanels(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val volumeLabel = stringResource(R.string.tools_convert_flow_volume)
    val timeLabel = stringResource(R.string.tools_convert_time)
    val flowOptions = remember {
        FlowFamily.units.map { Option(it.id, it.label, it.group, it.symbol) }
    }

    ExpandablePanel(title = stringResource(R.string.tools_convert_flow_volume_panel_title)) {
        var rateText by rememberSaveable { mutableStateOf(args.prefill("flowRateText") ?: "10") }
        var flowUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("flowUnitId")?.takeIf { FlowFamily.unit(it) != null } ?: "L_min",
            )
        }
        var secondsText by rememberSaveable {
            mutableStateOf(args.prefill("flowSecondsText") ?: "60")
        }

        val rate = Num.parseOrNull(rateText)
        val seconds = Num.parseOrNull(secondsText)
        val volumeUnitId = FlowTimeEngine.volumeUnitFor(flowUnitId)
        val volumeUnitSymbol = volumeUnitId?.let { VolumeFamily.requireUnit(it).symbol } ?: ""
        val conversion: CalcResult<BigDecimal>? = if (rate != null && seconds != null) {
            FlowTimeEngine.volumeFrom(rate, flowUnitId, seconds)
        } else {
            null
        }
        val volume = (conversion as? CalcResult.Ok)?.value
        val error = when {
            rateText.isBlank() || secondsText.isBlank() -> null
            rate == null -> stringResource(R.string.tools_convert_flow_error_valid_rate)
            seconds == null -> stringResource(R.string.tools_convert_error_valid_duration)
            conversion is CalcResult.Err -> localizedEngineError(conversion.error)
            else -> null
        }

        SelectField(
            label = stringResource(R.string.tools_convert_flow_rate_unit),
            options = flowOptions,
            selected = flowUnitId,
            onSelect = { flowUnitId = it },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_flow_rate),
            value = rateText,
            onValueChange = { rateText = it },
            unit = FlowFamily.requireUnit(flowUnitId).symbol,
            error = if (rate == null && rateText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        NumberField(
            label = stringResource(R.string.tools_convert_duration),
            value = secondsText,
            onValueChange = { secondsText = it },
            unit = "s",
            error = if (seconds == null && secondsText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        val volumeRecord = stringResource(R.string.tools_convert_flow_record_volume)
        ResultCard(
            label = volumeLabel,
            value = volume?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = volumeUnitSymbol,
            error = when {
                volume == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, volumeLabel) },
            copyValue = volume?.let { Num.formatForCopy(it) },
            onSave = volume?.let {
                {
                    args.onRecord.record(
                        volumeRecord.format(
                            Num.formatForCopy(rate!!), FlowFamily.requireUnit(flowUnitId).symbol,
                            Num.formatForCopy(seconds!!),
                        ),
                        "${Num.formatForCopy(it)} $volumeUnitSymbol",
                        mapOf(
                            "flowRateText" to rateText,
                            "flowUnitId" to flowUnitId,
                            "flowSecondsText" to secondsText,
                        ),
                    )
                }
            },
        )
        InfoNote(stringResource(R.string.tools_convert_flow_volume_info))
    }

    ExpandablePanel(title = stringResource(R.string.tools_convert_flow_time_panel_title)) {
        var volumeText by rememberSaveable {
            mutableStateOf(args.prefill("timeVolumeText") ?: "100")
        }
        var volumeUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("timeVolumeUnitId")?.takeIf { VolumeFamily.unit(it) != null } ?: "L",
            )
        }
        var rateText by rememberSaveable { mutableStateOf(args.prefill("timeRateText") ?: "10") }
        var flowUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("timeFlowUnitId")?.takeIf { FlowFamily.unit(it) != null } ?: "L_min",
            )
        }

        val volumeOptions = remember {
            VolumeFamily.units.map { Option(it.id, it.label, it.group, it.symbol) }
        }
        val volume = Num.parseOrNull(volumeText)
        val rate = Num.parseOrNull(rateText)
        val conversion: CalcResult<BigDecimal>? = if (volume != null && rate != null) {
            FlowTimeEngine.timeFor(volume, volumeUnitId, rate, flowUnitId)
        } else {
            null
        }
        val seconds = (conversion as? CalcResult.Ok)?.value
        val error = when {
            volumeText.isBlank() || rateText.isBlank() -> null
            volume == null -> stringResource(R.string.tools_convert_flow_error_valid_volume)
            rate == null -> stringResource(R.string.tools_convert_flow_error_valid_rate)
            conversion is CalcResult.Err -> localizedEngineError(conversion.error)
            else -> null
        }

        SelectField(
            label = stringResource(R.string.tools_convert_flow_volume_unit),
            options = volumeOptions,
            selected = volumeUnitId,
            onSelect = { volumeUnitId = it },
        )
        NumberField(
            label = volumeLabel,
            value = volumeText,
            onValueChange = { volumeText = it },
            unit = VolumeFamily.requireUnit(volumeUnitId).symbol,
            error = if (volume == null && volumeText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        SelectField(
            label = stringResource(R.string.tools_convert_flow_rate_unit),
            options = flowOptions,
            selected = flowUnitId,
            onSelect = { flowUnitId = it },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_flow_rate),
            value = rateText,
            onValueChange = { rateText = it },
            unit = FlowFamily.requireUnit(flowUnitId).symbol,
            error = if (rate == null && rateText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        val timeRecord = stringResource(R.string.tools_convert_flow_record_time)
        ResultCard(
            label = timeLabel,
            value = seconds?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = "s",
            error = when {
                seconds == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, timeLabel) },
            copyValue = seconds?.let { Num.formatForCopy(it) },
            onSave = seconds?.let {
                {
                    args.onRecord.record(
                        timeRecord.format(
                            Num.formatForCopy(volume!!), VolumeFamily.requireUnit(volumeUnitId).symbol,
                            Num.formatForCopy(rate!!), FlowFamily.requireUnit(flowUnitId).symbol,
                        ),
                        "${Num.formatForCopy(it)} s",
                        mapOf(
                            "timeVolumeText" to volumeText,
                            "timeVolumeUnitId" to volumeUnitId,
                            "timeRateText" to rateText,
                            "timeFlowUnitId" to flowUnitId,
                        ),
                    )
                }
            },
        )
        if (seconds != null) {
            Column {
                ResultRow(
                    label = stringResource(R.string.tools_convert_flow_minutes),
                    value = fmt.num(seconds.divide(BigDecimal("60"), UnitFamily.CTX)),
                    unit = "min",
                )
                ResultRow(
                    label = stringResource(R.string.tools_convert_flow_hours),
                    value = fmt.num(
                        seconds.divide(BigDecimal("3600"), UnitFamily.CTX),
                    ),
                    unit = "h",
                )
            }
        }
        FormulaCard(
            formula = "time = volume ÷ flow rate",
            explanation = stringResource(
                R.string.explain_convert_flow_explanation,
                "m³",
                "m³/s",
            ),
        )
    }
}
