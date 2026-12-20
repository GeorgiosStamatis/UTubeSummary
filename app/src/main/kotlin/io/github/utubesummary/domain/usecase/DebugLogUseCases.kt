package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.TextFileWriter
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Writes the debug log of the model requests to a file the user chose. */
class SaveLlmDebugLogUseCase @Inject constructor(
    private val debugLog: LlmDebugLog,
    private val writer: TextFileWriter,
) {
    /** Success(true) when saved, Success(false) when there is nothing in the log (no file is written). */
    suspend operator fun invoke(uri: String): Result<Boolean> = try {
        val text = debugLog.readAll()
        if (text.isBlank()) {
            Result.success(false)
        } else {
            writer.writeText(uri, text)
            Result.success(true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/** Deletes everything recorded in the debug log. */
class ClearLlmDebugLogUseCase @Inject constructor(
    private val debugLog: LlmDebugLog,
) {
    suspend operator fun invoke() = debugLog.clear()
}
