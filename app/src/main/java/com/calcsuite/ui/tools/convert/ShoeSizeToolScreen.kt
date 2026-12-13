package com.calcsuite.ui.tools.convert

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.Num
import com.calcsuite.core.err
import com.calcsuite.engine.convert.ShoeSizeEngine
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.ConvertExplanationProse
import com.calcsuite.ui.i18n.ConvertExplanations
import com.calcsuite.ui.i18n.localizedEngineErrorWithTokens
import com.calcsuite.ui.i18n.localizedEngineStringWithTokens

private const val MODE_SIZE = "size"
private const val MODE_LENGTH = "length"

@Composable
private fun audienceLabel(audience: ShoeSizeEngine.Audience): String = when (audience) {
    ShoeSizeEngine.Audience.MEN -> stringResource(R.string.tools_convert_shoe_audience_men)
    ShoeSizeEngine.Audience.WOMEN -> stringResource(R.string.tools_convert_shoe_audience_women)
    ShoeSizeEngine.Audience.CHILDREN -> stringResource(R.string.tools_convert_shoe_audience_children)
}

@Composable
fun ShoeSizeToolScreen(args: ToolArgs) {
    val copy = rememberCopyAction()
    val shoeSizeLabel = stringResource(R.string.tools_convert_shoe_shoe_size)

    var audience by rememberSaveable {
        mutableStateOf(
            args.prefill("audience")?.let { name ->
                ShoeSizeEngine.Audience.entries.firstOrNull { it.name == name }
            } ?: ShoeSizeEngine.Audience.MEN,
        )
    }
    var mode by rememberSaveable {
        mutableStateOf(
            args.prefill("mode")?.takeIf { it == MODE_SIZE || it == MODE_LENGTH } ?: MODE_SIZE,
        )
    }
    var system by rememberSaveable {
        mutableStateOf(
            args.prefill("system")?.takeIf { candidate ->
                ShoeSizeEngine.systems.any { it.first == candidate }
            } ?: "eu",
        )
    }
    var sizeText by rememberSaveable { mutableStateOf(args.prefill("sizeText") ?: "42") }
    var lengthText by rememberSaveable { mutableStateOf(args.prefill("lengthText") ?: "265") }

    val attempt: CalcResult<ShoeSizeEngine.ShoeMatch>? = when {
        mode == MODE_SIZE && sizeText.isBlank() -> null
        mode == MODE_LENGTH && lengthText.isBlank() -> null
        mode == MODE_SIZE -> ShoeSizeEngine.convert(audience, system, sizeText)
        else -> Num.parseOrNull(lengthText)?.let { ShoeSizeEngine.byFootLength(audience, it) }
            ?: err(
                ErrorKind.InvalidInput,
                stringResource(R.string.tools_convert_shoe_error_foot_length),
            )
    }
    val match = (attempt as? CalcResult.Ok)?.value
    val error = (attempt as? CalcResult.Err)?.error?.let { localizedEngineErrorWithTokens(it) }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                ShoeSizeEngine.Audience.MEN to stringResource(R.string.tools_convert_shoe_audience_men),
                ShoeSizeEngine.Audience.WOMEN to stringResource(R.string.tools_convert_shoe_audience_women),
                ShoeSizeEngine.Audience.CHILDREN to stringResource(R.string.tools_convert_shoe_audience_children),
            ),
            selected = audience,
            onSelect = { audience = it },
            label = stringResource(R.string.tools_convert_shoe_audience),
        )
        SegmentedChoice(
            options = listOf(
                MODE_SIZE to stringResource(R.string.tools_convert_shoe_known_size),
                MODE_LENGTH to stringResource(R.string.tools_convert_shoe_foot_length),
            ),
            selected = mode,
            onSelect = { mode = it },
            label = stringResource(R.string.tools_convert_shoe_find_by),
        )

        if (mode == MODE_SIZE) {
            SegmentedChoice(
                options = ShoeSizeEngine.systems.map { it.first to it.second },
                selected = system,
                onSelect = { system = it },
                label = stringResource(R.string.tools_convert_shoe_size_system),
            )
            NumberField(
                label = stringResource(
                    R.string.tools_convert_shoe_size_label,
                    audienceLabel(audience),
                ),
                value = sizeText,
                onValueChange = { sizeText = it },
                unit = ShoeSizeEngine.systems.first { it.first == system }.second,
                error = error,
            )
        } else {
            NumberField(
                label = stringResource(R.string.tools_convert_shoe_foot_length),
                value = lengthText,
                onValueChange = { lengthText = it },
                unit = "mm",
                error = error,
            )
        }

        if (match != null) {
            val row = match.row
            SectionCard(
                title = if (mode == MODE_SIZE) {
                    stringResource(
                        R.string.tools_convert_shoe_size_conversion_title,
                        audienceLabel(audience),
                    )
                } else {
                    stringResource(
                        R.string.tools_convert_shoe_length_conversion_title,
                        audienceLabel(audience),
                    )
                },
            ) {
                ResultRow(label = "EU", value = row.eu, emphasis = true)
                ResultRow(label = "US", value = row.us, emphasis = true)
                ResultRow(label = "UK", value = row.uk, emphasis = true)
                ResultRow(label = "JP", value = row.jp, unit = "cm", emphasis = true)
                ResultRow(
                    label = stringResource(R.string.tools_convert_shoe_foot_length),
                    value = row.footLengthMm.toString(),
                    unit = "mm",
                )
            }
            ResultCard(
                label = shoeSizeLabel,
                value = "EU ${row.eu} · US ${row.us} · UK ${row.uk}",
                caption = stringResource(
                    R.string.tools_convert_shoe_caption,
                    row.footLengthMm,
                    row.jp,
                ),
                onCopy = { copy(it, shoeSizeLabel) },
                copyValue = "EU ${row.eu}, US ${row.us}, UK ${row.uk}, JP ${row.jp}",
                onSave = {
                    args.onRecord.record(
                        if (mode == MODE_SIZE) {
                            "${audience.label} $system ${sizeText.trim()}"
                        } else {
                            "${audience.label} foot ${lengthText.trim()} mm"
                        },
                        "EU ${row.eu} / US ${row.us} / UK ${row.uk} / JP ${row.jp}",
                        mapOf(
                            "audience" to audience.name,
                            "mode" to mode,
                            "system" to system,
                            "sizeText" to sizeText,
                            "lengthText" to lengthText,
                        ),
                    )
                },
            )
        }

        val table = ShoeSizeEngine.rowsFor(audience)
        ResultRow(
            label = stringResource(
                R.string.tools_convert_shoe_listed_range,
                audienceLabel(audience).lowercase(),
            ),
            value = "EU ${table.first().eu}–${table.last().eu}",
        )
        ResultRow(
            label = stringResource(R.string.tools_convert_shoe_foot_lengths),
            value = "${table.first().footLengthMm}–${table.last().footLengthMm} mm",
        )

        // The listed-range rows above are result data; the prose moves into
        // the one shared explainer card with the localized engine note first.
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
                    add(stringResource(R.string.tools_convert_shoe_last_info))
                    add(stringResource(R.string.tools_convert_shoe_measure_info))
                },
            ),
        )
    }
}
