package com.calcsuite.ui.tools.datetime
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.err
import com.calcsuite.engine.datetime.IntervalEngine
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.DateTimeExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * Duration between two dates or date-times.
 *
 * Dates are three validated numeric fields ([DateTripleField]). The screen
 * keeps the engine's distinction between the calendar interval (years,
 * months, days) and the total elapsed time (days, hours, minutes, seconds),
 * and shows the business-day count with its documented convention
 * (Monday–Friday dates, start inclusive, end exclusive, no holiday calendar).
 */
@Composable
fun IntervalToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val context = LocalContext.current

    var startDay by rememberSaveable { mutableStateOf(args.prefill("startDay") ?: "") }
    var startMonth by rememberSaveable { mutableStateOf(args.prefill("startMonth") ?: "") }
    var startYear by rememberSaveable { mutableStateOf(args.prefill("startYear") ?: "") }
    var endDay by rememberSaveable { mutableStateOf(args.prefill("endDay") ?: "") }
    var endMonth by rememberSaveable { mutableStateOf(args.prefill("endMonth") ?: "") }
    var endYear by rememberSaveable { mutableStateOf(args.prefill("endYear") ?: "") }
    var includeTime by rememberSaveable { mutableStateOf(args.prefill("includeTime")?.toBooleanStrictOrNull() ?: false) }
    var startHour by rememberSaveable { mutableStateOf(args.prefill("startHour") ?: "0") }
    var startMinute by rememberSaveable { mutableStateOf(args.prefill("startMinute") ?: "0") }
    var endHour by rememberSaveable { mutableStateOf(args.prefill("endHour") ?: "0") }
    var endMinute by rememberSaveable { mutableStateOf(args.prefill("endMinute") ?: "0") }

    val startDate = parseDateFields(startDay, startMonth, startYear, stringResource(R.string.tools_misc_start_date))
    val endDate = parseDateFields(endDay, endMonth, endYear, stringResource(R.string.tools_misc_end_date))
    val startTime = if (includeTime) {
        parseTimeFields(startHour, startMinute, stringResource(R.string.tools_misc_start_time))
    } else {
        null
    }
    val endTime = if (includeTime) {
        parseTimeFields(endHour, endMinute, stringResource(R.string.tools_misc_end_time))
    } else {
        null
    }

    val computed: CalcResult<IntervalEngine.Result>? = when {
        startDate == null || endDate == null -> null
        includeTime && (startTime == null || endTime == null) -> null
        startDate is CalcResult.Err -> err(startDate.error.kind, startDate.error.message, startDate.error.l10n)
        endDate is CalcResult.Err -> err(endDate.error.kind, endDate.error.message, endDate.error.l10n)
        includeTime && startTime is CalcResult.Err ->
            err(startTime.error.kind, startTime.error.message, startTime.error.l10n)
        includeTime && endTime is CalcResult.Err ->
            err(endTime.error.kind, endTime.error.message, endTime.error.l10n)
        else -> {
            val start = (startDate as CalcResult.Ok<LocalDate>).value
            val end = (endDate as CalcResult.Ok<LocalDate>).value
            if (includeTime) {
                val st = (startTime as CalcResult.Ok<LocalTime>).value
                val et = (endTime as CalcResult.Ok<LocalTime>).value
                IntervalEngine.between(start.atTime(st), end.atTime(et))
            } else {
                IntervalEngine.between(start, end)
            }
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val computedError = computed as? CalcResult.Err
    // Resolve at the existing error seam with the English message as fallback.
    val error = if (computedError != null) localizedEngineError(computedError.error) else null
    val totalDaysText = result?.let {
        // Same `%1$d` contract as the Age screen: pass the integer count.
        val days = DaysCountFormatting.argument(it.totalDays)
        pluralStringResource(R.plurals.tools_misc_days_count, days, days)
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        DateTripleField(
            label = stringResource(R.string.tools_misc_start),
            day = startDay,
            month = startMonth,
            year = startYear,
            onDay = { startDay = it },
            onMonth = { startMonth = it },
            onYear = { startYear = it },
            dayError = intFieldError(startDay, stringResource(R.string.tools_misc_day), 1, 31),
            monthError = intFieldError(startMonth, stringResource(R.string.tools_misc_month), 1, 12),
            yearError = intFieldError(startYear, stringResource(R.string.tools_misc_year), DATE_YEAR_MIN, DATE_YEAR_MAX),
        )
        DateTripleField(
            label = stringResource(R.string.tools_misc_end),
            day = endDay,
            month = endMonth,
            year = endYear,
            onDay = { endDay = it },
            onMonth = { endMonth = it },
            onYear = { endYear = it },
            dayError = intFieldError(endDay, stringResource(R.string.tools_misc_day), 1, 31),
            monthError = intFieldError(endMonth, stringResource(R.string.tools_misc_month), 1, 12),
            yearError = intFieldError(endYear, stringResource(R.string.tools_misc_year), DATE_YEAR_MIN, DATE_YEAR_MAX),
        )

        ToggleRow(
            label = stringResource(R.string.tools_misc_include_time_of_day),
            checked = includeTime,
            onCheckedChange = { includeTime = it },
            description = stringResource(R.string.tools_misc_include_time_desc_short),
        )
        if (includeTime) {
            TimePairField(
                label = stringResource(R.string.tools_misc_start_time),
                hour = startHour,
                minute = startMinute,
                onHour = { startHour = it },
                onMinute = { startMinute = it },
                hourError = intFieldError(startHour, stringResource(R.string.tools_misc_hour), 0, 23),
                minuteError = intFieldError(startMinute, stringResource(R.string.tools_misc_minute), 0, 59),
            )
            TimePairField(
                label = stringResource(R.string.tools_misc_end_time),
                hour = endHour,
                minute = endMinute,
                onHour = { endHour = it },
                onMinute = { endMinute = it },
                hourError = intFieldError(endHour, stringResource(R.string.tools_misc_hour), 0, 23),
                minuteError = intFieldError(endMinute, stringResource(R.string.tools_misc_minute), 0, 59),
            )
        }

        ResultCard(
            label = stringResource(R.string.tools_misc_signed_difference),
            value = result?.let { r ->
                str(
                    context,
                    R.string.tools_misc_calendar_interval_value,
                    if (r.negative) "−" else "",
                    r.years,
                    r.months,
                    r.days,
                )
            },
            caption = result?.let { r ->
                when {
                    r.sameInstant -> stringResource(R.string.tools_misc_caption_same_instant)
                    r.negative -> stringResource(R.string.tools_misc_caption_negative)
                    else -> stringResource(R.string.tools_misc_caption_positive)
                }
            },
            error = error,
            onSave = result?.let { r ->
                {
                    val start = "$startYear-$startMonth-$startDay" + if (includeTime) " $startHour:$startMinute" else ""
                    val end = "$endYear-$endMonth-$endDay" + if (includeTime) " $endHour:$endMinute" else ""
                    args.onRecord.record(
                        str(context, R.string.tools_misc_record_interval, start, end),
                        str(context, 
                            R.string.tools_misc_record_interval_value,
                            if (r.negative) "−" else "",
                            r.years,
                            r.months,
                            r.days,
                            totalDaysText.orEmpty(),
                        ),
                        mapOf(
                            "startDay" to startDay,
                            "startMonth" to startMonth,
                            "startYear" to startYear,
                            "endDay" to endDay,
                            "endMonth" to endMonth,
                            "endYear" to endYear,
                            "includeTime" to includeTime.toString(),
                            "startHour" to startHour,
                            "startMinute" to startMinute,
                            "endHour" to endHour,
                            "endMinute" to endMinute,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(label = stringResource(R.string.tools_misc_total_elapsed_days), value = fmt.num(BigDecimal.valueOf(result.totalDays), precision = maxOf(fmt.precision, 10)))
            ResultRow(label = stringResource(R.string.tools_misc_total_elapsed_hours), value = fmt.num(BigDecimal.valueOf(result.totalHours), precision = maxOf(fmt.precision, 10)))
            ResultRow(label = stringResource(R.string.tools_misc_total_elapsed_minutes), value = fmt.num(BigDecimal.valueOf(result.totalMinutes), precision = maxOf(fmt.precision, 10)))
            ResultRow(label = stringResource(R.string.tools_misc_total_elapsed_seconds), value = fmt.num(BigDecimal.valueOf(result.totalSeconds), precision = maxOf(fmt.precision, 10)))
            ResultRow(
                label = stringResource(R.string.tools_misc_weeks_days_elapsed),
                value = stringResource(
                    R.string.tools_misc_weeks_days_value,
                    pluralStringResource(R.plurals.tools_misc_weeks_count, result.weeks.toInt(), result.weeks),
                    pluralStringResource(R.plurals.tools_misc_days_count, result.remainingDays.toInt(), result.remainingDays),
                ),
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_business_days),
                value = fmt.num(BigDecimal.valueOf(result.businessDays), precision = maxOf(fmt.precision, 10)),
                emphasis = true,
            )
        }

        FormulaCard(
            formula = stringResource(R.string.explain_datetime_interval_formula),
            explanation = stringResource(
                R.string.explain_datetime_interval_explanation,
                "2024-01-01 → 2024-03-01",
            ),
        )

        localizedEngineNotes(result?.notes.orEmpty(), DateTimeExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_interval_empty))
        }
    }
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
