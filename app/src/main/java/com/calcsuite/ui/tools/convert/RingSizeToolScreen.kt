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
import com.calcsuite.engine.convert.RingSizeEngine
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.ConvertExplanationProse
import com.calcsuite.ui.i18n.ConvertExplanations
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineStringWithTokens

@Composable
fun RingSizeToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val ringSizeLabel = stringResource(R.string.tools_convert_ring_size)

    var system by rememberSaveable {
        mutableStateOf(
            args.prefill("system")?.takeIf { candidate ->
                RingSizeEngine.systems.any { it.first == candidate }
            } ?: RingSizeEngine.SYSTEM_CIRCUMFERENCE,
        )
    }
    var input by rememberSaveable { mutableStateOf(args.prefill("input") ?: "54.4") }

    val options = remember {
        RingSizeEngine.systems.map { Option(it.first, it.second) }
    }
    val parseAttempt = if (input.isBlank()) null else RingSizeEngine.convert(system, input)
    val match = (parseAttempt as? CalcResult.Ok)?.value
    val error = when {
        input.isBlank() -> null
        parseAttempt is CalcResult.Err -> localizedEngineError(parseAttempt.error)
        else -> null
    }
    val placeholder = when (system) {
        RingSizeEngine.SYSTEM_CIRCUMFERENCE, RingSizeEngine.SYSTEM_DIAMETER -> "54.4"
        RingSizeEngine.SYSTEM_UK -> "N½"
        else -> "7"
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SelectField(
            label = stringResource(R.string.tools_convert_input),
            options = options,
            selected = system,
            onSelect = { system = it },
        )
        PlainField(
            label = when (system) {
                RingSizeEngine.SYSTEM_CIRCUMFERENCE ->
                    stringResource(R.string.tools_convert_ring_finger_circumference)
                RingSizeEngine.SYSTEM_DIAMETER ->
                    stringResource(R.string.tools_convert_ring_inner_diameter)
                else -> ringSizeLabel
            },
            value = input,
            onValueChange = { input = it },
            error = error,
            placeholder = placeholder,
        )

        if (match != null) {
            val row = match.row
            SectionCard(
                title = stringResource(
                    if (match.nearest) R.string.tools_convert_ring_closest_row
                    else R.string.tools_convert_ring_chart_row,
                ),
            ) {
                ResultRow(label = "US", value = row.us, emphasis = true)
                ResultRow(label = "UK", value = row.uk, emphasis = true)
                ResultRow(label = "EU", value = row.eu, emphasis = true)
                ResultRow(label = "JP", value = row.jp, emphasis = true)
                ResultRow(
                    label = stringResource(R.string.tools_convert_ring_inner_diameter_row),
                    value = fmt.num(row.diameterMm, precision = maxOf(fmt.precision, 8)),
                    unit = "mm",
                )
                ResultRow(
                    label = stringResource(R.string.tools_convert_ring_circumference),
                    value = fmt.num(row.circumferenceMm, precision = maxOf(fmt.precision, 8)),
                    unit = "mm",
                )
            }
            ResultCard(
                label = ringSizeLabel,
                value = "US ${row.us} · UK ${row.uk} · EU ${row.eu}",
                caption = stringResource(
                    R.string.tools_convert_ring_caption,
                    fmt.num(row.diameterMm, precision = 8),
                    fmt.num(row.circumferenceMm, precision = 8),
                ),
                onCopy = { copy(it, ringSizeLabel) },
                copyValue = "US ${row.us}, UK ${row.uk}, EU ${row.eu}, JP ${row.jp}",
                onSave = {
                    args.onRecord.record(
                        "${if (input.isNotBlank()) input.trim() else system} ($system)",
                        "US ${row.us} / UK ${row.uk} / EU ${row.eu} / JP ${row.jp}",
                        mapOf(
                            "system" to system,
                            "input" to input,
                        ),
                    )
                },
            )
        }

        // The size table above is result data; the prose moves into the one
        // shared explainer card, keeping the localized engine note first.
        ConvertExplanationCards(
            explanation = ConvertExplanations.build(
                notes = buildList {
                    match?.note?.let { note ->
                        add(
                            localizedEngineStringWithTokens(
                                ConvertExplanationProse.text(note),
                                note,
                            ),
                        )
                    }
                    add(stringResource(R.string.tools_convert_ring_measure_info))
                    add(stringResource(R.string.tools_convert_ring_chart_info))
                },
            ),
        )
    }
}
