package io.github.utubesummary.llm

import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlin.time.TimeSource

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

private const val RETRY_TAG = "ModelRequest"

/** The error and its causes as "Class: message <- Class: message", at most 5 levels, for the log. */
internal fun Throwable.describeChain(): String {
    val parts = mutableListOf<String>()
    var current: Throwable? = this
    while (current != null && parts.size < 5) {
        parts += "${current.javaClass.simpleName}: ${current.message.orEmpty().lineSequence().firstOrNull().orEmpty().take(200)}"
        current = current.cause
    }
    return parts.joinToString(" <- ")
}

/**
 * Runs [block]; when it fails because the connection was dropped (the provider or a network device closed it
 * while the answer was awaited), [onRetry] gets the seconds the lost try ran and [block] runs once more. Only a
 * dropped connection is retried: not a timeout of ours, an answer with an HTTP status, "no internet" or a cancel.
 * Both failures are logged with their duration; if the second try also drops, a [SummaryException.ConnectionLostException]
 * whose details name the tries is thrown. [what] names the request in the log.
 */
suspend fun <T> retryOnceIfDropped(what: String, onRetry: (secondsLost: Int) -> Unit = {}, block: suspend () -> T): T {
    val clock = TimeSource.Monotonic
    val first = clock.markNow()
    try {
        return block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        val lost = e.toSummaryException()
        val firstSeconds = first.elapsedNow().inWholeSeconds.toInt()
        AppLog.w(RETRY_TAG, "$what failed after $firstSeconds s: ${e.describeChain()}")
        if (lost !is SummaryException.ConnectionLostException) throw e
        AppLog.w(RETRY_TAG, "$what: the connection was dropped after $firstSeconds s, trying once more")
        onRetry(firstSeconds)
        val second = clock.markNow()
        try {
            return block()
        } catch (again: CancellationException) {
            throw again
        } catch (again: Throwable) {
            val secondSeconds = second.elapsedNow().inWholeSeconds.toInt()
            AppLog.w(RETRY_TAG, "$what failed again after $secondSeconds s: ${again.describeChain()}")
            if (again.toSummaryException() !is SummaryException.ConnectionLostException) throw again
            throw SummaryException.ConnectionLostException().also {
                it.technicalDetails = "The connection was dropped after $firstSeconds s and again after $secondSeconds s.\n" +
                    again.describeChain()
            }
        }
    }
}
