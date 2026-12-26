package io.github.utubesummary.llm

import io.github.utubesummary.model.SummarizationPhase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SummarizationProgressTest {

    private var now = 1_000L
    private val progress = SummarizationProgress().apply { nowMillis = { now } }

    @Test
    fun `a request starts, can report steps and clears when it finishes`() {
        val id = progress.start()
        assertEquals(SummarizationPhase.STARTING, progress.phase.value)

        progress.report(SummarizationPhase.WAITING_FOR_MODEL)
        assertEquals(SummarizationPhase.WAITING_FOR_MODEL, progress.phase.value)

        progress.finish(id)
        assertNull(progress.phase.value)
        assertNull(progress.step.value)
    }

    @Test
    fun `a step knows when it began and what its text says`() {
        progress.start()
        now = 5_000L
        progress.report(SummarizationPhase.WAITING_FOR_MODEL, characters = 9_307, model = "nemotron")
        now = 9_000L
        progress.report(SummarizationPhase.RETRYING, model = "nemotron", previousSeconds = 99)

        val step = progress.step.value!!
        assertEquals(SummarizationPhase.RETRYING, step.phase)
        assertEquals(9_000L, step.startedAt)
        assertEquals(99, step.previousSeconds)
        assertEquals("nemotron", step.model)
    }

    @Test
    fun `an older request finishing does not clear the step of the newer one`() {
        val first = progress.start()
        val second = progress.start()
        progress.report(SummarizationPhase.WAITING_FOR_MODEL)

        progress.finish(first)

        assertEquals(SummarizationPhase.WAITING_FOR_MODEL, progress.phase.value)

        progress.finish(second)
        assertNull(progress.phase.value)
    }
}
