package com.calcsuite.ui.tools.convert

import androidx.compose.runtime.Composable
import com.calcsuite.engine.convert.families.EnergyFamily
import com.calcsuite.ui.tools.ToolArgs
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.ui.i18n.formatBaseNote

@Composable
fun EnergyToolScreen(args: ToolArgs) {
    val baseNote = stringResource(R.string.explain_convert_common_base_note)
    LinearConverterScreen(
        args = args,
        family = EnergyFamily,
        defaultFrom = "kJ",
        defaultTo = "kcal",
        formula = { from, to ->
            val f = EnergyFamily.factorBetween(from.id, to.id).valueOrNull()
            if (f != null) {
                "1 ${from.symbol} = ${f.stripTrailingZeros().toPlainString()} ${to.symbol}   " +
                    formatBaseNote(
                        baseNote,
                        from.factor.stripTrailingZeros().toPlainString(),
                        from.symbol,
                    )
            } else {
                "value → joule → value"
            }
        },
    )
}
