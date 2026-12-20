package io.github.utubesummary.data.provider

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val LOG_FILE_NAME = "llm_debug.log"
private const val MAX_LOG_CHARS = 2_000_000

/**
 * The debug log in a file of its own in the folder Android leaves out of the backup. It is written only while the
 * Settings switch is on; the file keeps the newest 2 MB. Entries never contain API keys (the app does not put them in
 * the prompts it logs).
 */
@Singleton
class FileLlmDebugLog @Inject constructor(
    @ApplicationContext context: Context,
    userPreferencesRepository: UserPreferencesRepository,
) : LlmDebugLog {

    private val log = RollingLogFile(File(context.noBackupFilesDir, LOG_FILE_NAME), MAX_LOG_CHARS)

    @Volatile
    private var enabled = false

    override val isEnabled: Boolean get() = enabled

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            userPreferencesRepository.preferencesFlow
                .map { it.llmDebugLog }
                .distinctUntilChanged()
                .collect { enabled = it }
        }
    }

    override fun append(title: String, text: String) {
        if (!enabled) return
        runCatching { log.append("\n===== ${Instant.now()} | $title =====\n$text\n") }
            .onFailure { AppLog.e(TAG, "Debug log could not be written", it) }
    }

    override suspend fun readAll(): String = withContext(Dispatchers.IO) { log.read() }

    override suspend fun clear() = withContext(Dispatchers.IO) { log.clear() }

    private companion object {
        const val TAG = "LlmDebugLog"
    }
}
