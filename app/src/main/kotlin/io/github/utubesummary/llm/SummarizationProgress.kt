package io.github.utubesummary.llm

import io.github.utubesummary.model.SummarizationPhase
import io.github.utubesummary.model.SummarizationStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The step of the summarization in progress; null while nothing is running. A new request
 * ([start]) replaces the running one, and the old one finishing later ([finish]) must not clear the
 * step of the new one, so every request gets an id.
 */
@Singleton
class SummarizationProgress @Inject constructor() {
    private val _step = MutableStateFlow<SummarizationStep?>(null)

    /** What the running summarization is doing and since when; null when idle. */
    val step: StateFlow<SummarizationStep?> = _step.asStateFlow()

    private val _phase = MutableStateFlow<SummarizationPhase?>(null)

    /** Only the phase of [step]. */
    val phase: StateFlow<SummarizationPhase?> = _phase.asStateFlow()

    /** The time source of the steps; replaced in tests. */
    internal var nowMillis: () -> Long = { System.currentTimeMillis() }

    private var currentRequest = 0L

    /** Begins a request: it becomes the current one and starts in [SummarizationPhase.STARTING]. */
    @Synchronized
    fun start(): Long {
        currentRequest++
        set(SummarizationStep(SummarizationPhase.STARTING, nowMillis()))
        return currentRequest
    }

    /** Sets the step of the current request (null clears it). */
    fun report(phase: SummarizationPhase?, characters: Int = 0, model: String = "", previousSeconds: Int = 0) {
        set(phase?.let { SummarizationStep(it, nowMillis(), characters, model, previousSeconds) })
    }

    /** Ends request [id]; nothing changes if a newer request has started since. */
    @Synchronized
    fun finish(id: Long) {
        if (id == currentRequest) set(null)
    }

    private fun set(step: SummarizationStep?) {
        _step.value = step
        _phase.value = step?.phase
    }
}
