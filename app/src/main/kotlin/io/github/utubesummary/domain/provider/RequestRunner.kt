package io.github.utubesummary.domain.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What a running model request is about; the notification text depends on it. */
enum class RequestKind { SUMMARY, QUESTION }

/** A request that is running now. [label] is the video title when it is known. */
data class ActiveRequest(val id: Long, val kind: RequestKind, val label: String?)

/** One started request (its result is [T]); it keeps running when the screen that started it is gone. */
class RequestRun<T> internal constructor(private val deferred: Deferred<T>) {
    /** Waits for the result; cancelling the caller does not cancel the request. */
    suspend fun await(): T = deferred.await()

    /** True when [cancel] (or the notification) stopped the request. */
    val isCancelled: Boolean get() = deferred.isCancelled

    fun cancel() = deferred.cancel()
}

/** Listens to the requests of a [RequestRunner] (Android: foreground service and notifications). */
interface RequestObserver {
    /** The list of running requests changed. */
    fun onActiveChanged(active: List<ActiveRequest>)

    /** A request ended. [result] is null when it was cancelled. */
    fun onFinished(request: ActiveRequest, result: Result<*>?)
}

/**
 * Runs model requests in the scope of the app instead of the scope of a screen, so leaving the screen,
 * rotating the phone or closing the instant dialog does not lose a request that is still working.
 */
interface RequestRunner {
    val active: StateFlow<List<ActiveRequest>>

    fun <T> start(kind: RequestKind, label: String?, block: suspend () -> Result<T>): RequestRun<Result<T>>

    /** Stops every running request (the notification's Cancel button). */
    fun cancelAll()
}

class ScopedRequestRunner(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    private val observer: RequestObserver? = null,
) : RequestRunner {
    private val _active = MutableStateFlow<List<ActiveRequest>>(emptyList())
    override val active: StateFlow<List<ActiveRequest>> = _active.asStateFlow()

    private val lock = Any()
    private var nextId = 1L
    private val runs = LinkedHashMap<Long, Deferred<*>>()

    override fun <T> start(kind: RequestKind, label: String?, block: suspend () -> Result<T>): RequestRun<Result<T>> {
        val request: ActiveRequest
        synchronized(lock) {
            request = ActiveRequest(nextId++, kind, label)
            _active.update { it + request }
        }
        observer?.onActiveChanged(_active.value)
        val deferred = scope.async(start = CoroutineStart.ATOMIC) {
            try {
                val result = block()
                finish(request, result)
                result
            } catch (error: CancellationException) {
                finish(request, null)
                throw error
            } catch (error: Throwable) {
                val failure = Result.failure<T>(error)
                finish(request, failure)
                failure
            }
        }
        synchronized(lock) { runs[request.id] = deferred }
        // A request that finished before it was registered above is removed again here.
        if (deferred.isCompleted) synchronized(lock) { runs.remove(request.id) }
        return RequestRun(deferred)
    }

    private fun finish(request: ActiveRequest, result: Result<*>?) {
        synchronized(lock) {
            runs.remove(request.id)
            _active.update { list -> list.filterNot { it.id == request.id } }
        }
        observer?.onActiveChanged(_active.value)
        observer?.onFinished(request, result)
    }

    override fun cancelAll() {
        val running = synchronized(lock) { runs.values.toList() }
        running.forEach { it.cancel() }
    }
}
