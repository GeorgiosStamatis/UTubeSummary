package io.github.utubesummary.domain.provider

/**
 * The optional debug log of the requests to the model: what was sent (instructions and text) and what came back. It is
 * kept on the phone only, switched off by default, and may contain the texts the user summarizes.
 */
interface LlmDebugLog {
    /** True while the user has switched the log on in Settings; callers skip the work of building an entry otherwise. */
    val isEnabled: Boolean

    /** Adds one entry; never throws. */
    fun append(title: String, text: String)

    /** The whole log, oldest first; empty when nothing was recorded. */
    suspend fun readAll(): String

    suspend fun clear()
}

/** Used where nothing is recorded (tests). */
object NoLlmDebugLog : LlmDebugLog {
    override val isEnabled: Boolean = false
    override fun append(title: String, text: String) = Unit
    override suspend fun readAll(): String = ""
    override suspend fun clear() = Unit
}
