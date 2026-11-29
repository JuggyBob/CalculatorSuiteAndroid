package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Tax step resolver for the two extract-direction rows that the shared
 * device prose mapper did not cover. The adding-direction patterns are
 * delegated to [DeviceExplanationProse]; values, ÷, −, × and % stay literal.
 */
object FinanceStepL10n {
    private val NET = Regex("""^net = (.+?) ÷ \(1 \+ (.+?)%\) = (.+)$""")
    private val TAX = Regex("""^tax = (.+?) − (.+?) = (.+)$""")

    fun taxStep(english: String): LocalizedText? {
        DeviceExplanationProse.taxStep(english)?.let { return it }
        NET.matchEntire(english)?.let {
            return LocalizedText(
                "explain_finance_tax_step_net",
                listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3]),
            )
        }
        TAX.matchEntire(english)?.let {
            return LocalizedText(
                "explain_finance_tax_step_tax_extract",
                listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3]),
            )
        }
        return null
    }
}
