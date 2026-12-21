package io.github.utubesummary.domain.provider

/**
 * The entries of the requests to the model in the log files: what was sent (instructions and text) and what came back.
 * They are recorded only at the Debug level and may contain the texts the user summarizes.
 */
interface LlmDebugLog {
    /** True while the log files are on and set to the Debug level; callers skip the work of building an entry otherwise. */
    val isEnabled: Boolean

    /** Adds one entry; never throws. */
    fun append(title: String, text: String)
}

/** Used where nothing is recorded (tests). */
object NoLlmDebugLog : LlmDebugLog {
    override val isEnabled: Boolean = false
    override fun append(title: String, text: String) = Unit
}
