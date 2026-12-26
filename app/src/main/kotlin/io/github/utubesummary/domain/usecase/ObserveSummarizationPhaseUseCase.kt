package io.github.utubesummary.domain.usecase

import io.github.utubesummary.llm.SummarizationProgress
import io.github.utubesummary.model.SummarizationStep
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** The step of the running summarization (phase, start time and what it says), or null when none is running. */
class ObserveSummarizationPhaseUseCase @Inject constructor(
    private val progress: SummarizationProgress,
) {
    operator fun invoke(): StateFlow<SummarizationStep?> = progress.step
}
