package com.calcsuite.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * A full CalcSuite backup snapshot: one versioned bundle holding settings,
 * favourites/recents, history, circuit presets and the current circuit.
 * The AI provider key is deliberately NOT part of it (it is encrypted for
 * this device only and cannot be restored elsewhere; it is never exported).
 *
 * Serialised as a zip of small JSON files (see BackupIO): manifest.json
 * carries schemaVersion/appVersion/exportedAt, the rest carry one section
 * each. Forward compatibility: unknown fields and unknown files are ignored,
 * missing sections default to empty. A backup from a NEWER schema than this
 * build understands is refused rather than half-imported.
 */
data class BackupSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String,
    val exportedAt: Long,
    /** Raw setting values by their storage key name (theme_mode, accent, ...). */
    val settings: Map<String, String>,
    val favourites: List<String>,
    val recents: List<String>,
    val history: List<HistoryEntry>,
    val presets: List<CircuitPreset>,
    val currentCircuit: String?,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        /** The only tool that owns circuit presets/current circuit today. */
        const val CIRCUIT_TOOL_ID = "other.electrical_circuits"
    }
}

class BackupException(message: String) : Exception(message)

object BackupJson {

    fun manifestJson(snapshot: BackupSnapshot): String = JSONObject()
        .put("schemaVersion", snapshot.schemaVersion)
        .put("appVersion", snapshot.appVersion)
        .put("exportedAt", snapshot.exportedAt)
        .put("kind", "calcsuite-backup")
        .toString()

    fun settingsJson(snapshot: BackupSnapshot): String =
        JSONObject(snapshot.settings as Map<*, *>).toString()

    fun favouritesJson(snapshot: BackupSnapshot): String = JSONObject()
        .put("favourites", JSONArray(snapshot.favourites))
        .put("recents", JSONArray(snapshot.recents))
        .toString()

    fun historyJson(snapshot: BackupSnapshot): String = JSONArray().also { array ->
        for (entry in snapshot.history) {
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("toolId", entry.toolId)
                    .put("toolTitle", entry.toolTitle)
                    .put("category", entry.category)
                    .put("input", entry.input)
                    .put("result", entry.result)
                    .put("timestamp", entry.timestamp)
                    .put("values", JSONObject(entry.values as Map<*, *>)),
            )
        }
    }.toString()

    fun circuitsJson(snapshot: BackupSnapshot): String = JSONObject().also { root ->
        val presets = JSONArray()
        for (preset in snapshot.presets) {
            presets.put(
                JSONObject()
                    .put("id", preset.id)
                    .put("toolId", preset.toolId)
                    .put("name", preset.name)
                    .put("encoded", preset.encoded)
                    .put("createdAt", preset.createdAt)
                    .put("updatedAt", preset.updatedAt),
            )
        }
        root.put("presets", presets)
        root.put("current", snapshot.currentCircuit ?: JSONObject.NULL)
    }.toString()

    fun parseManifest(text: String): Triple<Int, String, Long> {
        val obj = runCatching { JSONObject(text) }.getOrNull()
            ?: throw BackupException("manifest.json is not valid JSON.")
        if (obj.optString("kind") != "calcsuite-backup") {
            throw BackupException("This file is not a CalcSuite backup.")
        }
        val version = obj.optInt("schemaVersion", -1)
        if (version < 0) throw BackupException("manifest.json has no schemaVersion.")
        if (version > BackupSnapshot.CURRENT_SCHEMA_VERSION) {
            throw BackupException(
                "This backup was made by a newer CalcSuite (schema $version); " +
                    "update the app before importing it.",
            )
        }
        return Triple(version, obj.optString("appVersion"), obj.optLong("exportedAt", 0L))
    }

    fun parseSettings(text: String?): Map<String, String> {
        if (text == null) return emptyMap()
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val out = mutableMapOf<String, String>()
        for (key in obj.keys()) {
            out[key] = obj.opt(key)?.toString() ?: continue
        }
        return out
    }

    fun parseFavourites(text: String?): Pair<List<String>, List<String>> {
        if (text == null) return emptyList<String>() to emptyList()
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList<String>() to emptyList()
        fun strings(name: String): List<String> {
            val array = obj.optJSONArray(name) ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
        }
        return strings("favourites") to strings("recents")
    }

    fun parseHistory(text: String?): List<HistoryEntry> {
        if (text == null) return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<HistoryEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val valuesObj = obj.optJSONObject("values")
            val values = mutableMapOf<String, String>()
            if (valuesObj != null) {
                for (key in valuesObj.keys()) {
                    values[key] = valuesObj.opt(key)?.toString() ?: continue
                }
            }
            out.add(
                HistoryEntry(
                    id = obj.optLong("id", 0L),
                    toolId = obj.optString("toolId"),
                    toolTitle = obj.optString("toolTitle"),
                    category = obj.optString("category"),
                    input = obj.optString("input"),
                    result = obj.optString("result"),
                    timestamp = obj.optLong("timestamp", 0L),
                    values = values,
                ),
            )
        }
        return out
    }

    fun parseCircuits(
        text: String?,
    ): Pair<List<CircuitPreset>, String?> {
        if (text == null) return emptyList<CircuitPreset>() to null
        val obj = runCatching { JSONObject(text) }.getOrNull()
            ?: return emptyList<CircuitPreset>() to null
        val presets = mutableListOf<CircuitPreset>()
        val array = obj.optJSONArray("presets")
        if (array != null) {
            for (i in 0 until array.length()) {
                val p = array.optJSONObject(i) ?: continue
                val name = p.optString("name")
                val encoded = p.optString("encoded")
                if (name.isBlank() || encoded.isBlank()) continue
                presets.add(
                    CircuitPreset(
                        id = p.optString("id", "imported-$i"),
                        toolId = p.optString("toolId", BackupSnapshot.CIRCUIT_TOOL_ID),
                        name = name,
                        encoded = encoded,
                        createdAt = p.optLong("createdAt", 0L),
                        updatedAt = p.optLong("updatedAt", 0L),
                    ),
                )
            }
        }
        val current = if (obj.isNull("current")) null else obj.optString("current").takeIf { it.isNotBlank() }
        return presets to current
    }
}

/** Merge helpers for the import "merge" mode. Pure and unit-tested. */
object BackupMerge {

    /** Union by id (current wins on conflict), newest first, capped. */
    fun mergeHistory(
        current: List<HistoryEntry>,
        imported: List<HistoryEntry>,
    ): List<HistoryEntry> {
        val currentIds = current.map { it.id }.toSet()
        val merged = current + imported.filter { it.id !in currentIds }
        return merged.sortedByDescending { it.timestamp }.take(HistoryLimits.MAX_ENTRIES)
    }

    /** Current order first, then imported ids not already present. */
    fun mergeIds(current: List<String>, imported: List<String>): List<String> =
        (current + imported.filter { it !in current }).distinct()
}
