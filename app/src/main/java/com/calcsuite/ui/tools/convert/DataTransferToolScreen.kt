package com.calcsuite.ui.tools.convert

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
import com.calcsuite.engine.convert.TransferEngine
import com.calcsuite.engine.convert.UnitFamily
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/** Converts bit/s and B/s rates and estimates transfer times. */
@Composable
fun DataTransferToolScreen(args: ToolArgs) {
    LinearConverterScreen(
        args = args,
        family = TransferEngine.family,
        defaultFrom = "MB_s",
        defaultTo = "Mbit_s",
        formula = { from, to ->
            val f = TransferEngine.family.factorBetween(from.id, to.id).valueOrNull()
            if (f != null) {
                "1 ${from.symbol} = ${f.stripTrailingZeros().toPlainString()} ${to.symbol}   " +
                    "(base: ${from.factor.stripTrailingZeros().toPlainString()} bit/s per ${from.symbol})"
            } else {
                "value → bit/s → value"
            }
        },
        extraContent = { TransferPanels(args) },
    )
}

@Composable
private fun TransferPanels(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val transferTimeLabel = stringResource(R.string.tools_convert_transfer_time)
    val requiredRateLabel = stringResource(R.string.tools_convert_transfer_required_rate)

    val rateOptions = remember {
        TransferEngine.allUnits.map { Option(it.id, it.label, it.group, it.symbol) }
    }
    val sizeOptions = remember {
        TransferEngine.fileSizeUnits.map { (id, label) -> Option(id, label) }
    }

    ExpandablePanel(title = stringResource(R.string.tools_convert_transfer_time_panel_title)) {
        var sizeText by rememberSaveable {
            mutableStateOf(args.prefill("transferSizeText") ?: "1")
        }
        var sizeUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("transferSizeUnitId")?.takeIf { candidate ->
                    TransferEngine.fileSizeUnits.any { it.first == candidate }
                } ?: "GB",
            )
        }
        var binarySize by rememberSaveable {
            mutableStateOf(args.prefill("transferBinarySize")?.toBooleanStrictOrNull() ?: false)
        }
        var rateText by rememberSaveable {
            mutableStateOf(args.prefill("transferRateText") ?: "100")
        }
        var rateUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("transferRateUnitId")?.takeIf { TransferEngine.unit(it) != null }
                    ?: "Mbit_s",
            )
        }

        val size = Num.parseOrNull(sizeText)
        val rate = Num.parseOrNull(rateText)
        val conversion: CalcResult<BigDecimal>? = if (size != null && rate != null) {
            TransferEngine.transferTime(size, sizeUnitId, rate, rateUnitId, binarySize)
        } else {
            null
        }
        val seconds = (conversion as? CalcResult.Ok)?.value
        val error = when {
            sizeText.isBlank() || rateText.isBlank() -> null
            size == null -> stringResource(R.string.tools_convert_transfer_error_valid_file_size)
            rate == null -> stringResource(R.string.tools_convert_transfer_error_valid_rate)
            conversion is CalcResult.Err -> localizedEngineError(conversion.error)
            else -> null
        }

        NumberField(
            label = stringResource(R.string.tools_convert_transfer_file_size),
            value = sizeText,
            onValueChange = { sizeText = it },
            unit = sizeUnitId,
            error = if (size == null && sizeText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        SelectField(
            label = stringResource(R.string.tools_convert_transfer_file_size_unit),
            options = sizeOptions,
            selected = sizeUnitId,
            onSelect = { sizeUnitId = it },
        )
        ToggleRow(
            label = stringResource(R.string.tools_convert_transfer_binary_label),
            description = stringResource(R.string.tools_convert_transfer_binary_description),
            checked = binarySize,
            onCheckedChange = { binarySize = it },
        )
        SelectField(
            label = stringResource(R.string.tools_convert_transfer_rate_unit),
            options = rateOptions,
            selected = rateUnitId,
            onSelect = { rateUnitId = it },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_transfer_rate),
            value = rateText,
            onValueChange = { rateText = it },
            unit = TransferEngine.unit(rateUnitId)?.symbol ?: "",
            error = if (rate == null && rateText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        val sizeKind = stringResource(
            if (binarySize) R.string.tools_convert_transfer_token_binary
            else R.string.tools_convert_transfer_token_decimal,
        )
        val transferRecord = stringResource(R.string.tools_convert_transfer_record_transfer)
        ResultCard(
            label = transferTimeLabel,
            value = seconds?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = "s",
            caption = seconds?.let { durationText(it) },
            error = when {
                seconds == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, transferTimeLabel) },
            copyValue = seconds?.let { Num.formatForCopy(it) },
            onSave = seconds?.let {
                {
                    args.onRecord.record(
                        transferRecord.format(
                            Num.formatForCopy(size!!), sizeUnitId, sizeKind,
                            Num.formatForCopy(rate!!), TransferEngine.unit(rateUnitId)?.symbol,
                        ),
                        "${Num.formatForCopy(it)} s",
                        mapOf(
                            "transferSizeText" to sizeText,
                            "transferSizeUnitId" to sizeUnitId,
                            "transferBinarySize" to binarySize.toString(),
                            "transferRateText" to rateText,
                            "transferRateUnitId" to rateUnitId,
                        ),
                    )
                }
            },
        )
        InfoNote(stringResource(R.string.tools_convert_transfer_theoretical_info))
    }

    ExpandablePanel(title = stringResource(R.string.tools_convert_transfer_deadline_panel_title)) {
        var sizeText by rememberSaveable {
            mutableStateOf(args.prefill("deadlineSizeText") ?: "10")
        }
        var sizeUnitId by rememberSaveable {
            mutableStateOf(
                args.prefill("deadlineSizeUnitId")?.takeIf { candidate ->
                    TransferEngine.fileSizeUnits.any { it.first == candidate }
                } ?: "GB",
            )
        }
        var binarySize by rememberSaveable {
            mutableStateOf(args.prefill("deadlineBinarySize")?.toBooleanStrictOrNull() ?: false)
        }
        var durationText by rememberSaveable {
            mutableStateOf(args.prefill("deadlineDurationText") ?: "120")
        }

        val size = Num.parseOrNull(sizeText)
        val duration = Num.parseOrNull(durationText)
        val conversion: CalcResult<BigDecimal>? = if (size != null && duration != null) {
            TransferEngine.requiredRate(size, sizeUnitId, duration, binarySize)
        } else {
            null
        }
        val bitsPerSecond = (conversion as? CalcResult.Ok)?.value
        val error = when {
            sizeText.isBlank() || durationText.isBlank() -> null
            size == null -> stringResource(R.string.tools_convert_transfer_error_valid_file_size)
            duration == null -> stringResource(R.string.tools_convert_error_valid_duration)
            conversion is CalcResult.Err -> localizedEngineError(conversion.error)
            else -> null
        }

        NumberField(
            label = stringResource(R.string.tools_convert_transfer_file_size),
            value = sizeText,
            onValueChange = { sizeText = it },
            unit = sizeUnitId,
            error = if (size == null && sizeText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        SelectField(
            label = stringResource(R.string.tools_convert_transfer_file_size_unit),
            options = sizeOptions,
            selected = sizeUnitId,
            onSelect = { sizeUnitId = it },
        )
        ToggleRow(
            label = stringResource(R.string.tools_convert_transfer_binary_label),
            checked = binarySize,
            onCheckedChange = { binarySize = it },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_transfer_target_duration),
            value = durationText,
            onValueChange = { durationText = it },
            unit = "s",
            error = if (duration == null && durationText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        val requiredRecord = stringResource(R.string.tools_convert_transfer_record_required)
        ResultCard(
            label = requiredRateLabel,
            value = bitsPerSecond?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = "bit/s",
            caption = bitsPerSecond?.let {
                "= ${fmt.num(it.divide(BigDecimal("1000000"), UnitFamily.CTX))} Mbit/s " +
                    "= ${fmt.num(it.divide(BigDecimal("8000000"), UnitFamily.CTX))} MB/s"
            },
            error = when {
                bitsPerSecond == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, requiredRateLabel) },
            copyValue = bitsPerSecond?.let { Num.formatForCopy(it) },
            onSave = bitsPerSecond?.let {
                {
                    args.onRecord.record(
                        requiredRecord.format(
                            Num.formatForCopy(size!!), sizeUnitId, Num.formatForCopy(duration!!),
                        ),
                        "${Num.formatForCopy(it)} bit/s",
                        mapOf(
                            "deadlineSizeText" to sizeText,
                            "deadlineSizeUnitId" to sizeUnitId,
                            "deadlineBinarySize" to binarySize.toString(),
                            "deadlineDurationText" to durationText,
                        ),
                    )
                }
            },
        )
        if (bitsPerSecond != null) {
            ResultRow(
                label = stringResource(R.string.tools_convert_transfer_megabits_per_second),
                value = fmt.num(bitsPerSecond.divide(BigDecimal("1000000"), UnitFamily.CTX)),
                unit = "Mbit/s",
            )
            ResultRow(
                label = stringResource(R.string.tools_convert_transfer_megabytes_per_second),
                value = fmt.num(bitsPerSecond.divide(BigDecimal("8000000"), UnitFamily.CTX)),
                unit = "MB/s",
            )
        }
    }
}

/** Compact "1 h 2 min 3 s" rendering of a duration in seconds. */
private fun durationText(seconds: BigDecimal): String {
    if (seconds.signum() <= 0) return "0 s"
    var rest = seconds.setScale(0, RoundingMode.HALF_UP).toBigInteger()
    val hours = rest.divide(BigInteger.valueOf(3600))
    rest = rest.remainder(BigInteger.valueOf(3600))
    val minutes = rest.divide(BigInteger.valueOf(60))
    val secs = rest.remainder(BigInteger.valueOf(60))
    val parts = buildList {
        if (hours.signum() > 0) add("$hours h")
        if (minutes.signum() > 0) add("$minutes min")
        if (secs.signum() > 0 || isEmpty()) add("$secs s")
    }
    return "= ${parts.joinToString(" ")}"
}
