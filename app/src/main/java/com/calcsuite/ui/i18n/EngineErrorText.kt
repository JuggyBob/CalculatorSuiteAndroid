package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Resolve one engine error carrier against its canonical English message.
 *
 * The rules are exactly those of [localizedText]: no carrier, an unregistered
 * key, or a template whose positional placeholders do not match the carrier's
 * arguments all return [fallback]. Passing an English message as [fallback]
 * therefore keeps unmigrated errors byte-identical.
 */
@Composable
fun localizedEngineError(carrier: EngineErrorMessage?, fallback: String?): String? {
    if (carrier == null) return fallback
    return localizedText(
        LocalizedText(carrier.key, carrier.args),
        fallback,
        { EngineErrorRes.idFor(it) },
    )
}

/** Resolve a [CalcError], using its English [CalcError.message] as fallback. */
@Composable
fun localizedEngineError(error: CalcError): String =
    localizedEngineError(error.l10n, error.message) ?: error.message

/**
 * As [localizedEngineError], but also maps canonical English arguments injected
 * into the translated template (audiences, part names, conjunctions, …) through
 * [localizedToken]. Compound arguments joined by the canonical " and " are
 * mapped part by part so the connector is localized as well.
 */
@Composable
fun localizedEngineErrorWithTokens(carrier: EngineErrorMessage?, fallback: String?): String? {
    if (carrier == null) return fallback
    val args = ArrayList<Any>(carrier.args.size)
    for (arg in carrier.args) {
        if (arg is String) {
            val parts = arg.split(" and ")
            val mapped = StringBuilder()
            for (partIndex in parts.indices) {
                // 24-4 (Low): the connector is localized too, not just the parts.
                if (partIndex > 0) mapped.append(' ').append(localizedToken("and")).append(' ')
                mapped.append(localizedToken(parts[partIndex]))
            }
            args.add(mapped.toString())
        } else {
            args.add(arg)
        }
    }
    return localizedText(
        LocalizedText(carrier.key, args),
        fallback,
        { EngineErrorRes.idFor(it) },
    )
}

/** Token-aware variant for one [CalcError] at a screen render seam. */
@Composable
fun localizedEngineErrorWithTokens(error: CalcError): String =
    localizedEngineErrorWithTokens(error.l10n, error.message) ?: error.message

/** Convenience overload for a [CalcResult.Err] at a screen render seam. */
@Composable
fun localizedEngineError(error: CalcResult.Err): String = localizedEngineError(error.error)
