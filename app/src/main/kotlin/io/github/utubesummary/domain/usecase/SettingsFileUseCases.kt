package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.FileTooLargeException
import io.github.utubesummary.domain.provider.SystemClock
import io.github.utubesummary.domain.provider.TextFileReader
import io.github.utubesummary.domain.provider.TextFileWriter
import io.github.utubesummary.domain.repository.AIProviderConfigRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.settings.MAX_SETTINGS_FILE_BYTES
import io.github.utubesummary.domain.settings.SettingsFileCodec
import io.github.utubesummary.domain.settings.SettingsFileResult
import io.github.utubesummary.domain.settings.buildSettingsFile
import io.github.utubesummary.domain.settings.describe
import io.github.utubesummary.domain.settings.sanitized
import io.github.utubesummary.domain.settings.toProfileEntry
import io.github.utubesummary.domain.sync.mergeProfiles
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsImportDescription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Writes the settings of this device (no keys, no sync state) to a file the user chose. */
interface ExportSettingsUseCase {
    suspend operator fun invoke(uri: String): Result<Unit>
}

class ExportSettingsUseCaseImpl @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val aiProviderConfigRepository: AIProviderConfigRepository,
    private val writer: TextFileWriter,
    private val clock: Clock = SystemClock,
) : ExportSettingsUseCase {
    override suspend operator fun invoke(uri: String): Result<Unit> = runCatching {
        val prefs = userPreferencesRepository.preferencesFlow.first()
        val configs = aiProviderConfigRepository.providerConfigsFlow.first()
        val file = buildSettingsFile(prefs, configs, clock.nowMillis())
        writer.writeText(uri, SettingsFileCodec.encode(file))
    }.onFailure { if (it is CancellationException) throw it }
}

/** Why a settings file could not be used. */
enum class SettingsReadFailure { NOT_A_SETTINGS_FILE, TOO_NEW, TOO_LARGE, EMPTY, UNREADABLE }

sealed interface SettingsReadResult {
    /** [file] is already cleaned of what this app cannot use; nothing is changed until it is applied. */
    data class Ready(val file: SettingsFile, val description: SettingsImportDescription) : SettingsReadResult

    data class Failed(val reason: SettingsReadFailure) : SettingsReadResult
}

/** Reads and checks a settings file without changing anything. */
interface ReadSettingsFileUseCase {
    suspend operator fun invoke(uri: String): SettingsReadResult
}

class ReadSettingsFileUseCaseImpl @Inject constructor(
    private val reader: TextFileReader,
) : ReadSettingsFileUseCase {
    override suspend operator fun invoke(uri: String): SettingsReadResult {
        val text = try {
            reader.readText(uri, MAX_SETTINGS_FILE_BYTES)
        } catch (e: FileTooLargeException) {
            return SettingsReadResult.Failed(SettingsReadFailure.TOO_LARGE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return SettingsReadResult.Failed(SettingsReadFailure.UNREADABLE)
        }
        val file = when (val result = SettingsFileCodec.decode(text)) {
            is SettingsFileResult.Valid -> result.file.sanitized()
            SettingsFileResult.NotSettingsFile -> return SettingsReadResult.Failed(SettingsReadFailure.NOT_A_SETTINGS_FILE)
            SettingsFileResult.TooNew -> return SettingsReadResult.Failed(SettingsReadFailure.TOO_NEW)
        }
        val description = file.describe()
        if (description.isEmpty) return SettingsReadResult.Failed(SettingsReadFailure.EMPTY)
        return SettingsReadResult.Ready(file, description)
    }
}

/** What an import did: how many providers have no API key on this device yet. */
data class SettingsImportOutcome(val providersWithoutKey: Int)

/**
 * Applies a read settings file: what the file holds replaces the same setting here, everything else stays. API keys
 * on this device are never touched; profiles are merged like in the sync (the newer edit wins, a profile deleted
 * here after the file's edit stays deleted).
 */
interface ApplySettingsImportUseCase {
    suspend operator fun invoke(file: SettingsFile): Result<SettingsImportOutcome>
}

class ApplySettingsImportUseCaseImpl @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val aiProviderConfigRepository: AIProviderConfigRepository,
    private val clock: Clock = SystemClock,
) : ApplySettingsImportUseCase {
    override suspend operator fun invoke(file: SettingsFile): Result<SettingsImportOutcome> = runCatching {
        val settings = file.sanitized()
        val prefs = userPreferencesRepository

        settings.providers?.forEach { (name, provider) ->
            val existing = aiProviderConfigRepository.getConfig(name) ?: ProviderConfig()
            aiProviderConfigRepository.saveConfig(
                name,
                existing.copy(baseUrl = provider.baseUrl, activeModel = provider.activeModel, models = provider.models),
            )
        }
        settings.activeProvider?.let { prefs.setActiveProvider(it) }
        settings.providerOrder?.let { prefs.setProviderOrder(it) }
        settings.modelContextTokens?.forEach { (key, tokens) ->
            prefs.setModelContextTokens(key.substringBefore('|'), key.substringAfter('|'), tokens)
        }

        settings.useOriginalLanguage?.let { prefs.setUseOriginalLanguage(it) }
        settings.summaryLanguage?.let { prefs.setSummaryLanguage(it) }
        settings.theme?.let { prefs.setTheme(it) }
        settings.dynamicColor?.let { prefs.setDynamicColor(it) }
        settings.showThumbnails?.let { prefs.setShowThumbnails(it) }
        settings.showLength?.let { prefs.setShowLength(it) }
        settings.summaryLength?.let { prefs.setSummaryLength(it) }
        settings.autoExtractUrl?.let { prefs.setAutoExtractUrl(it) }
        settings.isAppendMode?.let { prefs.setIsAppendMode(it) }
        settings.customBasePrompt?.let { prefs.setCustomBasePrompt(it) }
        settings.additionalSystemPrompt?.let { prefs.setAdditionalSystemPrompt(it) }
        settings.keepSourceText?.let { prefs.setKeepSourceText(it) }

        settings.profiles?.takeIf { it.isNotEmpty() }?.let { imported ->
            val incoming = ProfileSyncState(entries = imported.map { it.toProfileEntry() })
            prefs.updateProfileSync { local -> mergeProfiles(local, listOf(incoming), clock.nowMillis()) }
        }
        settings.selectedProfileId?.let { id ->
            // Only a profile that exists here after the merge can be selected.
            if (resolveProfiles(prefs.preferencesFlow.first()).any { it.id == id }) prefs.setSelectedProfileId(id)
        }

        val configs = aiProviderConfigRepository.providerConfigsFlow.first()
        SettingsImportOutcome(
            providersWithoutKey = settings.providers.orEmpty().keys.count { configs[it]?.apiKey.isNullOrBlank() },
        )
    }.onFailure { if (it is CancellationException) throw it }
}
