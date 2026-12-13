package com.calcsuite.ui.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calcsuite.ai.AiClient
import com.calcsuite.ai.AiConfigRepository
import com.calcsuite.ai.AiImage
import com.calcsuite.ai.AiImageLoader
import com.calcsuite.ai.AiPrompt
import com.calcsuite.ai.AiProblemSolver
import com.calcsuite.ai.AiProvider
import com.calcsuite.ai.AiSettings
import com.calcsuite.ai.tool.AiInterpreter
import com.calcsuite.ai.tool.AiInterpretation
import com.calcsuite.ai.tool.AiInterpretationStatus
import com.calcsuite.ai.tool.AiToolExecutor
import com.calcsuite.ai.tool.AiToolInput
import com.calcsuite.ai.tool.AiToolOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the AI screen is showing.
 *
 * The whole flow is one state, so that a change of screen or a rotation of
 * the phone cannot leave half of it behind: the picture, the reading of the
 * problem, the answer and the error all live here.
 */
data class AiUiState(
    /** True while a request is running. */
    val working: Boolean = false,
    // 25-F34 (Low): the former stage field was written at every transition
    // but never read by any screen, and cancel() never reset it. It has
    // been deleted instead of kept as dead state that can drift.
    /** The picture the user chose, held while the picture is shown. */
    val image: AiImage? = null,
    /** Where the picture came from, so it can be shown again. */
    val imageUri: Uri? = null,
    /** The problem the model read. */
    val interpretation: AiInterpretation? = null,
    /**
     * The input that was, or is to be, worked out: the tool and the
     * arguments with the tool's own defaults filled in.
     *
     * This is the one description of the problem. The engine is given
     * exactly these arguments, and the screen shows exactly these
     * arguments, so the problem that is shown and the problem that is
     * worked out cannot drift apart.
     */
    val confirmed: AiToolInput? = null,
    /** The answer the engine gave. */
    val outcome: AiToolOutcome? = null,
    /** The tool that was run. */
    val toolId: String? = null,
    /** The error to show, if there is one. */
    val error: String? = null,
)

/**
 * Drives the AI feature.
 *
 * The work is done off the main thread and is cancelled when the screen is
 * left, so a request that is no longer wanted does not go on costing money.
 */
class AiViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AiConfigRepository(application)

    /** The way a picture becomes an answer. */
    private val solver = AiProblemSolver()

    private val _state = MutableStateFlow(AiUiState())
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    /** The provider, the model and whether a key is saved. */
    val settings = repository.settings

    /** The settings as they are now, read when a request is made. */
    @Volatile
    private var currentSettings: AiSettings = AiSettings.DEFAULT

    init {
        viewModelScope.launch {
            repository.settings.collect { currentSettings = it }
        }
    }

    private var request: Job? = null
    private var imageJob: Job? = null

    /**
     * One counter for the whole flow. Every new picture or request makes the
     * answers of earlier ones obsolete, even if an earlier blocking call is
     * still running when the newer one starts.
     */
    private var generation = 0

    /** Throws if the coroutine that started a piece of work is no longer wanted. */
    private suspend fun checkActive() {
        if (!currentCoroutineContext().isActive) throw CancellationException()
    }

    private fun abortOldWork() {
        request?.cancel()
        request = null
        imageJob?.cancel()
        imageJob = null
        generation++
    }

    /**
     * Takes the picture the user chose or photographed.
     */
    fun setImage(uri: Uri) {
        // A new picture starts a new problem. Anything still loading or
        // answering for the previous picture is stopped first, so it can no
        // longer publish an answer onto the screen of this one.
        abortOldWork()
        val mine = generation
        _state.update {
            it.copy(
                imageUri = uri,
                image = null,
                error = null,
                outcome = null,
                interpretation = null,
                confirmed = null,
                toolId = null,
            )
        }
        imageJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                checkActive()
                val loaded = AiImageLoader.load(getApplication(), uri)
                checkActive()
                loaded
            }
            if (mine != generation) return@launch
            when (result) {
                is AiImageLoader.Result.Ready -> _state.update {
                    // The bytes belong to this picture, and only to this one.
                    if (mine != generation || it.imageUri != uri) it
                    else it.copy(image = result.image)
                }
                is AiImageLoader.Result.Failed -> _state.update {
                    if (mine != generation || it.imageUri != uri) it
                    else it.copy(error = result.message)
                }
            }
        }
    }

    /** Throws the picture away so that another can be chosen. */
    fun clearImage() {
        abortOldWork()
        _state.value = AiUiState()
    }

    /**
     * Asks the provider to read the picture.
     *
     * The key is read, used and forgotten, so it is never held longer than
     * the request needs it.
     */
    fun analyse() {
        val picture = _state.value.image ?: return
        // A new run makes any earlier request obsolete, even if its blocking
        // provider call has not returned yet.
        abortOldWork()
        val mine = generation
        // The reading of the last problem is taken away while the new one is
        // being made, so that the answer on the screen always belongs to the
        // problem that is shown above it.
        _state.update {
            it.copy(
                working = true,
                error = null,
                outcome = null,
                interpretation = null,
                confirmed = null,
                toolId = null,
            )
        }
        request = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                checkActive()
                val provider = currentSettings.provider
                val model = currentSettings.model
                val key = repository.apiKey(provider)
                if (key.isBlank() || model.isBlank()) {
                    return@withContext Result.Failure(
                        "Tell the AI feature which provider, model and key to use first.",
                    )
                }
                checkActive()
                val read = solver.interpret(provider, model, key, picture)
                checkActive()
                when (read) {
                    is com.calcsuite.core.CalcResult.Err -> Result.Failure(read.error.message)
                    is com.calcsuite.core.CalcResult.Ok -> Result.Read(read.value)
                }
            }
            if (mine != generation) return@launch
            when (outcome) {
                is Result.Failure -> _state.update {
                    if (mine != generation) it
                    else it.copy(working = false, error = outcome.message)
                }
                is Result.Read -> {
                    val interpretation = outcome.interpretation
                    if (interpretation.status == AiInterpretationStatus.READY) {
                        // The answer is worked out straight away when the
                        // reading is clear, and the user is shown what was
                        // read before it is used.
                        checkActive()
                        val answer = withContext(Dispatchers.IO) {
                            checkActive()
                            val solved = solver.solve(interpretation)
                            checkActive()
                            solved
                        }
                        if (mine != generation) return@launch
                        when (answer) {
                            is com.calcsuite.core.CalcResult.Err -> _state.update {
                                if (mine != generation) it
                                else it.copy(
                                    working = false,
                                    error = answer.error.message,
                                    interpretation = interpretation,
                                    confirmed = null,
                                    toolId = interpretation.toolId,
                                )
                            }
                            is com.calcsuite.core.CalcResult.Ok -> _state.update {
                                if (mine != generation) it
                                else it.copy(
                                    working = false,
                                    interpretation = interpretation,
                                    // The input the engine was actually
                                    // given, which is the one that is
                                    // shown from now on.
                                    confirmed = answer.value.input,
                                    outcome = answer.value,
                                    toolId = interpretation.toolId,
                                )
                            }
                        }
                    } else {
                        _state.update {
                            if (mine != generation) it
                            else it.copy(
                                working = false,
                                interpretation = interpretation,
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Runs the tool again, with the arguments the user has corrected.
     *
     * The reading the model gave is kept, but the arguments that were
     * actually used are shown, so that what was worked out is always clear.
     */
    fun runAgain(toolId: String, arguments: Map<String, String>) {
        // A new run supersedes the previous one and any image load still
        // outstanding: only the latest generation may publish an answer.
        abortOldWork()
        val mine = generation
        // 25-F34 (Low): the previous answer is cleared at the start of the
        // re-run. It used to stay rendered under the spinner, so the screen
        // showed the old problem, the old answer and "working" at once. The
        // reading (interpretation) is kept, so a failed correction keeps its
        // edits in the dialog; a failed run then shows the error alone.
        _state.update { it.copy(working = true, error = null, outcome = null, confirmed = null) }
        request = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                checkActive()
                val run = AiToolExecutor.run(toolId, arguments)
                checkActive()
                run
            }
            if (mine != generation) return@launch
            when (outcome) {
                is com.calcsuite.core.CalcResult.Err -> _state.update {
                    if (mine != generation) it
                    // A run that fails says what went wrong; it never falls
                    // back to the expression the model first gave. (25-F34:
                    // the previous answer was already cleared at run start.)
                    else it.copy(working = false, error = outcome.error.message)
                }
                is com.calcsuite.core.CalcResult.Ok -> _state.update {
                    if (mine != generation) it
                    else {
                        val used = outcome.value.input
                        it.copy(
                            working = false,
                            outcome = outcome.value,
                            toolId = toolId,
                            // The corrected arguments become the ones that are
                            // shown and the ones that were worked out.
                            confirmed = used,
                            interpretation = it.interpretation?.copy(
                                arguments = used?.arguments ?: arguments,
                            ),
                        )
                    }
                }
            }
        }
    }

    /** What happened during a request. */
    private sealed interface Result {
        data class Read(val interpretation: AiInterpretation) : Result
        data class Failure(val message: String) : Result
    }

    /** Stops the request when the screen is left. */
    fun cancel() {
        abortOldWork()
        _state.update { it.copy(working = false) }
    }

    override fun onCleared() {
        abortOldWork()
        super.onCleared()
    }
}
