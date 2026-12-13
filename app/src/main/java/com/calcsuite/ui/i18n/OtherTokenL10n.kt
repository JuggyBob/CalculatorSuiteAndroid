package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.other.FuelUnit
import com.calcsuite.engine.other.Quantity
import java.util.Locale

/**
 * Compose-layer token mapper for the `other` category engines (Ohm's law and
 * mileage). The engines keep their canonical English enum labels; this file
 * only swaps those labels for localized resource strings at the screen seam.
 * Symbols, formulas, numbers and unit identities are never rewritten, and an
 * unmapped token falls back to the original engine value.
 */
object OtherTokenL10n {
    private val IDS: Map<String, Int> = mapOf(
        // Ohm's-law quantity names (errors and notes pass them lowercased).
        "voltage" to R.string.tools_electrical_ohms_quantity_voltage,
        "current" to R.string.tools_electrical_ohms_quantity_current,
        "resistance" to R.string.tools_electrical_ohms_quantity_resistance,
        "power" to R.string.tools_electrical_ohms_quantity_power,
        // Mileage fuel-unit names; the symbols L / gal (US) / gal (UK) stay literal.
        "litres" to R.string.tools_misc_fuel_unit_litres,
        "us gallons" to R.string.tools_misc_fuel_unit_us_gallons,
        "imperial gallons" to R.string.tools_misc_fuel_unit_imperial_gallons,
    )

    /** Resolve a canonical English label case-insensitively to a resource id. */
    fun idFor(english: String): Int? = IDS[english.trim().lowercase(Locale.ROOT)]
}

/** Map one English token, keeping the original value when no key exists. */
@Composable
fun localizedOtherToken(value: String): String {
    val id = OtherTokenL10n.idFor(value) ?: return value
    return stringResource(id)
}

/** Localized label for one Ohm's-law quantity picker option. */
@Composable
fun localizedQuantity(quantity: Quantity): String = localizedOtherToken(quantity.label)

/** Localized label for one mileage fuel-unit picker option. */
@Composable
fun localizedFuelUnit(unit: FuelUnit): String = localizedOtherToken(unit.label)

/** Resolve an `other` error carrier after mapping its string arguments. */
@Composable
fun localizedOtherError(carrier: EngineErrorMessage?, fallback: String?): String? {
    if (carrier == null) return fallback
    val mapped = carrier.copy(
        args = carrier.args.map { if (it is String) localizedOtherToken(it) else it },
    )
    return localizedEngineError(mapped, fallback)
}

/** Resolve an `other` explanation note after mapping its string arguments. */
@Composable
fun localizedOtherText(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val mapped = text.copy(
        args = text.args.map { if (it is String) localizedOtherToken(it) else it },
    )
    return localizedText(mapped, fallback)
}

/**
 * Resolve an engine-registry explanation note after mapping its string
 * arguments. Mileage notes live in [EngineExplanationRes], unlike the
 * Ohm's-law notes above, which live in [ExplanationRes].
 */
@Composable
fun localizedOtherEngineText(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val mapped = text.copy(
        args = text.args.map { if (it is String) localizedOtherToken(it) else it },
    )
    return localizedEngineText(mapped, fallback)
}

/**
 * Per-item fallback for indexed engine lists whose arguments may be tokens.
 * Used for mileage notes, whose keys are in [EngineExplanationRes], so this
 * resolves through [localizedOtherEngineText] rather than [localizedOtherText].
 */
@Composable
fun localizedOtherNotes(english: List<String>, resolve: (String) -> LocalizedText?): List<String> {
    val resolved = english.map { localizedOtherEngineText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}
