package com.calcsuite.ui.tools.electrical

import com.calcsuite.data.CircuitLimits
import com.calcsuite.data.CircuitRepository
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Persistence failures that must be visible rather than silently treated as saved. */
enum class CircuitSaveError { SIZE, IO }

/** Result of one ordered document write. */
sealed interface CircuitSaveResult {
    data object Saved : CircuitSaveResult
    data object Cleared : CircuitSaveResult
    data object Superseded : CircuitSaveResult
    data class Failed(val error: CircuitSaveError) : CircuitSaveResult
}

/** The document write seam, small enough to be backed by a fake in JVM tests. */
internal interface CircuitDocumentStore {
    suspend fun save(encoded: String)
    suspend fun clear()
}

/** Adapts the tool-keyed repository to the controller's write seam. */
internal fun CircuitRepository.asDocumentStore(toolId: String): CircuitDocumentStore =
    object : CircuitDocumentStore {
        override suspend fun save(encoded: String) = this@asDocumentStore.save(toolId, encoded)
        override suspend fun clear() = this@asDocumentStore.clear(toolId)
    }

/** Serializes circuit writes, migrates v1 once, and exposes a final flush operation. */
class CircuitDocumentController internal constructor(
    private val store: CircuitDocumentStore,
) {
    constructor(repository: CircuitRepository, toolId: String) : this(repository.asDocumentStore(toolId))

    private val mutex = Mutex()
    private var persistedRevision = -1
    private val _error = MutableStateFlow<CircuitSaveError?>(null)
    val error: StateFlow<CircuitSaveError?> = _error.asStateFlow()

    /** Decode repository text and write a valid v1 document back as v2 exactly once. */
    suspend fun restore(raw: String?): Circuit? {
        val circuit = raw?.let(CircuitCodec::decode) ?: return null
        if (CircuitCodec.needsMigration(raw)) {
            val migrated = CircuitCodec.migrateToCurrent(raw)
            if (migrated == null || !CircuitLimits.encodedWithinLimit(migrated)) {
                _error.value = CircuitSaveError.SIZE
            } else {
                val result = mutex.withLock { write(circuit, migrated) }
                if (result is CircuitSaveResult.Failed) {
                    _error.value = result.error
                } else {
                    persistedRevision = 0
                }
            }
        } else {
            // A valid v2 repository document is already persisted at the initial revision.
            persistedRevision = 0
        }
        return circuit
    }

    /** Save only committed revisions. Older in-flight work can never overwrite newer work. */
    suspend fun save(circuit: Circuit, revision: Int): CircuitSaveResult = mutex.withLock {
        if (revision <= persistedRevision) return@withLock CircuitSaveResult.Superseded
        val encoded = CircuitCodec.encode(circuit)
        val result = write(circuit, encoded)
        if (result !is CircuitSaveResult.Superseded) persistedRevision = revision
        result
    }

    /** Final non-cancellable write used when the tool is leaving. */
    suspend fun flush(circuit: Circuit, revision: Int): CircuitSaveResult = withContext(NonCancellable) {
        mutex.withLock {
            // A fresh mount can be disposed before the asynchronous repository
            // read finishes. The editor still holds the default empty document
            // at revision 0, and writing it would clear a circuit saved by an
            // earlier session. Neither a restore nor a committed edit has
            // happened, so this document is not user-owned: skip the write.
            if (persistedRevision < 0 && revision <= 0 && circuit.isEmpty) {
                return@withLock CircuitSaveResult.Superseded
            }
            if (revision < persistedRevision) return@withLock CircuitSaveResult.Superseded
            val encoded = CircuitCodec.encode(circuit)
            val result = write(circuit, encoded)
            if (result !is CircuitSaveResult.Superseded) persistedRevision = revision
            result
        }
    }

    fun clearError() {
        _error.value = null
    }

    private suspend fun write(circuit: Circuit, encoded: String): CircuitSaveResult {
        if (!CircuitLimits.encodedWithinLimit(encoded)) {
            _error.value = CircuitSaveError.SIZE
            return CircuitSaveResult.Failed(CircuitSaveError.SIZE)
        }
        return try {
            if (circuit.components.isEmpty()) {
                store.clear()
                CircuitSaveResult.Cleared
            } else {
                store.save(encoded)
                CircuitSaveResult.Saved
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _error.value = CircuitSaveError.IO
            CircuitSaveResult.Failed(CircuitSaveError.IO)
        }
    }
}
