package io.github.utubesummary.llm

import io.github.utubesummary.exception.SummaryException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/** How long fetching a video transcript or a web page may take before the summary stops with "took too long". */
const val EXTRACTION_TIMEOUT_MILLIS = 60_000L

/** Reading a document or recognizing the text of an image on the phone can take longer than a download. */
const val FILE_EXTRACTION_TIMEOUT_MILLIS = 180_000L

/** How long the provider may take to answer one summary (a slow local model or a very long text). */
const val MODEL_TIMEOUT_MILLIS = 600_000L

/**
 * Runs [block] and gives up after [millis] with [SummaryException.TimeoutException]. A timeout is a
 * [kotlinx.coroutines.CancellationException], so it is turned into a normal error here; when the caller itself was
 * cancelled (the user pressed Cancel) that cancellation is passed on unchanged.
 */
suspend fun <T> withRequestTimeout(millis: Long, block: suspend () -> T): T = try {
    withTimeout(millis) { block() }
} catch (e: TimeoutCancellationException) {
    currentCoroutineContext().ensureActive()
    throw SummaryException.TimeoutException()
}
