package com.calcsuite.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Keeps the circuit that was being worked on, so that it is still there when
 * the tool is opened again.
 *
 * The circuit is kept as the text written by the circuit's own codec, under
 * the name of the tool it belongs to, so that each tool can have its own
 * circuit without one overwriting another.
 */
class CircuitRepository(context: Context) {

    private val store = context.appDataStore

    /** The circuit saved for a tool, read back. An invalid id has no circuit. */
    fun circuit(toolId: String): Flow<String?> {
        if (!CircuitLimits.isValidToolId(toolId)) return flowOf(null)
        return store.data.map { prefs -> prefs[circuitKey(toolId)] }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(null)
            }
    }

    /** Saves the circuit of a tool; invalid ids and oversized text are ignored. */
    suspend fun save(toolId: String, encoded: String) {
        if (!CircuitLimits.isValidToolId(toolId) || !CircuitLimits.encodedWithinLimit(encoded)) return
        store.edit { prefs -> prefs[circuitKey(toolId)] = encoded }
    }

    /** Forgets the circuit of a tool. */
    suspend fun clear(toolId: String) {
        if (!CircuitLimits.isValidToolId(toolId)) return
        store.edit { prefs -> prefs.remove(circuitKey(toolId)) }
    }

    private fun circuitKey(toolId: String) = stringPreferencesKey(CircuitLimits.circuitKey(toolId))
}
