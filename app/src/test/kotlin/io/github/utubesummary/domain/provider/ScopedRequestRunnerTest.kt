package io.github.utubesummary.domain.provider

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScopedRequestRunnerTest {

    private class RecordingObserver : RequestObserver {
        val changes = mutableListOf<Int>()
        val finished = mutableListOf<Pair<ActiveRequest, Result<*>?>>()

        override fun onActiveChanged(active: List<ActiveRequest>) {
            changes += active.size
        }

        override fun onFinished(request: ActiveRequest, result: Result<*>?) {
            finished += request to result
        }
    }

    /** Lets the cancelled coroutines run their cleanup (real time: these tests use a real dispatcher). */
    private suspend fun settle() = delay(50)

    private fun runner(observer: RequestObserver? = null) =
        ScopedRequestRunner(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), observer)

    @Test
    fun `a finished request returns its result and leaves the list`() = runBlocking {
        val observer = RecordingObserver()
        val runner = runner(observer)

        val run = runner.start(RequestKind.SUMMARY, "Title") { Result.success("done") }

        assertEquals("done", run.await().getOrNull())
        assertTrue(runner.active.value.isEmpty())
        assertEquals(listOf(1, 0), observer.changes)
        assertEquals("Title", observer.finished.single().first.label)
        assertEquals("done", observer.finished.single().second?.getOrNull())
    }

    @Test
    fun `a running request is listed with its kind and label`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val runner = runner()

        val run = runner.start(RequestKind.QUESTION, "Video") { gate.await(); Result.success(1) }

        val active = runner.active.value.single()
        assertEquals(RequestKind.QUESTION, active.kind)
        assertEquals("Video", active.label)
        gate.complete(Unit)
        run.await()
        assertTrue(runner.active.value.isEmpty())
    }

    @Test
    fun `the request goes on when the screen that waits for it is gone`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val observer = RecordingObserver()
        val runner = runner(observer)
        val run = runner.start(RequestKind.SUMMARY, null) { gate.await(); Result.success("saved") }

        // The "screen": a coroutine that waits for the result and is cancelled (view model cleared).
        val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        screenScope.launch { run.await() }
        screenScope.cancel()

        assertFalse(run.isCancelled)
        assertEquals(1, runner.active.value.size)
        gate.complete(Unit)
        run.await()
        assertTrue(runner.active.value.isEmpty())
        assertEquals("saved", observer.finished.single().second?.getOrNull())
    }

    @Test
    fun `cancel stops the request and reports no result`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val observer = RecordingObserver()
        val runner = runner(observer)
        val run = runner.start(RequestKind.SUMMARY, null) { gate.await(); Result.success("never") }

        run.cancel()
        settle()

        assertTrue(run.isCancelled)
        assertTrue(runner.active.value.isEmpty())
        assertNull(observer.finished.single().second)
    }

    @Test
    fun `cancelAll stops every running request`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val runner = runner()
        val first = runner.start(RequestKind.SUMMARY, null) { gate.await(); Result.success(1) }
        val second = runner.start(RequestKind.QUESTION, null) { gate.await(); Result.success(2) }

        runner.cancelAll()
        settle()

        assertTrue(first.isCancelled)
        assertTrue(second.isCancelled)
        assertTrue(runner.active.value.isEmpty())
    }

    @Test
    fun `an exception in the request becomes a failed result`() = runBlocking {
        val runner = runner()

        val run = runner.start<String>(RequestKind.SUMMARY, null) { error("boom") }

        assertTrue(run.await().isFailure)
        assertTrue(runner.active.value.isEmpty())
    }
}
