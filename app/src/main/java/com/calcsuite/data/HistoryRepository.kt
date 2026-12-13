package com.calcsuite.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** One recorded calculation. */
data class HistoryEntry(
    val id: Long,
    val toolId: String,
    val toolTitle: String,
    val category: String,
    /** Expression or a human-readable summary of the inputs. */
    val input: String,
    val result: String,
    val timestamp: Long,
    /**
     * The values the calculation was made from, by the name the tool's own
     * fields use.
     *
     * They are what lets a saved calculation open its tool with the problem
     * already in it. An entry saved before this was kept has none, and opens
     * the tool with that tool's own defaults.
     */
    val values: Map<String, String> = emptyMap(),
)

/**
 * Reading stored history distinguishes an empty history from a damaged one.
 * A parse failure must never be reported as "no history": the next write would
 * then silently overwrite recoverable data.
 */
sealed interface HistoryDecode {
    /** [skipped] counts entries and values dropped while decoding. */
    data class Valid(val entries: List<HistoryEntry>, val skipped: Int = 0) : HistoryDecode
    data object Empty : HistoryDecode
    data object Corrupt : HistoryDecode
}

/**
 * Persists the calculation history as a JSON array inside DataStore so that it
 * survives restarts. Capped at [MAX_ENTRIES]; oldest entries are dropped first.
 */
class HistoryRepository internal constructor(private val store: DataStore<Preferences>) {

    constructor(context: Context) : this(context.appDataStore)

    val history: Flow<List<HistoryEntry>> = store.data.map { prefs ->
        when (val decoded = decodeChecked(prefs[KEY_HISTORY] ?: "")) {
            is HistoryDecode.Valid -> decoded.entries
            else -> emptyList()
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(emptyList())
    }

    /** True when the stored history document is present but cannot be read. */
    val corruptHistory: Flow<Boolean> = store.data.map { prefs ->
        needsQuarantine(decodeChecked(prefs[KEY_HISTORY] ?: ""))
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(false)
    }

    /**
     * Runs one history write. A storage failure loses that write but must not
     * crash the caller; cancellation always propagates.
     */
    private suspend fun editSafely(block: (MutablePreferences) -> Unit) {
        try {
            store.edit { prefs -> block(prefs) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Degrade: keep the app running with the history it already has.
        }
    }

    suspend fun add(entry: HistoryEntry) = editSafely { prefs ->
        val raw = prefs[KEY_HISTORY] ?: ""
        val decoded = decodeChecked(raw)
        // 26-F5 (Low): a damaged document too large to quarantine is left
        // untouched instead of being overwritten with no copy at all. The
        // next write (or the explicit clear) can still deal with it.
        if (blocksReplacement(decoded, raw)) return@editSafely
        // Quarantine a lossy/corrupt document before replacing it, so dropped
        // records stay recoverable instead of being silently erased.
        quarantineFor(decoded, raw)?.let { prefs[KEY_HISTORY_BACKUP] = it }
        val current = (decoded as? HistoryDecode.Valid)?.entries.orEmpty()
        // Bound the new entry before it is written, so nothing oversized can
        // accumulate even if a tool passes a very long summary or result.
        val bounded = entry.copy(
            input = HistoryLimits.limitText(entry.input),
            result = HistoryLimits.limitText(entry.result),
            values = HistoryLimits.limitValues(entry.values),
        )
        val updated = HistoryLimits.limitEntries(listOf(bounded) + current)
        prefs[KEY_HISTORY] = encodeWithinLimit(updated)
    }

    /**
     * Records a result that was copied, so that it is in the history like any
     * other calculation.
     *
     * Only the text of the answer is kept: the picture the problem was read
     * from is never stored. A long answer is cut to the same [HistoryLimits]
     * bound as any other result, so one copy cannot grow the history forever.
     */
    suspend fun addCopy(text: String) = add(
        HistoryEntry(
            id = System.currentTimeMillis() * 1000 + (0..999).random(),
            toolId = "ai.solve",
            toolTitle = "AI problem solver",
            category = "Calculator",
            input = "Problem solved from a picture",
            result = HistoryLimits.limitText(text),
            timestamp = System.currentTimeMillis(),
        ),
    )

    suspend fun remove(id: Long) = editSafely { prefs ->
        val raw = prefs[KEY_HISTORY] ?: ""
        val decoded = decodeChecked(raw)
        // 26-F5 (Low): see add() — never replace an unquarantinable document.
        if (blocksReplacement(decoded, raw)) return@editSafely
        quarantineFor(decoded, raw)?.let { prefs[KEY_HISTORY_BACKUP] = it }
        val current = (decoded as? HistoryDecode.Valid)?.entries.orEmpty()
        prefs[KEY_HISTORY] = encodeWithinLimit(current.filterNot { it.id == id })
    }

    suspend fun clear() = editSafely { prefs ->
        prefs.remove(KEY_HISTORY)
        prefs.remove(KEY_HISTORY_BACKUP)
    }

    /** Backup restore: replaces the whole history with sanitised entries. */
    suspend fun replaceAll(entries: List<HistoryEntry>) = editSafely { prefs ->
        val raw = prefs[KEY_HISTORY] ?: ""
        quarantineFor(decodeChecked(raw), raw)?.let { prefs[KEY_HISTORY_BACKUP] = it }
        val bounded = HistoryLimits.limitEntries(
            entries.map { entry ->
                entry.copy(
                    toolTitle = HistoryLimits.limitText(entry.toolTitle),
                    category = HistoryLimits.limitText(entry.category),
                    input = HistoryLimits.limitText(entry.input),
                    result = HistoryLimits.limitText(entry.result),
                    values = HistoryLimits.limitValues(entry.values),
                )
            },
        )
        prefs[KEY_HISTORY] = encodeWithinLimit(bounded)
    }

    /** Discards the quarantined copy after the person has been warned. */
    suspend fun discardBackup() = editSafely { prefs -> prefs.remove(KEY_HISTORY_BACKUP) }

    companion object {
        const val MAX_ENTRIES = HistoryLimits.MAX_ENTRIES
        private val KEY_HISTORY = stringPreferencesKey("history_v1")
        private val KEY_HISTORY_BACKUP = stringPreferencesKey("history_v1_corrupt_backup")

        fun encode(entries: List<HistoryEntry>): String {
            val array = JSONArray()
            entries.forEach { e ->
                array.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("toolId", e.toolId)
                        put("toolTitle", e.toolTitle)
                        put("category", e.category)
                        put("input", e.input)
                        put("result", e.result)
                        put("timestamp", e.timestamp)
                        // The values, so that the calculation can be opened
                        // again with the problem in it. An entry saved
                        // before this was kept has none.
                        put(
                            "values",
                            JSONObject().apply {
                                e.values.forEach { (name, value) -> put(name, value) }
                            },
                        )
                    },
                )
            }
            return array.toString()
        }

        /**
         * Encodes the newest entries first, dropping the oldest until the
         * whole document fits in [HistoryLimits.MAX_STORED_JSON_LENGTH].
         */
        private fun encodeWithinLimit(entries: List<HistoryEntry>): String {
            var bounded = HistoryLimits.limitEntries(entries)
            var json = encode(bounded)
            while (json.length > HistoryLimits.MAX_STORED_JSON_LENGTH && bounded.isNotEmpty()) {
                bounded = bounded.dropLast(1)
                json = encode(bounded)
            }
            return json
        }

        /**
         * The values of an entry, read back.
         *
         * An entry that was saved before the values were kept has none, and
         * opens its tool with that tool's own defaults.
         */
        private fun readValues(obj: JSONObject?): Pair<Map<String, String>, Int> {
            if (obj == null) return emptyMap<String, String>() to 0
            val out = LinkedHashMap<String, String>(HistoryLimits.MAX_VALUES_PER_ENTRY)
            var dropped = 0
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val value = obj.opt(name)
                if (out.size >= HistoryLimits.MAX_VALUES_PER_ENTRY || value !is String || value.isBlank()) {
                    dropped++
                } else {
                    out[name] = HistoryLimits.limitValue(value)
                }
            }
            return out to dropped
        }

        /**
         * Reads stored history, keeping "no history" separate from a document
         * that could not be decoded. Oversized and deeply nested documents are
         * corrupt too: treating them as an empty list would erase them on the
         * next write.
         */
        fun decodeChecked(json: String): HistoryDecode {
            if (json.isBlank()) return HistoryDecode.Empty
            if (!HistoryLimits.jsonWithinLimit(json)) return HistoryDecode.Corrupt
            return try {
                val array = JSONArray(json)
                // A hostile document may contain far more entries than the cap.
                val count = minOf(array.length(), HistoryLimits.MAX_ENTRIES)
                var skipped = array.length() - count
                val entries = ArrayList<HistoryEntry>(count)
                for (i in 0 until count) {
                    val obj = array.optJSONObject(i)
                    if (obj == null) {
                        skipped++
                        continue
                    }
                    val (values, droppedValues) = readValues(obj.optJSONObject("values"))
                    skipped += droppedValues
                    entries.add(
                        HistoryEntry(
                            id = obj.optLong("id"),
                            toolId = obj.optString("toolId"),
                            toolTitle = obj.optString("toolTitle"),
                            category = obj.optString("category"),
                            input = HistoryLimits.limitText(obj.optString("input")),
                            result = HistoryLimits.limitText(obj.optString("result")),
                            timestamp = obj.optLong("timestamp"),
                            values = values,
                        ),
                    )
                }
                HistoryDecode.Valid(entries, skipped)
                // Deeply nested JSON can recurse until the stack is exhausted;
                // that is just as unreadable as malformed JSON.
            } catch (_: StackOverflowError) {
                HistoryDecode.Corrupt
            } catch (_: Exception) {
                HistoryDecode.Corrupt
            }
        }

        /** A raw document worth keeping, or null when it is blank or too large. */
        fun quarantineRaw(raw: String): String? =
            raw.takeIf { it.isNotBlank() && it.length <= HistoryLimits.MAX_BACKUP_RAW_LENGTH }

        /**
         * Whether a decoded document must be copied to the backup key before a
         * write can replace it. A decode that dropped records is as damaged as
         * a wholly corrupt one: the raw text still holds data the readable
         * list no longer contains. A healthy decode needs no copy, so repeated
         * writes cannot overwrite an earlier backup with a cleaned document.
         */
        fun needsQuarantine(decoded: HistoryDecode): Boolean = when (decoded) {
            HistoryDecode.Corrupt -> true
            is HistoryDecode.Valid -> decoded.skipped > 0
            HistoryDecode.Empty -> false
        }

        /** The backup copy a write must commit, or null when the document is healthy. */
        fun quarantineFor(decoded: HistoryDecode, raw: String): String? =
            quarantineRaw(raw).takeIf { needsQuarantine(decoded) }

        /**
         * 26-F5 (Low): true when [decoded] is damaged but [raw] is too large
         * to quarantine ([MAX_BACKUP_RAW_LENGTH]). A write that replaced the
         * main key anyway would destroy the oversized document with no copy
         * anywhere, so callers must leave the main key untouched instead.
         */
        fun blocksReplacement(decoded: HistoryDecode, raw: String): Boolean =
            needsQuarantine(decoded) && raw.isNotBlank() && quarantineRaw(raw) == null

        /** Entries for callers that only need the list; damage is an empty list. */
        fun decode(json: String): List<HistoryEntry> =
            (decodeChecked(json) as? HistoryDecode.Valid)?.entries ?: emptyList()
    }
}
