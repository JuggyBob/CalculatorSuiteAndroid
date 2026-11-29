package com.calcsuite.data

/**
 * Pure bounds for named circuit snapshots.
 *
 * Presets share the `calcsuite` DataStore with settings, history and the
 * current circuit, so one document must not be able to grow without limit.
 * These caps are deliberately stricter than [CircuitLimits] for the same
 * reason: 24 normal circuits are a few kilobytes, while 24 worst-case ones
 * must still fit inside the whole-document cap.
 */
object PresetLimits {
    /** Upper bound for the number of presets kept for one tool. */
    const val MAX_PRESETS = 24

    /** Upper bound for a preset's displayed name, in characters. */
    const val MAX_NAME_LENGTH = 60

    /** Upper bound for one encoded circuit inside a preset, in characters. */
    const val MAX_PRESET_ENCODED_LENGTH = 60_000

    /** Upper bound for the whole stored JSON document (about 2 MB). */
    const val MAX_STORED_JSON_LENGTH = 2_000_000

    /** Upper bound for a quarantined copy of an unreadable document. */
    const val MAX_BACKUP_RAW_LENGTH = MAX_STORED_JSON_LENGTH * 4

    /** True when a stored preset document is small enough to parse. */
    fun jsonWithinLimit(json: String): Boolean = json.length <= MAX_STORED_JSON_LENGTH

    /**
     * True when one encoded circuit is admissible for a preset. The general
     * circuit bound is kept as a first gate so a preset can never hold a text
     * the circuit codec itself would refuse.
     */
    fun encodedWithinLimit(encoded: String): Boolean =
        CircuitLimits.encodedWithinLimit(encoded) && encoded.length <= MAX_PRESET_ENCODED_LENGTH
}
