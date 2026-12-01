package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.SavedTextsUsage
import io.github.utubesummary.model.historyEntryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Deletes the saved texts of entries that are no longer in History (removed by a sync, a restore or an import). */
class SweepSavedTextsUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val sourceTextArchive: SourceTextArchive,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke() = withContext(ioDispatcher) {
        try {
            val keys = historyRepository.getAllSourceLinks().mapNotNull { historyEntryKey(it, null) }.toSet()
            sourceTextArchive.keepOnly(keys)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort: it runs again at the next start.
        }
    }
}

/** The switch for saving texts, as a stream. */
class GetKeepSourceTextUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    operator fun invoke(): Flow<Boolean> = preferences.preferencesFlow.map { it.keepSourceText }
}

class SetKeepSourceTextUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke(value: Boolean) = preferences.setKeepSourceText(value)
}

/** How much the saved texts take, or nothing when they cannot be read. */
class GetSavedTextsUsageUseCase @Inject constructor(
    private val sourceTextArchive: SourceTextArchive,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): SavedTextsUsage = withContext(ioDispatcher) {
        try {
            sourceTextArchive.usage()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SavedTextsUsage()
        }
    }
}

/** Deletes every saved text. The History entries stay; their texts are fetched again when a question is asked. */
class ClearSavedTextsUseCase @Inject constructor(
    private val sourceTextArchive: SourceTextArchive,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke() = withContext(ioDispatcher) { sourceTextArchive.clear() }
}
