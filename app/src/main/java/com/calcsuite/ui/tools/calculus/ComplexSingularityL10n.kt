package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.ComplexAnalysis
import com.calcsuite.engine.advanced.LocalizedText

/** Stable carriers for the six complex singularity classifications. */
object ComplexSingularityL10n {
    fun label(singularity: ComplexAnalysis.Singularity): LocalizedText = when (singularity) {
        ComplexAnalysis.Singularity.REGULAR ->
            LocalizedText("explain_calculus_singularity_regular")
        ComplexAnalysis.Singularity.REMOVABLE ->
            LocalizedText("explain_calculus_singularity_removable")
        ComplexAnalysis.Singularity.SIMPLE_POLE ->
            LocalizedText("explain_calculus_singularity_simple_pole")
        ComplexAnalysis.Singularity.POLE ->
            LocalizedText("explain_calculus_singularity_pole")
        ComplexAnalysis.Singularity.ESSENTIAL ->
            LocalizedText("explain_calculus_singularity_essential")
        ComplexAnalysis.Singularity.UNKNOWN ->
            LocalizedText("explain_calculus_singularity_unknown")
    }
}
