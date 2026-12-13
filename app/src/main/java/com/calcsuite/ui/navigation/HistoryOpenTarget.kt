package com.calcsuite.ui.navigation

import java.util.Locale

/**
 * Where opening a saved history entry should take the user.
 *
 * The two calculators record their results in history under ids that are not in
 * [com.calcsuite.data.ToolRegistry]. Sending those ids to the tool host used to
 * end at the "Tool unavailable" screen, even though the answer belongs to a
 * screen the app does have: the standard calculator and the scientific
 * calculator. Older releases used other spellings for the same two screens, so
 * those aliases resolve here as well.
 *
 * Every other id — a registry tool, an AI id, or one from a future build — stays
 * on the tool-host route. That keeps the existing behaviour (including the
 * "not in this build" notice for genuinely unknown ids) untouched.
 *
 * This is pure Kotlin: no Compose, no Android resources and no device, so the
 * mapping can be asserted by a JVM test.
 */
sealed interface HistoryOpenTarget {

    /** The main calculator screen (the Calculator dock tab). */
    data object Calculator : HistoryOpenTarget

    /** The dedicated scientific calculator screen. */
    data object Scientific : HistoryOpenTarget

    /** The AI problem solver screen (27-F1: ai.solve entries dead-ended at the tool host). */
    data object AiSolver : HistoryOpenTarget

    /** A normal tool, opened by the tool host with the id kept verbatim. */
    data class Tool(val toolId: String) : HistoryOpenTarget

    companion object {
        const val STANDARD_TOOL_ID = "calc.standard"
        const val SCIENTIFIC_TOOL_ID = "calc.scientific"

        /**
         * Ids that mean the plain calculator. The first two are the current and
         * the explicit historical spelling; the bare names are kept because
         * early records used the screen/route name as the tool id.
         */
        private val STANDARD_IDS = setOf(
            "calc",
            "calc.basic",
            STANDARD_TOOL_ID,
            "calculator",
            "calculator.basic",
            "calculator.standard",
            "basic.calculator",
            "calculator.main",
            "main",
            "standard",
        )

        /** Ids that mean the AI problem solver screen. */
        private val AI_IDS = setOf("ai.solve", "ai.solver")

        /** Ids that mean the scientific calculator. */
        private val SCIENTIFIC_IDS = setOf(
            "scientific",
            "scientific.calculator",
            "sci",
            "calc.sci",
            SCIENTIFIC_TOOL_ID,
            "calculator.sci",
            "calculator.scientific",
        )

        /**
         * Resolves one stored tool id. Matching is case-insensitive and treats
         * '_' and '-' like '.', so records written by an older build with a
         * different separator still open the right screen.
         *
         * The original id is preserved for [Tool] targets: the tool host and
         * the hand-off both use exactly what the entry stored.
         */
        fun forToolId(toolId: String): HistoryOpenTarget {
            val id = toolId.trim().lowercase(Locale.ROOT).replace('_', '.').replace('-', '.')
            return when {
                id in SCIENTIFIC_IDS -> Scientific
                id in STANDARD_IDS -> Calculator
                id in AI_IDS -> AiSolver
                else -> Tool(toolId)
            }
        }
    }
}
