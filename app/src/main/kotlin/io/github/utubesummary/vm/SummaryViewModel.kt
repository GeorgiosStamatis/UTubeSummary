package io.github.utubesummary.vm

import io.github.utubesummary.util.AppLog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import io.github.utubesummary.domain.provider.RequestKind
import io.github.utubesummary.domain.provider.RequestRun
import io.github.utubesummary.domain.provider.RequestRunner
import io.github.utubesummary.domain.provider.ScopedRequestRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import io.github.utubesummary.domain.usecase.GetLinkPreviewUseCase
import io.github.utubesummary.domain.usecase.ContentAnswer
import io.github.utubesummary.domain.usecase.GetTranscriptUseCase
import io.github.utubesummary.domain.usecase.KeptQuestions
import io.github.utubesummary.domain.usecase.NoKeptQuestions
import io.github.utubesummary.domain.usecase.NoLinkPreview
import io.github.utubesummary.domain.usecase.NoTranscript
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.LinkPreview
import io.github.utubesummary.model.Transcript
import kotlinx.coroutines.launch
import io.github.utubesummary.domain.usecase.AskAboutContentUseCase
import io.github.utubesummary.domain.usecase.ObserveSummarizationPhaseUseCase
import io.github.utubesummary.domain.usecase.SummarizeContentUseCase
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryOutput
import javax.inject.Inject

@HiltViewModel
class SummaryViewModel @Inject constructor(
    private val summarizeContentUseCase: SummarizeContentUseCase,
    private val askAboutContentUseCase: AskAboutContentUseCase,
    observeSummarizationPhase: ObserveSummarizationPhaseUseCase,
    private val requestRunner: RequestRunner = ScopedRequestRunner(),
    private val getLinkPreview: GetLinkPreviewUseCase = NoLinkPreview,
    private val getTranscript: GetTranscriptUseCase = NoTranscript,
    private val keptQuestions: KeptQuestions = NoKeptQuestions,
) : ViewModel() {

    private val _summarizationState = MutableStateFlow(SummarizationState())
    val summarizationState: StateFlow<SummarizationState> = _summarizationState.asStateFlow()

    private val _chatState = MutableStateFlow(ChatState())
    val chatState: StateFlow<ChatState> = _chatState.asStateFlow()

    private val previewInput = MutableStateFlow("")

    /** Title and thumbnail of the YouTube link in the input box (null for anything else, or with thumbnails off). */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val previewState: StateFlow<LinkPreview?> = previewInput
        .debounce(PREVIEW_DEBOUNCE_MILLIS)
        .distinctUntilChanged()
        .mapLatest { input -> if (input.isBlank()) null else getLinkPreview(input) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PREVIEW_STOP_TIMEOUT_MILLIS), null)

    /** The key of the History entry of [currentInput], so its questions can be kept; null when it has none. */
    private var currentEntryKey: String? = null

    private val _deletedQuestions = MutableSharedFlow<DeletedQuestion>(extraBufferCapacity = 1)

    /** A kept question was deleted: the screen offers Undo ([undoDeleteQuestion]). */
    val deletedQuestions: SharedFlow<DeletedQuestion> = _deletedQuestions.asSharedFlow()

    private var currentInput: String? = null
    private var currentProfileId: String? = null
    private var currentLanguage: String? = null
    private var summarizeJob: Job? = null

    /** The requests run in the scope of the app, so they go on when this screen is gone. */
    private var summaryRun: RequestRun<*>? = null
    private var questionRun: RequestRun<*>? = null

    init {
        viewModelScope.launch {
            observeSummarizationPhase().collect { step ->
                _summarizationState.update { it.copy(step = step) }
            }
        }
    }

    /** The transcript of the current result while its text is in memory; a failure when it is gone. */
    fun loadTranscript(): Result<Transcript> {
        val transcript = currentInput?.let { getTranscript.forInput(it) }
        return if (transcript != null) Result.success(transcript) else Result.failure(SummaryException.NoContentException())
    }

    /** The text of the input box changed: looks for the title and thumbnail of a YouTube link in it. */
    fun onInputChanged(text: String) {
        previewInput.value = text
    }

    /** Questions about the current content; the text itself stays in memory in the use case. */
    fun askQuestion(question: String) {
        val input = currentInput ?: return
        val trimmed = question.trim()
        val chat = _chatState.value
        if (trimmed.isEmpty() || chat.isAsking || !chat.canAsk) return

        val history = chat.turns.mapNotNull { turn ->
            turn.answer?.let { ChatExchange(turn.question, it) }
        }
        _chatState.update { it.copy(turns = it.turns + ChatTurn(trimmed), isAsking = true, askingSince = System.currentTimeMillis()) }

        viewModelScope.launch {
            val run = requestRunner.start(RequestKind.QUESTION, null) { askAboutContentUseCase(input, history, trimmed) }
            questionRun = run
            val result = try {
                run.await()
            } catch (error: CancellationException) {
                if (run.isCancelled && currentCoroutineContext().isActive) {
                    // Stopped from the notification: the turn shows it, with "Try again".
                    finishLastTurn(error = SummaryException.CancelledException())
                    return@launch
                }
                throw error
            }
            result
                .onSuccess { answer ->
                    val kept = keep(trimmed, answer)
                    finishLastTurn(answer = answer.text, textShortened = answer.textShortened, kept = kept)
                    _chatState.update { it.copy(largeTextTokens = answer.largeTextTokens) }
                }
                .onFailure { throwable ->
                    AppLog.e(TAG, "Question failed", throwable)
                    finishLastTurn(error = throwable.toSummaryException())
                }
        }
    }

    /** Keeps an answered question with the History entry of the current input; null when it has no entry key. */
    private suspend fun keep(question: String, answer: ContentAnswer): HistoryQuestion? =
        currentEntryKey?.let { key ->
            runCatching {
                keptQuestions.save(
                    entryKey = key,
                    question = question,
                    answer = answer.text,
                    provider = answer.provider,
                    model = answer.model,
                    fromSummary = false,
                    shortened = answer.textShortened,
                    textCut = false,
                )
            }.onFailure { AppLog.e(TAG, "The question could not be kept", it) }.getOrNull()
        }

    /** Shows the kept conversation of [input] (turns that are not kept yet stay at the end). */
    private suspend fun loadKept(input: String) {
        val key = keptQuestions.keyOfInput(input)
        currentEntryKey = key
        val kept = key?.let { runCatching { keptQuestions.load(it) }.getOrNull() }.orEmpty().map { it.toTurn() }
        _chatState.update { state -> state.copy(turns = kept + state.turns.filter { it.id == null }) }
    }

    /** Deletes a kept question; the screen offers Undo through [deletedQuestions]. */
    fun deleteQuestion(id: String) {
        viewModelScope.launch {
            val removed = keptQuestions.delete(id) ?: return@launch
            _chatState.update { state -> state.copy(turns = state.turns.filterNot { it.id == id }) }
            _deletedQuestions.tryEmit(DeletedQuestion(entryId = "", question = removed))
        }
    }

    /** Puts a deleted question back, in its place in the conversation. */
    fun undoDeleteQuestion(question: HistoryQuestion) {
        viewModelScope.launch {
            keptQuestions.restore(question)
            if (question.entryKey != currentEntryKey) return@launch
            _chatState.update { state ->
                val kept = (state.turns.filter { it.id != null } + question.toTurn()).sortedBy { it.askedAt }
                state.copy(turns = kept + state.turns.filter { it.id == null })
            }
        }
    }

    /** The question of turn [turnIndex] failed: asks it again, in the same turn. */
    fun retryQuestion(turnIndex: Int) {
        val input = currentInput ?: return
        val chat = _chatState.value
        val turn = chat.turns.getOrNull(turnIndex) ?: return
        if (chat.isAsking || !chat.canAsk || turn.error == null) return

        val history = chat.turns.take(turnIndex).mapNotNull { earlier ->
            earlier.answer?.let { ChatExchange(earlier.question, it) }
        }
        _chatState.update { state ->
            state.copy(
                turns = state.turns.mapIndexed { index, t -> if (index == turnIndex) t.copy(error = null) else t },
                isAsking = true,
                askingSince = System.currentTimeMillis(),
            )
        }

        viewModelScope.launch {
            val run = requestRunner.start(RequestKind.QUESTION, null) { askAboutContentUseCase(input, history, turn.question) }
            questionRun = run
            val result = try {
                run.await()
            } catch (error: CancellationException) {
                if (run.isCancelled && currentCoroutineContext().isActive) {
                    finishTurn(turnIndex, error = SummaryException.CancelledException())
                    return@launch
                }
                throw error
            }
            result
                .onSuccess { answer ->
                    val kept = keep(turn.question, answer)
                    finishTurn(turnIndex, answer = answer.text, textShortened = answer.textShortened, kept = kept)
                    _chatState.update { it.copy(largeTextTokens = answer.largeTextTokens) }
                }
                .onFailure { throwable ->
                    AppLog.e(TAG, "Question failed", throwable)
                    finishTurn(turnIndex, error = throwable.toSummaryException())
                }
        }
    }

    private fun finishLastTurn(
        answer: String? = null,
        error: SummaryException? = null,
        textShortened: Boolean = false,
        kept: HistoryQuestion? = null,
    ) = finishTurn(_chatState.value.turns.lastIndex, answer, error, textShortened, kept)

    private fun finishTurn(
        turnIndex: Int,
        answer: String? = null,
        error: SummaryException? = null,
        textShortened: Boolean = false,
        kept: HistoryQuestion? = null,
    ) {
        _chatState.update { state ->
            if (turnIndex !in state.turns.indices) return@update state.copy(isAsking = false)
            val updated = state.turns[turnIndex].copy(
                answer = answer,
                error = error,
                textShortened = textShortened,
                id = kept?.id,
                askedAt = kept?.askedAt ?: 0L,
                provider = kept?.provider,
                model = kept?.model,
            )
            state.copy(
                turns = state.turns.mapIndexed { index, turn -> if (index == turnIndex) updated else turn },
                isAsking = false,
            )
        }
    }

    private fun resetChat(input: String?) {
        currentEntryKey = null
        _chatState.value = ChatState(
            canAsk = input != null && askAboutContentUseCase.isAvailable(input)
        )
    }

    /** Stops the running summarization, if any. Results already cached stay available. */
    fun cancelSummarize() {
        stopSummary()
        _summarizationState.update { it.copy(isLoading = false) }
    }

    fun clearCurrentSummary() {
        stopSummary()
        currentInput = null
        currentProfileId = null
        currentLanguage = null
        resetChat(null)
        _summarizationState.update {
            it.copy(
                isLoading = false,
                summaryResult = null,
                error = null,
                lengthResults = emptyMap()
            )
        }
    }

    fun setExistingSummary(
        output: SummaryOutput,
        input: String? = null,
        lengthResults: Map<SummaryLength, SummaryOutput> = emptyMap(),
    ) {
        stopSummary()
        currentInput = input ?: output.sourceLink
        currentProfileId = null
        currentLanguage = null
        resetChat(currentInput)
        currentInput?.let { shown -> viewModelScope.launch { loadKept(shown) } }
        _summarizationState.update {
            val combinedResults = if (lengthResults.isNotEmpty()) {
                lengthResults + (output.length to output)
            } else {
                mapOf(output.length to output)
            }
            it.copy(
                isLoading = false,
                summaryResult = output,
                lengthResults = combinedResults,
                profileId = null,
                language = null,
                error = null,
            )
        }
    }

    fun switchLength(length: SummaryLength) {
        if (_summarizationState.value.isLoading) return
        val currentResults = _summarizationState.value.lengthResults.ifEmpty {
            val current = _summarizationState.value.summaryResult
            if (current?.length != null) mapOf(current.length to current) else emptyMap()
        }
        if (currentResults.isEmpty()) return
        val cachedResult = currentResults[length] ?: currentResults[SummaryLength.NONE]
        _summarizationState.update {
            it.copy(
                summaryResult = cachedResult,
                lengthResults = if (it.lengthResults.isEmpty() && currentResults.isNotEmpty()) currentResults else it.lengthResults,
                error = null
            )
        }
    }

    /** Stops the running summary, also the request that goes on in the app scope. */
    private fun stopSummary() {
        summarizeJob?.cancel()
        summarizeJob = null
        summaryRun?.cancel()
        summaryRun = null
    }

    fun summarize(
        text: String,
        overrideLength: SummaryLength? = null,
        profileId: String? = null,
        language: String? = null,
    ) {
        // A newer request replaces the running one, so a late result can never overwrite it.
        stopSummary()
        summarizeJob = viewModelScope.launch {
            if (currentInput != text || currentProfileId != profileId || currentLanguage != language) {
                // New content, profile or language: cached results no longer apply.
                if (currentInput != text) resetChat(null)
                currentInput = text
                currentProfileId = profileId
                currentLanguage = language
                _summarizationState.update {
                    it.copy(
                        isLoading = true,
                        summaryResult = null,
                        error = null,
                        lengthResults = emptyMap()
                    )
                }
            } else {
                _summarizationState.update {
                    it.copy(
                        isLoading = true,
                        error = null
                    )
                }
            }

            val run = requestRunner.start(RequestKind.SUMMARY, previewState.value?.title) {
                summarizeContentUseCase(text, overrideLength, profileId, language)
            }
            summaryRun = run
            val result = try {
                run.await()
            } catch (error: CancellationException) {
                if (run.isCancelled && currentCoroutineContext().isActive) {
                    // Stopped from the notification.
                    _summarizationState.update { it.copy(isLoading = false) }
                    return@launch
                }
                throw error
            }
            result
                .onSuccess { output ->
                    // The questions kept for this video or page come back; new ones continue the conversation.
                    loadKept(text)
                    // The text of this input is now in memory: questions can be asked.
                    _chatState.update { it.copy(canAsk = askAboutContentUseCase.isAvailable(text)) }
                    _summarizationState.update {
                        val updatedLengthResults = it.lengthResults + (output.length to output)
                        it.copy(
                            summaryResult = output,
                            lengthResults = updatedLengthResults,
                            profileId = profileId,
                            language = language,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
                .onFailure { throwable ->
                    AppLog.e(TAG, "Summarization failed", throwable)
                    val error = throwable.toSummaryException()
                    _summarizationState.update {
                        it.copy(
                            isLoading = false,
                            error = error,
                        )
                    }
                }
        }
    }

    companion object {
        private const val TAG = "SummaryViewModel"
        private const val PREVIEW_DEBOUNCE_MILLIS = 400L
        private const val PREVIEW_STOP_TIMEOUT_MILLIS = 5_000L
    }
}