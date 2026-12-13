package com.calcsuite.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/** A named, immutable-by-id snapshot of one circuit. */
data class CircuitPreset(
    val id: String,
    val toolId: String,
    val name: String,
    /** Circuit codec v2 text (an older v1 payload is read but never rewritten here). */
    val encoded: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Reading stored presets distinguishes no presets from a damaged document, and
 * also reports individual records that had to be skipped. Treat damage as an
 * empty list would let the next write silently erase recoverable data.
 */
sealed interface PresetDecode {
    data class Valid(val presets: List<CircuitPreset>, val skipped: Int) : PresetDecode
    data object Empty : PresetDecode
    data object Corrupt : PresetDecode
}

/** Failures a preset operation can report to the UI. */
enum class PresetError { SIZE, COUNT, IO, DECODE }

/** Result of one committed preset write. */
sealed interface PresetWriteResult {
    data object Saved : PresetWriteResult
    data class Failed(val error: PresetError) : PresetWriteResult
}

/**
 * Persists named circuit snapshots as a JSON array inside the shared
 * `calcsuite` DataStore. Array position is display order: index 0 is the most
 * recently saved or renamed preset. Identity is always the generated [id], so
 * a rename or an overwrite can never create a duplicate record.
 */
class CircuitPresetRepository(context: Context) {

    private val store = context.appDataStore

    /** Presets belonging to one tool, newest-updated first. */
    fun presets(toolId: String): Flow<List<CircuitPreset>> = store.data.map { prefs ->
        when (val decoded = PresetDocument.decodeChecked(prefs[KEY_PRESETS] ?: "")) {
            is PresetDecode.Valid -> decoded.presets.filter { it.toolId == toolId }
            else -> emptyList()
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(emptyList())
    }

    /** True when the stored document is unreadable or lost some records. */
    val corrupt: Flow<Boolean> = store.data.map { prefs ->
        when (val decoded = PresetDocument.decodeChecked(prefs[KEY_PRESETS] ?: "")) {
            is PresetDecode.Valid -> decoded.skipped > 0
            is PresetDecode.Corrupt -> true
            PresetDecode.Empty -> false
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(false)
    }

    /**
     * Save a new preset or overwrite the one with the same (case-insensitive)
     * name. An overwrite keeps the original id and creation time and moves the
     * row to the front.
     */
    suspend fun saveAs(toolId: String, name: String, encoded: String, now: Long): PresetWriteResult =
        write { prefs, current ->
            val normalized = PresetNames.normalize(name)
            val key = normalized.lowercase(Locale.ROOT)
            val existing = current.indexOfFirst {
                it.toolId == toolId && it.name.lowercase(Locale.ROOT) == key
            }
            if (existing >= 0) {
                val old = current[existing]
                listOf(old.copy(name = normalized, encoded = encoded, updatedAt = now)) +
                    current.filterIndexed { i, _ -> i != existing }
            } else {
                listOf(
                    CircuitPreset(
                        id = UUID.randomUUID().toString(),
                        toolId = toolId,
                        name = normalized,
                        encoded = encoded,
                        createdAt = now,
                        updatedAt = now,
                    ),
                ) + current
            }
        }

    /**
     * Rename in place by id, keeping the circuit and both original times.
     * 26-F14 (Low): a missing id is a failure, not a no-op success — if the
     * preset was deleted or skipped between list load and rename, the caller
     * must hear DECODE instead of being told the rename saved.
     */
    suspend fun rename(id: String, name: String, now: Long): PresetWriteResult =
        write { _, current ->
            PresetDocument.renamed(current, id, name, now)
                ?: throw MissingPresetException()
        }

    /** Remove one record by id. Other records keep their order. */
    suspend fun remove(id: String): PresetWriteResult =
        write { _, current -> current.filterNot { it.id == id } }

    // 26-F2 leftover (Low): clear/discardBackup were bare store.edit calls,
    // so a disk or DataStore failure escaped as a crash. They now degrade
    // like HistoryRepository's writes; cancellation always propagates.
    private suspend fun editSafely(block: (MutablePreferences) -> Unit) {
        try {
            store.edit { prefs -> block(prefs) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Degrade: keep the app running with the presets it already has.
        }
    }

    /** Raised inside a write transaction when a rename target is absent (26-F14). */
    private class MissingPresetException : Exception("preset not found")

    /** Test/setup helper: forget every preset and any quarantined copy. */
    suspend fun clear() = editSafely { prefs ->
        prefs.remove(KEY_PRESETS)
        prefs.remove(KEY_PRESETS_BACKUP)
    }

    /** Discards the quarantined copy after the person has been warned. */
    suspend fun discardBackup() = editSafely { prefs -> prefs.remove(KEY_PRESETS_BACKUP) }

    /**
     * One atomic read-modify-write. Callers serialize these with a Mutex so a
     * save and a rename issued in quick succession cannot interleave at the
     * flow level. A document that was corrupt or lost records on decode is
     * copied to the backup key inside this transaction, before the main key can
     * be replaced, so data the readable list no longer holds stays recoverable.
     * The transformed list must pass [PresetWriteAdmission] before the key is
     * written. Cancellation is always rethrown; other failures are visible.
     */
    private suspend fun write(
        transform: (MutablePreferences, List<CircuitPreset>) -> List<CircuitPreset>,
    ): PresetWriteResult = try {
        var result: PresetWriteResult = PresetWriteResult.Failed(PresetError.IO)
        store.edit { prefs ->
            val raw = prefs[KEY_PRESETS] ?: ""
            val decoded = PresetDocument.decodeChecked(raw)
            // 26-F5 (Low): a damaged document too large to quarantine must
            // not be overwritten with no copy at all; leave the main key
            // untouched and report the decode failure.
            if (PresetDocument.blocksReplacement(decoded, raw)) {
                result = PresetWriteResult.Failed(PresetError.DECODE)
                return@edit
            }
            PresetDocument.quarantineFor(decoded, raw)?.let { prefs[KEY_PRESETS_BACKUP] = it }
            val current = (decoded as? PresetDecode.Valid)?.presets.orEmpty()
            val updated = transform(prefs, current)
            val admissionError = PresetWriteAdmission.errorFor(updated)
            if (admissionError != null) {
                result = PresetWriteResult.Failed(admissionError)
                return@edit
            }
            prefs[KEY_PRESETS] = PresetDocument.encode(updated)
            result = PresetWriteResult.Saved
        }
        result
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: MissingPresetException) {
        // 26-F14 (Low): the rename target was not in the stored list.
        PresetWriteResult.Failed(PresetError.DECODE)
    } catch (_: Exception) {
        PresetWriteResult.Failed(PresetError.IO)
    }

    companion object {
        private val KEY_PRESETS = stringPreferencesKey("circuit_presets_v1")
        private val KEY_PRESETS_BACKUP = stringPreferencesKey("circuit_presets_v1_corrupt_backup")
    }
}

/**
 * Pure admission gate for a candidate preset list. Every repository write
 * (save, overwrite, rename, delete) passes through this inside the DataStore
 * transaction, so no caller can persist a row that
 * `PresetDocument.readPreset` would later skip. Keeping it pure lets JVM unit
 * tests exercise the boundary without an Android context.
 */
object PresetWriteAdmission {
    /** The first reason [presets] cannot be stored, or null when it is safe. */
    fun errorFor(presets: List<CircuitPreset>): PresetError? {
        if (presets.size > PresetLimits.MAX_PRESETS) return PresetError.COUNT
        // An oversized circuit is skipped on read (skipped++), so admitting it
        // here would report success for a preset that silently disappears.
        if (presets.any { !PresetLimits.encodedWithinLimit(it.encoded) }) return PresetError.SIZE
        if (!PresetLimits.jsonWithinLimit(PresetDocument.encode(presets))) return PresetError.SIZE
        // Rows a read would skip must never be admitted, or a write would
        // report Saved for a preset that vanishes on reload. Duplicate ids
        // are skipped by the decoder, so they are refused here too.
        if (presets.map { it.id }.distinct().size != presets.size) return PresetError.DECODE
        if (presets.any {
                !PresetDocument.isValidRecord(
                    it.id,
                    it.toolId,
                    PresetNames.normalize(it.name),
                    it.encoded,
                    it.createdAt,
                    it.updatedAt,
                )
            }
        ) {
            return PresetError.DECODE
        }
        return null
    }
}

/** JSON document codec and validation for presets. Pure JVM code. */
object PresetDocument {

    /** Field names are the full property names so a backup stays readable. */
    fun encode(presets: List<CircuitPreset>): String {
        val array = JSONArray()
        presets.forEach { p ->
            array.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("toolId", p.toolId)
                    put("name", p.name)
                    put("encoded", p.encoded)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                },
            )
        }
        return array.toString()
    }

    /**
     * Read stored presets, keeping an empty list separate from a document that
     * could not be decoded. A bad record is skipped (and counted) rather than
     * poisoning the rest of the list; a bad document is reported as corrupt.
     * A corrupt `encoded` is deliberately not checked here: it is checked when
     * the preset is opened, so a codec regression cannot erase the row.
     */
    fun decodeChecked(json: String): PresetDecode {
        if (json.isBlank()) return PresetDecode.Empty
        if (!PresetLimits.jsonWithinLimit(json)) return PresetDecode.Corrupt
        return try {
            val array = JSONArray(json)
            val presets = ArrayList<CircuitPreset>(minOf(array.length(), PresetLimits.MAX_PRESETS))
            val ids = HashSet<String>()
            var skipped = 0
            for (i in 0 until array.length()) {
                if (presets.size >= PresetLimits.MAX_PRESETS) {
                    skipped++
                    continue
                }
                val obj = array.optJSONObject(i)
                val preset = if (obj == null) null else readPreset(obj)
                if (preset == null || !ids.add(preset.id)) {
                    skipped++
                    continue
                }
                presets.add(preset)
            }
            PresetDecode.Valid(presets, skipped)
            // Deeply nested JSON can exhaust the stack; that is unreadable too.
        } catch (_: StackOverflowError) {
            PresetDecode.Corrupt
        } catch (_: Exception) {
            PresetDecode.Corrupt
        }
    }

    /** A raw document worth keeping, or null when it is blank or too large. */
    fun quarantineRaw(raw: String): String? =
        raw.takeIf { it.isNotBlank() && it.length <= PresetLimits.MAX_BACKUP_RAW_LENGTH }

    /**
     * Whether a decoded document must be copied to the backup key before a
     * write can replace it. A decode that skipped a record is as damaged as a
     * wholly corrupt one: the raw text still holds a row the readable list no
     * longer contains (for example an oversized preset written by 4.0.0).
     * A healthy decode needs no copy, so repeated writes cannot overwrite an
     * earlier backup with a cleaned document.
     */
    fun needsQuarantine(decoded: PresetDecode): Boolean = when (decoded) {
        PresetDecode.Corrupt -> true
        is PresetDecode.Valid -> decoded.skipped > 0
        PresetDecode.Empty -> false
    }

    /** The backup copy a write must commit, or null when the document is healthy. */
    fun quarantineFor(decoded: PresetDecode, raw: String): String? =
        quarantineRaw(raw).takeIf { needsQuarantine(decoded) }

    /**
     * 26-F5 (Low): true when [decoded] is damaged but [raw] is too large to
     * quarantine ([PresetLimits.MAX_BACKUP_RAW_LENGTH]). Replacing the main
     * key anyway would erase the oversized document with no copy anywhere.
     */
    fun blocksReplacement(decoded: PresetDecode, raw: String): Boolean =
        needsQuarantine(decoded) && raw.isNotBlank() && quarantineRaw(raw) == null

    /**
     * 26-F14 (Low): the renamed list, or null when no preset has [id].
     * The renamed row keeps its circuit and creation time, takes the
     * normalised [name] and [now] as its update time, and moves to the front.
     */
    fun renamed(
        presets: List<CircuitPreset>,
        id: String,
        name: String,
        now: Long,
    ): List<CircuitPreset>? {
        val index = presets.indexOfFirst { it.id == id }
        if (index < 0) return null
        val old = presets[index]
        return listOf(old.copy(name = PresetNames.normalize(name), updatedAt = now)) +
            presets.filterIndexed { i, _ -> i != index }
    }

    /** Only well-formed records survive; null means skip this one. */
    private fun readPreset(obj: JSONObject): CircuitPreset? {
        val id = obj.optString("id")
        val toolId = obj.optString("toolId")
        val name = PresetNames.normalize(obj.optString("name"))
        val encoded = obj.optString("encoded")
        val createdAt = obj.optLong("createdAt", -1L)
        val updatedAt = obj.optLong("updatedAt", -1L)
        if (!isValidRecord(id, toolId, name, encoded, createdAt, updatedAt)) return null
        return CircuitPreset(id, toolId, name, encoded, createdAt, updatedAt)
    }

    /**
     * The field rules a stored record must satisfy to survive a read, with
     * [name] already normalised. Shared by [readPreset] and write admission
     * so a write can never persist a row the next read would skip.
     */
    fun isValidRecord(
        id: String,
        toolId: String,
        name: String,
        encoded: String,
        createdAt: Long,
        updatedAt: Long,
    ): Boolean =
        id.isNotBlank() && id.length <= 128 &&
            CircuitLimits.isValidToolId(toolId) &&
            name.isNotEmpty() && name.length <= PresetLimits.MAX_NAME_LENGTH &&
            name.none { Character.isISOControl(it) } &&
            encoded.isNotBlank() && PresetLimits.encodedWithinLimit(encoded) &&
            createdAt in 1L..MAX_PLAUSIBLE_TIMESTAMP &&
            updatedAt in 1L..MAX_PLAUSIBLE_TIMESTAMP

    /** Roughly year 5138; anything beyond this is a damaged timestamp. */
    private const val MAX_PLAUSIBLE_TIMESTAMP = 100_000_000_000_000L
}
