package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.LogFolder
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What the Logs screen knows about the chosen folder. */
data class LogFolderInfo(val name: String?, val hasAccess: Boolean)

/** The log folder of Settings → Data → Logs: choosing it, looking at it and deleting the log files in it. */
class LogSettingsUseCase @Inject constructor(
    private val folder: LogFolder,
    private val preferences: UserPreferencesRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** True while writing to the folder fails. */
    val problem: StateFlow<Boolean> get() = folder.problem

    /** Keeps the right to use the folder the user picked and saves it; fails when Android does not allow that. */
    suspend fun chooseFolder(uri: String): Result<Unit> = try {
        withContext(ioDispatcher) { folder.grantAccess(uri) }
        preferences.setLogFolderUri(uri)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun folderInfo(uri: String): LogFolderInfo = withContext(ioDispatcher) {
        if (uri.isBlank()) LogFolderInfo(null, false) else LogFolderInfo(folder.folderName(uri), folder.hasAccess(uri))
    }

    suspend fun deleteFiles(): Result<Unit> = try {
        folder.deleteAll()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
