package com.calcsuite.data

import java.util.Locale

/** The outcome of checking a candidate preset name. */
sealed interface PresetNameResult {
    /** The trimmed, whitespace-collapsed name to store. */
    data class Valid(val name: String) : PresetNameResult

    data object Blank : PresetNameResult
    data object TooLong : PresetNameResult
    data object HasControlChar : PresetNameResult

    /** Case-insensitive match with another preset of the same tool. */
    data object Duplicate : PresetNameResult
}

/** Pure name validation shared by save, overwrite and rename. */
object PresetNames {

    /** Trim and collapse internal runs of whitespace to a single space. */
    fun normalize(value: String): String = value.trim().replace(Regex("\\s+"), " ")

    /**
     * Validate [candidate] against the presets of [toolId].
     *
     * Control characters are rejected on the raw text *before* whitespace is
     * collapsed: a line break would otherwise become an ordinary space and
     * break the promise of a one-line row. [excludingId] lets a rename keep
     * its own current name valid.
     */
    fun validate(
        candidate: String,
        existing: List<CircuitPreset>,
        toolId: String,
        excludingId: String? = null,
    ): PresetNameResult {
        if (candidate.any { Character.isISOControl(it) }) return PresetNameResult.HasControlChar
        val name = normalize(candidate)
        if (name.isEmpty()) return PresetNameResult.Blank
        if (name.length > PresetLimits.MAX_NAME_LENGTH) return PresetNameResult.TooLong
        val key = name.lowercase(Locale.ROOT)
        if (existing.any { preset ->
            preset.id != excludingId &&
                preset.toolId == toolId &&
                preset.name.lowercase(Locale.ROOT) == key
        }) {
            return PresetNameResult.Duplicate
        }
        return PresetNameResult.Valid(name)
    }
}
