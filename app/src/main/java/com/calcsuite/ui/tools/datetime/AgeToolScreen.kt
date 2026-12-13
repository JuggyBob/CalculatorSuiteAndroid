package com.calcsuite.ui.tools.datetime
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.err
import com.calcsuite.engine.datetime.AgeEngine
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
 * Exact age between a birth date and a reference date (default: today, via
 * the "Use today" button). Dates are entered as three validated numeric
 * fields (see [DateTripleField] for the batch convention); an optional time
 * of day makes the calculation date-time aware.
 */
@Composable
fun AgeToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val context = LocalContext.current
    val today = remember { LocalDate.now() }

    var birthDay by rememberSaveable { mutableStateOf(args.prefill("birthDay") ?: "") }
    var birthMonth by rememberSaveable { mutableStateOf(args.prefill("birthMonth") ?: "") }
    var birthYear by rememberSaveable { mutableStateOf(args.prefill("birthYear") ?: "") }
    var refDay by rememberSaveable { mutableStateOf(args.prefill("refDay") ?: today.dayOfMonth.toString()) }
    var refMonth by rememberSaveable { mutableStateOf(args.prefill("refMonth") ?: today.monthValue.toString()) }
    var refYear by rememberSaveable { mutableStateOf(args.prefill("refYear") ?: today.year.toString()) }
    var includeTime by rememberSaveable { mutableStateOf(args.prefill("includeTime")?.toBooleanStrictOrNull() ?: false) }
    var birthHour by rememberSaveable { mutableStateOf(args.prefill("birthHour") ?: "0") }
    var birthMinute by rememberSaveable { mutableStateOf(args.prefill("birthMinute") ?: "0") }
    var refHour by rememberSaveable { mutableStateOf(args.prefill("refHour") ?: "0") }
    var refMinute by rememberSaveable { mutableStateOf(args.prefill("refMinute") ?: "0") }

    val birthDate = parseDateFields(birthDay, birthMonth, birthYear, stringResource(R.string.tools_misc_birth_date))
    val refDate = parseDateFields(refDay, refMonth, refYear, stringResource(R.string.tools_misc_reference_date))
    val birthTime = if (includeTime) {
        parseTimeFields(birthHour, birthMinute, stringResource(R.string.tools_misc_birth_time))
    } else {
        null
    }
    val refTime = if (includeTime) {
        parseTimeFields(refHour, refMinute, stringResource(R.string.tools_misc_reference_time))
    } else {
        null
    }

    val computed: CalcResult<AgeEngine.Result>? = when {
        birthDate == null || refDate == null -> null
        includeTime && (birthTime == null || refTime == null) -> null
        birthDate is CalcResult.Err -> err(birthDate.error.kind, birthDate.error.message, birthDate.error.l10n)
        refDate is CalcResult.Err -> err(refDate.error.kind, refDate.error.message, refDate.error.l10n)
        includeTime && birthTime is CalcResult.Err ->
            err(birthTime.error.kind, birthTime.error.message, birthTime.error.l10n)
        includeTime && refTime is CalcResult.Err ->
            err(refTime.error.kind, refTime.error.message, refTime.error.l10n)
        else -> {
            val birth = (birthDate as CalcResult.Ok<LocalDate>).value
            val reference = (refDate as CalcResult.Ok<LocalDate>).value
            if (includeTime) {
                val bt = (birthTime as CalcResult.Ok<LocalTime>).value
                val rt = (refTime as CalcResult.Ok<LocalTime>).value
                AgeEngine.compute(birth.atTime(bt), reference.atTime(rt))
            } else {
                AgeEngine.compute(birth, reference)
            }
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val computedError = computed as? CalcResult.Err
    // Resolve at the existing error seam: an unregistered key, missing args or
    // a carrier absent from an unmigrated engine keeps the English message.
    val error = if (computedError != null) localizedEngineError(computedError.error) else null
    val totalDaysText = result?.let {
        // `%1$d` needs an integer, not fmt.num(...)'s String: the latter
        // crashes pluralStringResource for every complete date pair.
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
            label = stringResource(R.string.tools_misc_birth_date),
            day = birthDay,
            month = birthMonth,
            year = birthYear,
            onDay = { birthDay = it },
            onMonth = { birthMonth = it },
            onYear = { birthYear = it },
            dayError = intFieldError(birthDay, stringResource(R.string.tools_misc_day), 1, 31),
            monthError = intFieldError(birthMonth, stringResource(R.string.tools_misc_month), 1, 12),
            yearError = intFieldError(birthYear, stringResource(R.string.tools_misc_year), DATE_YEAR_MIN, DATE_YEAR_MAX),
        )

        DateTripleField(
            label = stringResource(R.string.tools_misc_reference_date),
            day = refDay,
            month = refMonth,
            year = refYear,
            onDay = { refDay = it },
            onMonth = { refMonth = it },
            onYear = { refYear = it },
            dayError = intFieldError(refDay, stringResource(R.string.tools_misc_day), 1, 31),
            monthError = intFieldError(refMonth, stringResource(R.string.tools_misc_month), 1, 12),
            yearError = intFieldError(refYear, stringResource(R.string.tools_misc_year), DATE_YEAR_MIN, DATE_YEAR_MAX),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
        ) {
            OutlinedButton(
                onClick = {
                    val now = LocalDate.now()
                    refDay = now.dayOfMonth.toString()
                    refMonth = now.monthValue.toString()
                    refYear = now.year.toString()
                    if (includeTime) {
                        val time = LocalTime.now()
                        refHour = time.hour.toString()
                        refMinute = time.minute.toString()
                    }
                },
            ) {
                Text(stringResource(R.string.tools_misc_use_today))
            }
        }

        ToggleRow(
            label = stringResource(R.string.tools_misc_include_time_of_day),
            checked = includeTime,
            onCheckedChange = { includeTime = it },
            description = stringResource(R.string.tools_misc_include_time_desc),
        )
        if (includeTime) {
            TimePairField(
                label = stringResource(R.string.tools_misc_birth_time),
                hour = birthHour,
                minute = birthMinute,
                onHour = { birthHour = it },
                onMinute = { birthMinute = it },
                hourError = intFieldError(birthHour, stringResource(R.string.tools_misc_hour), 0, 23),
                minuteError = intFieldError(birthMinute, stringResource(R.string.tools_misc_minute), 0, 59),
            )
            TimePairField(
                label = stringResource(R.string.tools_misc_reference_time),
                hour = refHour,
                minute = refMinute,
                onHour = { refHour = it },
                onMinute = { refMinute = it },
                hourError = intFieldError(refHour, stringResource(R.string.tools_misc_hour), 0, 23),
                minuteError = intFieldError(refMinute, stringResource(R.string.tools_misc_minute), 0, 59),
            )
        }

        ResultCard(
            label = stringResource(R.string.tools_misc_exact_age),
            value = result?.let {
                str(
                    context,
                    R.string.tools_misc_calendar_interval_value,
                    "",
                    it.years,
                    it.months,
                    it.days,
                )
            },
            caption = stringResource(R.string.tools_misc_caption_age),
            error = error,
            onSave = result?.let { r ->
                {
                    val born = "${birthYear.padStart(4, '0')}-${birthMonth.padStart(2, '0')}-${birthDay.padStart(2, '0')}"
                    val asOf = "${refYear.padStart(4, '0')}-${refMonth.padStart(2, '0')}-${refDay.padStart(2, '0')}"
                    val timeSuffix = if (includeTime) {
                        str(context, R.string.tools_misc_record_time_suffix, refHour, refMinute)
                    } else {
                        ""
                    }
                    args.onRecord.record(
                        str(context, R.string.tools_misc_record_age, born, asOf, timeSuffix),
                        str(context, 
                            R.string.tools_misc_record_age_value,
                            r.years,
                            r.months,
                            r.days,
                            totalDaysText.orEmpty(),
                        ),
                        mapOf(
                            "birthDay" to birthDay,
                            "birthMonth" to birthMonth,
                            "birthYear" to birthYear,
                            "refDay" to refDay,
                            "refMonth" to refMonth,
                            "refYear" to refYear,
                            "includeTime" to includeTime.toString(),
                            "birthHour" to birthHour,
                            "birthMinute" to birthMinute,
                            "refHour" to refHour,
                            "refMinute" to refMinute,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(
                label = stringResource(R.string.tools_misc_total_days),
                value = fmt.num(BigDecimal.valueOf(result.totalDays), precision = maxOf(fmt.precision, 10)),
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_total_weeks),
                value = fmt.num(BigDecimal.valueOf(result.totalWeeks), precision = maxOf(fmt.precision, 10)),
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_total_months),
                value = fmt.num(BigDecimal.valueOf(result.totalMonths), precision = maxOf(fmt.precision, 10)),
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_days_until_birthday),
                value = if (result.daysToNextBirthday == 0L) {
                    stringResource(R.string.tools_misc_today)
                } else {
                    fmt.num(BigDecimal.valueOf(result.daysToNextBirthday), precision = maxOf(fmt.precision, 10))
                },
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_next_birthday),
                value = isoDate(result.nextBirthday),
                unit = weekdayName(result.nextBirthday),
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_weekday_of_birth),
                value = weekdayName((birthDate as CalcResult.Ok<LocalDate>).value),
            )
        }

        FormulaCard(
            formula = stringResource(R.string.explain_datetime_age_formula),
            explanation = stringResource(R.string.explain_datetime_age_explanation),
        )

        localizedEngineNotes(result?.notes.orEmpty(), DateTimeExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_age_empty))
        }
    }
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
