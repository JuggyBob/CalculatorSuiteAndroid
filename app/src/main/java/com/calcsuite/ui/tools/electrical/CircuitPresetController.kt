package com.calcsuite.ui.tools.electrical

import com.calcsuite.data.CircuitPreset
import com.calcsuite.data.CircuitPresetRepository
import com.calcsuite.data.PresetError
import com.calcsuite.data.PresetNameResult
import com.calcsuite.data.PresetNames
import com.calcsuite.data.PresetWriteResult
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * UI-facing state for saved presets of one tool.
 *
 * Every mutation is one atomic repository edit serialized by [mutex], so two
 * quick operations cannot interleave at the flow level. The current circuit is
 * never written here: opening a preset goes through the editor's replace path
 * and the existing revision observer remains the only writer of that key.
 */
class CircuitPresetController(
    private val repository: CircuitPresetRepository,
    private val toolId: String,
) {
    private val mutex = Mutex()
    private val monitor = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _presets = MutableStateFlow<List<CircuitPreset>>(emptyList())
    val presets: StateFlow<List<CircuitPreset>> = _presets.asStateFlow()

    private val _error = MutableStateFlow<PresetError?>(null)
    val error: StateFlow<PresetError?> = _error.asStateFlow()

    private val _corrupt = MutableStateFlow(false)
    val corrupt: StateFlow<Boolean> = _corrupt.asStateFlow()

    private val jobs: List<Job> = listOf(
        monitor.launch { repository.presets(toolId).collect { _presets.value = it } },
        monitor.launch { repository.corrupt.collect { _corrupt.value = it } },
    )

    /** Save a new preset, or overwrite the one with the same name. */
    suspend fun save(name: String, circuit: Circuit): Boolean = mutex.withLock {
        val validation = PresetNames.validate(name, _presets.value, toolId)
        val candidate = when (validation) {
            is PresetNameResult.Valid -> validation.name
            // A duplicate is an intentional overwrite in the save dialog.
            PresetNameResult.Duplicate -> PresetNames.normalize(name)
            else -> return@withLock false
        }
        val encoded = withContext(Dispatchers.Default) { CircuitCodec.encode(circuit) }
        publish(repository.saveAs(toolId, candidate, encoded, System.currentTimeMillis()))
    }

    /** Rename by id; the record's own current name is not a duplicate. */
    suspend fun rename(id: String, name: String): Boolean = mutex.withLock {
        val validation = PresetNames.validate(name, _presets.value, toolId, excludingId = id)
        if (validation !is PresetNameResult.Valid) {
            return@withLock false
        }
        publish(repository.rename(id, validation.name, System.currentTimeMillis()))
    }

    suspend fun delete(id: String): Boolean = mutex.withLock {
        publish(repository.remove(id))
    }

    suspend fun discardBackup() = mutex.withLock { repository.discardBackup() }

    /**
     * Decode a preset for opening. An unreadable circuit is reported and the
     * row is left in place so it can be deleted or overwritten; no partial
     * circuit is ever returned.
     */
    fun decode(preset: CircuitPreset): Circuit? {
        val circuit = CircuitCodec.decode(preset.encoded)
        if (circuit == null) _error.value = PresetError.DECODE
        return circuit
    }

    fun clearError() {
        _error.value = null
    }

    /** Stop observing the repository when the screen leaves composition. */
    fun close() {
        jobs.forEach { it.cancel() }
        monitor.coroutineContext[Job]?.cancel()
    }

    private fun publish(result: PresetWriteResult): Boolean = when (result) {
        PresetWriteResult.Saved -> {
            _error.value = null
            true
        }
        is PresetWriteResult.Failed -> {
            _error.value = result.error
            false
        }
    }
}
