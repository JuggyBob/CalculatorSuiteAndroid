package com.calcsuite.ui.tools.datetime
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.err
import com.calcsuite.engine.datetime.DateMathEngine
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.DateTimeExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes
import com.calcsuite.ui.i18n.localizedEngineString
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Adds or subtracts calendar units from a start date (or date-time).
 *
 * Conventions documented on-screen: dates are three validated numeric fields
 * ([DateTripleField]); month arithmetic is calendar-aware and clamps to the
 * last valid day (31 Jan + 1 month → 29 Feb in a leap year); when a start time
 * is included, the result card shows the calendar result plus, where it
 * applies, the DST-safe fixed-duration result for the device time zone.
 */
@Composable
fun DateMathToolScreen(args: ToolArgs) {
    val context = LocalContext.current
    val unitOptions = dateMathUnitOptions()
    var day by rememberSaveable { mutableStateOf(args.prefill("day") ?: "") }
    var month by rememberSaveable { mutableStateOf(args.prefill("month") ?: "") }
    var year by rememberSaveable { mutableStateOf(args.prefill("year") ?: "") }
    var includeTime by rememberSaveable { mutableStateOf(args.prefill("includeTime")?.toBooleanStrictOrNull() ?: false) }
    var hour by rememberSaveable { mutableStateOf(args.prefill("hour") ?: "12") }
    var minute by rememberSaveable { mutableStateOf(args.prefill("minute") ?: "0") }
    var add by rememberSaveable { mutableStateOf(args.prefill("add")?.toBooleanStrictOrNull() ?: true) }
    var amount by rememberSaveable { mutableStateOf(args.prefill("amount") ?: "") }
    var unit by rememberSaveable { mutableStateOf(args.prefill("unit") ?: "days") }

    val startDate = parseDateFields(day, month, year, stringResource(R.string.tools_misc_start_date))
    val startTime = if (includeTime) {
        parseTimeFields(hour, minute, stringResource(R.string.tools_misc_start_time))
    } else {
        null
    }
    val amountValue = parseWholeNumber(amount)?.takeIf { it >= 0 && it <= 1_000_000 }
    val shift: DateMathEngine.Shift? = amountValue?.let { a ->
        val v = a.toLong()
        when (unit) {
            "years" -> DateMathEngine.Shift(years = v)
            "months" -> DateMathEngine.Shift(months = v)
            "weeks" -> DateMathEngine.Shift(weeks = v)
            "days" -> DateMathEngine.Shift(days = v)
            "hours" -> DateMathEngine.Shift(hours = v)
            "minutes" -> DateMathEngine.Shift(minutes = v)
            else -> DateMathEngine.Shift(seconds = v)
        }
    }

    val computed: CalcResult<DateMathEngine.Result>? = when {
        startDate == null || shift == null -> null
        includeTime && startTime == null -> null
        startDate is CalcResult.Err -> err(startDate.error.kind, startDate.error.message, startDate.error.l10n)
        includeTime && startTime is CalcResult.Err ->
            err(startTime.error.kind, startTime.error.message, startTime.error.l10n)
        else -> {
            val start = (startDate as CalcResult.Ok<LocalDate>).value
            if (includeTime) {
                val time = (startTime as CalcResult.Ok<LocalTime>).value
                DateMathEngine.apply(
                    start.atTime(time),
                    shift,
                    subtract = !add,
                    zone = ZoneId.systemDefault(),
                )
            } else {
                DateMathEngine.apply(start, shift, subtract = !add)
            }
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val computedError = computed as? CalcResult.Err
    // Resolve at the existing error seam with the English message as fallback.
    val error = if (computedError != null) localizedEngineError(computedError.error) else null

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        DateTripleField(
            label = stringResource(R.string.tools_misc_start_date),
            day = day,
            month = month,
            year = year,
            onDay = { day = it },
            onMonth = { month = it },
            onYear = { year = it },
            dayError = intFieldError(day, stringResource(R.string.tools_misc_day), 1, 31),
            monthError = intFieldError(month, stringResource(R.string.tools_misc_month), 1, 12),
            yearError = intFieldError(year, stringResource(R.string.tools_misc_year), DATE_YEAR_MIN, DATE_YEAR_MAX),
        )

        ToggleRow(
            label = stringResource(R.string.tools_misc_include_start_time),
            checked = includeTime,
            onCheckedChange = { includeTime = it },
            description = stringResource(R.string.tools_misc_include_start_time_desc),
        )
        if (includeTime) {
            TimePairField(
                label = stringResource(R.string.tools_misc_start_time),
                hour = hour,
                minute = minute,
                onHour = { hour = it },
                onMinute = { minute = it },
                hourError = intFieldError(hour, stringResource(R.string.tools_misc_hour), 0, 23),
                minuteError = intFieldError(minute, stringResource(R.string.tools_misc_minute), 0, 59),
            )
        }

        SegmentedChoice(
            options = listOf(
                true to stringResource(R.string.tools_misc_add),
                false to stringResource(R.string.tools_misc_subtract),
            ),
            selected = add,
            onSelect = { add = it },
            label = stringResource(R.string.tools_misc_operation),
        )

        NumberField(
            label = stringResource(R.string.tools_misc_amount),
            value = amount,
            onValueChange = { amount = it },
            integerOnly = true,
            placeholder = stringResource(R.string.tools_misc_placeholder_amount),
            error = when {
                amount.isBlank() -> null
                parseWholeNumber(amount) == null -> stringResource(R.string.tools_misc_error_whole_number)
                amountValue == null -> stringResource(R.string.tools_misc_error_amount_range)
                else -> null
            },
        )

        SelectField(
            label = stringResource(R.string.tools_misc_unit),
            options = unitOptions,
            selected = unit,
            onSelect = {
                unit = it
                if (it in timeUnits) includeTime = true
            },
        )

        ResultCard(
            label = stringResource(R.string.tools_misc_result_date),
            value = result?.let { r ->
                isoDate(r.result.toLocalDate()) +
                    if (r.isDateTime) " ${r.result.toLocalTime()}" else ""
            },
            caption = result?.let { r ->
                if (r.clamped) {
                    stringResource(R.string.tools_misc_caption_clamped)
                } else {
                    stringResource(R.string.tools_misc_caption_calendar)
                }
            },
            error = error,
            onSave = result?.let { r ->
                {
                    val op = if (add) "+" else "−"
                    val start = "$year-$month-$day" + if (includeTime) " $hour:$minute" else ""
                    // The stored unit id is English; history shows the label
                    // from the same localized option list as the selector.
                    val unitLabel = unitOptions.firstOrNull { it.value == unit }?.label ?: unit
                    args.onRecord.record(
                        str(context, R.string.tools_misc_record_date_math, start, op, amount, unitLabel),
                        isoDate(r.result.toLocalDate()) +
                            if (r.isDateTime) " ${r.result.toLocalTime()}" else "",
                        mapOf(
                            "day" to day,
                            "month" to month,
                            "year" to year,
                            "includeTime" to includeTime.toString(),
                            "hour" to hour,
                            "minute" to minute,
                            "add" to add.toString(),
                            "amount" to amount,
                            "unit" to unit,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(
                label = stringResource(R.string.tools_misc_day_of_week),
                value = weekdayName(result.result.toLocalDate()),
            )
            result.clampNote?.let { note ->
                InfoNote(localizedEngineString(DateTimeExplanationProse.text(note), note))
            }
            if (result.fixedResult != null) {
                ResultRow(
                    label = stringResource(
                        R.string.tools_misc_fixed_duration_result,
                        ZoneId.systemDefault().id,
                    ),
                    value = isoDate(result.fixedResult.toLocalDate()) + " ${result.fixedResult.toLocalTime()}",
                )
            }
            result.elapsed?.let { elapsed ->
                ResultRow(
                    label = stringResource(R.string.tools_misc_real_elapsed),
                    value = formatDuration(elapsed),
                )
            }
        }

        FormulaCard(
            formula = stringResource(R.string.explain_datetime_datemath_formula),
            explanation = stringResource(R.string.explain_datetime_datemath_explanation),
        )

        localizedEngineNotes(result?.notes.orEmpty(), DateTimeExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_datemath_empty))
        }
    }
}

/** Unit labels only; the stored ids ("years", "days", …) stay unchanged. */
@Composable
private fun dateMathUnitOptions() = listOf(
    Option("years", stringResource(R.string.tools_misc_unit_years)),
    Option("months", stringResource(R.string.tools_misc_unit_months)),
    Option("weeks", stringResource(R.string.tools_misc_unit_weeks)),
    Option("days", stringResource(R.string.tools_misc_unit_days)),
    Option("hours", stringResource(R.string.tools_misc_unit_hours)),
    Option("minutes", stringResource(R.string.tools_misc_unit_minutes)),
    Option("seconds", stringResource(R.string.tools_misc_unit_seconds)),
)

private val timeUnits = setOf("hours", "minutes", "seconds")

private fun formatDuration(duration: Duration): String {
    val negative = duration.isNegative
    val abs = if (negative) duration.negated() else duration
    val hours = abs.toHours()
    val minutes = abs.toMinutes() % 60
    val seconds = abs.seconds % 60
    return buildString {
        if (negative) append("−")
        if (hours != 0L) append(hours).append(" h ")
        if (minutes != 0L) append(minutes).append(" min ")
        append(seconds).append(" s")
    }.trim()
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
