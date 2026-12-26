package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.provider.RequestKind
import io.github.utubesummary.domain.provider.RequestRunner
import io.github.utubesummary.domain.provider.ScopedRequestRunner
import io.github.utubesummary.domain.usecase.AskAboutHistoryEntryUseCase
import io.github.utubesummary.domain.usecase.GetTranscriptUseCase
import io.github.utubesummary.domain.usecase.KeptQuestions
import io.github.utubesummary.domain.usecase.NoKeptQuestions
import io.github.utubesummary.domain.usecase.NoTranscript
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import io.github.utubesummary.domain.usecase.HistoryAnswer
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.HistoryAskPhase
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.Transcript
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "HistoryChatViewModel"

/**
 * The questions asked about History entries: one conversation per entry. Every answered question is kept with its
 * entry (docs/SAVED_QUESTIONS.md) and comes back when the entry is opened; a question that is waiting or failed
 * lives only in memory while the History screen is open.
 */
@HiltViewModel
class HistoryChatViewModel @Inject constructor(
    private val askAboutHistoryEntry: AskAboutHistoryEntryUseCase,
    private val requestRunner: RequestRunner = ScopedRequestRunner(),
    private val getTranscript: GetTranscriptUseCase = NoTranscript,
    private val keptQuestions: KeptQuestions = NoKeptQuestions,
) : ViewModel() {

    private val _chats = MutableStateFlow<Map<String, ChatState>>(emptyMap())
    val chats: StateFlow<Map<String, ChatState>> = _chats.asStateFlow()

    /** The entries whose kept questions are already in [chats]. */
    private val opened = mutableSetOf<String>()

    private val _deletedQuestions = MutableSharedFlow<DeletedQuestion>(extraBufferCapacity = 1)

    /** A kept question was deleted: the screen offers Undo ([undoDeleteQuestion]). */
    val deletedQuestions: SharedFlow<DeletedQuestion> = _deletedQuestions.asSharedFlow()

    /** Shows the kept questions of [entry] in its conversation, once; questions that are not kept yet stay at the end. */
    fun open(entry: HistorySummary) {
        if (!opened.add(entry.id)) return
        val key = keptQuestions.keyOf(entry) ?: return
        viewModelScope.launch {
            val kept = runCatching { keptQuestions.load(key) }.getOrNull().orEmpty().map { it.toTurn() }
            if (kept.isEmpty()) return@launch
            update(entry.id) { state -> state.copy(turns = kept + state.turns.filter { it.id == null }) }
        }
    }

    /** Deletes a kept question of [entry]; the screen offers Undo through [deletedQuestions]. */
    fun deleteQuestion(entry: HistorySummary, id: String) {
        viewModelScope.launch {
            val removed = keptQuestions.delete(id) ?: return@launch
            update(entry.id) { state -> state.copy(turns = state.turns.filterNot { it.id == id }) }
            _deletedQuestions.tryEmit(DeletedQuestion(entry.id, removed))
        }
    }

    /** Puts a deleted question back into the conversation of its entry, in its place. */
    fun undoDeleteQuestion(deleted: DeletedQuestion) {
        viewModelScope.launch {
            keptQuestions.restore(deleted.question)
            update(deleted.entryId) { state ->
                val kept = (state.turns.filter { it.id != null } + deleted.question.toTurn()).sortedBy { it.askedAt }
                state.copy(turns = kept + state.turns.filter { it.id == null })
            }
        }
    }

    /** The transcript of an entry: saved, in memory or fetched again; a failure says why it is not available. */
    suspend fun transcriptOf(entry: HistorySummary): Result<Transcript> = getTranscript.forEntry(entry)

    /** Whether the transcript menu is offered for [entry]. */
    suspend fun hasTranscript(entry: HistorySummary): Boolean = getTranscript.isAvailable(entry)

    fun ask(entry: HistorySummary, question: String) {
        val trimmed = question.trim()
        val chat = chatOf(entry.id)
        if (trimmed.isEmpty() || chat.isAsking) return
        val earlier = exchangesOf(chat.turns)
        update(entry.id) { it.copy(turns = it.turns + ChatTurn(trimmed), isAsking = true, askingSince = System.currentTimeMillis(), phase = HistoryAskPhase.LoadingText) }
        viewModelScope.launch {
            val answer = runRequest(entry) {
                askAboutHistoryEntry(entry, earlier, trimmed, onPhase = { phase -> setPhase(entry.id, phase) })
            }
            finish(entry, chat.turns.size, answer)
        }
    }

    /** The text of the entry could not be read again: answers the question of turn [turnIndex] from the summaries. */
    fun answerFromSummary(entry: HistorySummary, turnIndex: Int) {
        val chat = chatOf(entry.id)
        val turn = chat.turns.getOrNull(turnIndex) ?: return
        if (chat.isAsking || !turn.sourceUnavailable) return
        val earlier = exchangesOf(chat.turns.take(turnIndex))
        update(entry.id) { state ->
            state.copy(
                turns = state.turns.mapIndexed { index, t ->
                    if (index == turnIndex) t.copy(error = null, sourceUnavailable = false) else t
                },
                isAsking = true,
                askingSince = System.currentTimeMillis(),
                phase = HistoryAskPhase.Answering,
            )
        }
        viewModelScope.launch {
            val answer = runRequest(entry) {
                askAboutHistoryEntry(entry, earlier, turn.question, summaryOnly = true, onPhase = { phase -> setPhase(entry.id, phase) })
            }
            finish(entry, turnIndex, answer)
        }
    }

    /** The question of turn [turnIndex] failed: asks it again, in the same turn. */
    fun retry(entry: HistorySummary, turnIndex: Int) {
        val chat = chatOf(entry.id)
        val turn = chat.turns.getOrNull(turnIndex) ?: return
        if (chat.isAsking || turn.error == null) return
        val earlier = exchangesOf(chat.turns.take(turnIndex))
        update(entry.id) { state ->
            state.copy(
                turns = state.turns.mapIndexed { index, t ->
                    if (index == turnIndex) t.copy(error = null, sourceUnavailable = false) else t
                },
                isAsking = true,
                askingSince = System.currentTimeMillis(),
                phase = HistoryAskPhase.LoadingText,
            )
        }
        viewModelScope.launch {
            val answer = runRequest(entry) {
                askAboutHistoryEntry(entry, earlier, turn.question, onPhase = { phase -> setPhase(entry.id, phase) })
            }
            finish(entry, turnIndex, answer)
        }
    }

    /**
     * Runs the question in the scope of the app, so it still ends when the History screen is left. Waiting here is
     * cancelled with the screen, the request is not; only the notification's Cancel stops it.
     */
    private suspend fun runRequest(entry: HistorySummary, block: suspend () -> HistoryAnswer): HistoryAnswer {
        val run = requestRunner.start(RequestKind.QUESTION, entry.title.takeIf { it.isNotBlank() }) {
            Result.success(block())
        }
        return try {
            run.await().getOrThrow()
        } catch (error: CancellationException) {
            if (run.isCancelled && currentCoroutineContext().isActive) {
                HistoryAnswer.Failed(SummaryException.CancelledException())
            } else {
                throw error
            }
        }
    }

    private fun chatOf(entryId: String): ChatState = _chats.value[entryId] ?: ChatState(canAsk = true)

    private fun exchangesOf(turns: List<ChatTurn>): List<ChatExchange> =
        turns.mapNotNull { turn -> turn.answer?.let { ChatExchange(turn.question, it) } }

    /** Keeps an answered question with its entry; null when the entry has no key or the answer is not one. */
    private suspend fun keep(entry: HistorySummary, turnIndex: Int, answer: HistoryAnswer): HistoryQuestion? {
        if (answer !is HistoryAnswer.Answer) return null
        val key = keptQuestions.keyOf(entry) ?: return null
        val question = _chats.value[entry.id]?.turns?.getOrNull(turnIndex)?.question ?: return null
        return runCatching {
            keptQuestions.save(
                entryKey = key,
                question = question,
                answer = answer.text,
                provider = answer.provider,
                model = answer.model,
                fromSummary = answer.summaryOnly,
                shortened = answer.textShortened,
                textCut = answer.textCut,
            )
        }.onFailure { AppLog.e(TAG, "The question could not be kept", it) }.getOrNull()
    }

    private suspend fun finish(entry: HistorySummary, turnIndex: Int, answer: HistoryAnswer) {
        val kept = keep(entry, turnIndex, answer)
        val entryId = entry.id
        update(entryId) { state ->
            val turns = state.turns.mapIndexed { index, turn ->
                if (index != turnIndex) {
                    turn
                } else {
                    when (answer) {
                        is HistoryAnswer.Answer ->
                            turn.copy(
                                answer = answer.text,
                                summaryOnly = answer.summaryOnly,
                                textCut = answer.textCut,
                                textShortened = answer.textShortened,
                                error = null,
                                sourceUnavailable = false,
                                id = kept?.id,
                                askedAt = kept?.askedAt ?: 0L,
                                provider = kept?.provider,
                                model = kept?.model,
                            )

                        is HistoryAnswer.SourceUnavailable -> turn.copy(error = answer.error, sourceUnavailable = true)
                        is HistoryAnswer.Failed -> turn.copy(error = answer.error, sourceUnavailable = false)
                    }
                }
            }
            val large = (answer as? HistoryAnswer.Answer)?.largeTextTokens ?: state.largeTextTokens
            state.copy(turns = turns, isAsking = false, phase = null, largeTextTokens = large)
        }
    }

    private fun setPhase(entryId: String, phase: HistoryAskPhase) {
        update(entryId) { it.copy(phase = phase) }
    }

    private fun update(entryId: String, transform: (ChatState) -> ChatState) {
        _chats.update { it + (entryId to transform(it[entryId] ?: ChatState(canAsk = true))) }
    }
}
