package io.github.utubesummary.exception

import java.io.FileNotFoundException
import ai.koog.agents.core.agent.exception.AIAgentMaxNumberOfIterationsReachedException
import ai.koog.prompt.executor.clients.LLMClientException
import androidx.annotation.StringRes
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.github.utubesummary.R
import java.net.SocketTimeoutException as JavaSocketTimeoutException
import java.net.UnknownHostException

sealed class SummaryException(message: String) : Exception(message) {

    /** Raw technical cause (status, server message, ...) shown behind "Show details". */
    var technicalDetails: String? = null

    @StringRes
    open fun getUserMessageResId(apiKey: String? = null): Int? = null

    open fun getUserFriendlyMessage(): String? = null

    class NoInternetException : SummaryException("No internet connection.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.noInternet
    }

    /** The connection broke while the request was running (reset, aborted, or silent for too long). */
    class ConnectionLostException : SummaryException("The connection was lost during the request.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.connectionLost
    }

    /** The request was stopped from the notification while its screen was waiting for the answer. */
    class CancelledException : SummaryException("The request was cancelled.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.requestCancelled
    }

    /** The text of an entry, or the answer of the provider, did not arrive in time. */
    class TimeoutException : SummaryException("The request took too long.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.requestTimedOut
    }

    class InvalidLinkException : SummaryException("The provided link is invalid.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.invalidURL
    }

    class NoTranscriptException :
        SummaryException("No transcript or subtitles found for this video.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.noTranscript
    }

    /** YouTube refuses to give out the video: private, age/login restricted, removed, ... */
    class VideoUnavailableException(val reason: String? = null) :
        SummaryException(reason ?: "The video is not available.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.videoUnavailable
    }

    /**
     * The extraction itself failed (YouTube refused the request, changed its answer, ...), as opposed
     * to a video that is really unavailable. [detail] names the client and the step.
     */
    class ExtractionFailedException(detail: String) : SummaryException("Extraction failed: $detail") {
        init {
            technicalDetails = detail
        }

        override fun getUserMessageResId(apiKey: String?) = R.string.youtubeExtractionFailed
    }

    class NoContentException : SummaryException("Could not extract any content.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.noContent
    }

    class TooShortException : SummaryException("The content is too short to summarize.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.tooShort
    }

    class PaywallException : SummaryException("Content is behind a paywall.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.paywallDetected
    }

    class TooLongException : SummaryException("The content is too long to process.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.tooLong
    }

    /** The content does not fit the model's context window: pick a model with a larger one. */
    class ContextLengthException : SummaryException("The content exceeds the model's context window.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.contextTooLong
    }

    class IncorrectKeyException(val detail: String? = null) :
        SummaryException(detail ?: "The API key is incorrect or invalid.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.incorrectKeyOpenSource
        override fun getUserFriendlyMessage(): String? = detail
    }

    class RateLimitException(val detail: String? = null) :
        SummaryException(detail ?: "API rate limit exceeded. Please try again later.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.rateLimit
        override fun getUserFriendlyMessage(): String? = detail
    }

    class AccessDeniedException(
        val detail: String? = null,
        val statusCode: Int = 403,
    ) : SummaryException(detail ?: "Access denied (HTTP $statusCode).") {
        override fun getUserMessageResId(apiKey: String?) = R.string.access_denied
        override fun getUserFriendlyMessage(): String? = detail
    }

    class ModelNotFoundException(
        val detail: String? = null,
    ) : SummaryException(detail ?: "Model not found.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.model_not_found
        override fun getUserFriendlyMessage(): String? = detail
    }

    class LlmServerException(
        val statusCode: Int? = null,
        val detail: String? = null,
    ) : SummaryException(detail ?: "AI service is currently unavailable.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.server_error
        override fun getUserFriendlyMessage(): String? = detail
    }

    class LlmApiException(
        val userMessage: String,
        val statusCode: Int? = null,
    ) : SummaryException(userMessage) {
        override fun getUserFriendlyMessage(): String = userMessage
    }

    /** The chosen file can't be opened any more (permission gone, moved, deleted or damaged). */
    class FileUnavailableException : SummaryException("The file could not be opened.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.fileUnavailable
    }

    /** The file of a document entry is on another device (or gone): only the stored summary can answer. */
    class DocumentNotHereException : SummaryException("The file is on another device or no longer available.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.fileUnavailableDocument
    }

    class NoKeyException : SummaryException("API key is not set.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.noKey
    }

    class KeyUnreadableException : SummaryException("The saved API key can no longer be read.") {
        override fun getUserMessageResId(apiKey: String?) = R.string.keyUnreadable
    }

    class BiliBiliLoginRequiredException :
        SummaryException("BiliBili login required. Please log in via settings.")

    class UnknownException(
        message: String,
        val cleanMessage: String? = null,
    ) : SummaryException(message) {
        override fun getUserMessageResId(apiKey: String?) =
            if (cleanMessage.isNullOrBlank()) R.string.unknown_error else null

        override fun getUserFriendlyMessage(): String? = cleanMessage
    }

    companion object {
        fun fromMessage(message: String): SummaryException =
            classify(message).also { it.technicalDetails = message.take(MAX_DETAILS_LENGTH) }

        private fun classify(message: String): SummaryException {
            val parsed = LlmErrorParser.parse(message)
            val clean = parsed.cleanMessage ?: message
            return when {
                // Tool error messages
                message.contains("Paywall detected", ignoreCase = true) -> PaywallException()
                message.contains(
                    "BiliBili login required",
                    ignoreCase = true
                ) -> BiliBiliLoginRequiredException()

                message.contains(
                    "Could not extract video ID",
                    ignoreCase = true
                ) -> InvalidLinkException()

                message.contains("transcript", ignoreCase = true) -> NoTranscriptException()
                message.contains(
                    "Could not extract text from URL",
                    ignoreCase = true
                ) -> NoContentException()

                message.contains(
                    "Unsupported file type",
                    ignoreCase = true
                ) -> InvalidLinkException()

                message.contains(
                    "Extracted text from file is empty",
                    ignoreCase = true
                ) -> NoContentException()

                // LLM error messages
                message.contains(
                    "API key",
                    ignoreCase = true
                ) -> IncorrectKeyException(detail = clean)

                message.contains(
                    "rate limit",
                    ignoreCase = true
                ) -> RateLimitException(detail = clean)

                else -> UnknownException(message = message, cleanMessage = parsed.cleanMessage)
            }
        }
    }
}

private const val MAX_DETAILS_LENGTH = 600

fun Throwable.toSummaryException(): SummaryException {
    if (this is SummaryException) return this
    return convertToSummaryException().also { it.technicalDetails = technicalDetailsOf(this) }
}

/** "Type: message" for the throwable and its causes, trimmed. */
private fun technicalDetailsOf(throwable: Throwable): String = buildString {
    var current: Throwable? = throwable
    var depth = 0
    while (current != null && depth < 4) {
        if (isNotEmpty()) append("\n<- ")
        append(current::class.simpleName).append(": ").append(current.message.orEmpty())
        current = current.cause?.takeIf { it !== current }
        depth++
    }
}.take(MAX_DETAILS_LENGTH)

private fun Throwable.convertToSummaryException(): SummaryException {

    val msg = message ?: ""

    // Handle Ktor or Java network exceptions
    if (this is UnknownHostException ||
        this is ConnectTimeoutException ||
        cause is UnknownHostException ||
        cause is ConnectTimeoutException
    ) {
        return SummaryException.NoInternetException()
    }

    // The connection was there but broke or went silent while the request ran (e.g. the phone slept).
    if (this is SocketTimeoutException || cause is SocketTimeoutException ||
        this is JavaSocketTimeoutException || cause is JavaSocketTimeoutException || isDroppedConnection()
    ) {
        return SummaryException.ConnectionLostException()
    }

    // The picked file is gone or no longer readable (e.g. its permission ended with the process)
    if (this is FileNotFoundException || this is SecurityException ||
        cause is FileNotFoundException || cause is SecurityException
    ) {
        return SummaryException.FileUnavailableException()
    }

    // Handle Koog agent limit exceptions
    if (this is AIAgentMaxNumberOfIterationsReachedException) {
        return SummaryException.TooLongException()
    }

    val parsed = LlmErrorParser.parse(this)
    val statusCode = parsed.statusCode
    val errorCode = parsed.errorCode?.lowercase() ?: ""
    val cleanMsg = parsed.cleanMessage
    val rawLower = msg.lowercase()

    // Handle Koog LLM client exceptions, HTTP errors, or parsed status codes
    if (this is LLMClientException || msg.contains(
            "Error from client",
            ignoreCase = true
        ) || statusCode != null
    ) {
        return when {
            statusCode == 401 ||
                    errorCode == "invalid_api_key" ||
                    rawLower.contains("invalid api key") ||
                    rawLower.contains("incorrect api key") ||
                    rawLower.contains("unauthorized") ||
                    (rawLower.contains("api key") && rawLower.contains("not valid")) -> {
                SummaryException.IncorrectKeyException(detail = cleanMsg)
            }

            statusCode == 403 ||
                    errorCode == "permission_denied" ||
                    errorCode == "access_denied" ||
                    rawLower.contains("access denied") ||
                    rawLower.contains("forbidden") -> {
                SummaryException.AccessDeniedException(
                    detail = cleanMsg,
                    statusCode = statusCode ?: 403
                )
            }

            statusCode == 404 ||
                    errorCode == "model_not_found" ||
                    errorCode == "not_found_error" ||
                    (rawLower.contains("model") && rawLower.contains("not found")) ||
                    rawLower.contains("does not exist") -> {
                // A bare HTTP reason phrase says nothing; use the localized hint instead.
                SummaryException.ModelNotFoundException(
                    detail = cleanMsg?.takeUnless { it.trim().equals("Not Found", ignoreCase = true) }
                )
            }

            // The request itself is too big (HTTP 413, a context window, or a provider that answers 429 with
            // "request too large ... tokens per minute"): a shorter text can still work, so this comes before
            // the rate limit.
            statusCode == 413 ||
                    errorCode in listOf("context_length_exceeded", "string_above_max_length") ||
                    rawLower.contains("context_length_exceeded") ||
                    (isContextLengthError(rawLower) && (statusCode != 429 || rawLower.contains("request too large"))) -> {
                SummaryException.ContextLengthException()
            }

            statusCode == 429 ||
                    errorCode == "rate_limit_exceeded" ||
                    errorCode == "insufficient_quota" ||
                    rawLower.contains("rate limit") ||
                    rawLower.contains("quota") ||
                    rawLower.contains("resource exhausted") -> {
                SummaryException.RateLimitException(detail = cleanMsg)
            }

            statusCode != null && statusCode in 500..599 ||
                    rawLower.contains("bad gateway") ||
                    rawLower.contains("service unavailable") ||
                    rawLower.contains("internal server error") -> {
                SummaryException.LlmServerException(statusCode = statusCode, detail = cleanMsg)
            }

            !cleanMsg.isNullOrBlank() -> {
                SummaryException.LlmApiException(userMessage = cleanMsg, statusCode = statusCode)
            }

            else -> SummaryException.fromMessage(msg)
        }
    }

    return SummaryException.fromMessage(msg)
}

inline fun Throwable.resolveUserErrorMessage(
    apiKey: String? = null,
    stringResolver: (Int) -> String,
): String {
    val summaryException = (this as? SummaryException) ?: this.toSummaryException()
    val userFriendly = summaryException.getUserFriendlyMessage()
    val resId = summaryException.getUserMessageResId(apiKey)
    return when {
        !userFriendly.isNullOrBlank() -> userFriendly
        resId != null -> stringResolver(resId)
        !summaryException.message.isNullOrBlank() -> summaryException.message!!
        else -> stringResolver(R.string.unknown_error)
    }
}

/** Phrases providers use when the prompt does not fit the model's context window. */
private val contextLengthPhrases = listOf(
    "context_length_exceeded",
    "maximum context length",
    "context window",
    "context length",
    "too many tokens",
    "prompt is too long",
    "input is too long",
    "exceeds the maximum number of tokens",
    "input token count",
    "request too large",
    "reduce the length",
)

internal fun isContextLengthError(lowerCaseMessage: String): Boolean =
    contextLengthPhrases.any { lowerCaseMessage.contains(it) }

private val httpStatusInMessage = Regex("""status code:\s*\d{3}""")

private val droppedConnectionHints = listOf(
    "connection reset",
    "connection abort",
    "software caused connection abort",
    "broken pipe",
    "unexpected end of stream",
    "connection closed",
    "socket closed",
    "stream was reset",
)

/**
 * True when the message of this error, or of one of its causes, says the connection was dropped. The type does not
 * matter: a client library often wraps the socket error and keeps only its text ("Error from client: ... Socket closed").
 */
private fun Throwable.isDroppedConnection(): Boolean {
    var current: Throwable? = this
    var depth = 0
    while (current != null && depth < 5) {
        val text = current.message.orEmpty().lowercase()
        // An answer with an HTTP status came from the server: its text is the server's, not a dropped connection.
        val isServerAnswer = httpStatusInMessage.containsMatchIn(text)
        if (!isServerAnswer && droppedConnectionHints.any { it in text }) return true
        current = current.cause
        depth++
    }
    return false
}
