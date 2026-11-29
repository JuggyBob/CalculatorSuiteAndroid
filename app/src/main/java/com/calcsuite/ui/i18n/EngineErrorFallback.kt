package com.calcsuite.ui.i18n

import com.calcsuite.core.EngineErrorMessage

/**
 * Pure fallback rules for engine error localization, shared by the Compose
 * resolver and its JVM tests. No Android runtime and no Compose are involved.
 *
 * A static template (no positional placeholders) accepts no arguments; a
 * templated one requires exactly the indexes 1..args.size. Any mismatch —
 * missing carrier, missing template, bad or missing argument — returns the
 * canonical English [fallback], so an error can never be blank or half-
 * formatted.
 */
object EngineErrorFallback {

    /** Resolve an already-read [template] for [args], or keep [fallback]. */
    fun resolve(template: String?, args: List<Any>, fallback: String?): String? {
        if (template == null) return fallback
        return ExplanationFormat.format(template, args) ?: fallback
    }

    /** Resolve a carrier with its template; a missing carrier keeps [fallback]. */
    fun resolve(carrier: EngineErrorMessage?, template: String?, fallback: String?): String? {
        if (carrier == null) return fallback
        return resolve(template, carrier.args, fallback)
    }
}
