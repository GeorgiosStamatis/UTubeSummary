package io.github.utubesummary.domain.settings

import io.github.utubesummary.domain.usecase.storableProviderBaseUrl
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.MAX_CONTEXT_TOKENS
import io.github.utubesummary.model.MIN_CONTEXT_TOKENS
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SETTINGS_FILE_APP
import io.github.utubesummary.model.SETTINGS_FILE_FORMAT
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsImportDescription
import io.github.utubesummary.model.SettingsProfile
import io.github.utubesummary.model.SettingsProvider
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.UserPreferences
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The biggest settings file that is read; a real one is a few kilobytes. */
const val MAX_SETTINGS_FILE_BYTES = 1_000_000L

private val themeRange = 0..2

@OptIn(ExperimentalSerializationApi::class)
private val settingsJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
}

/** The outcome of reading a settings file. */
sealed interface SettingsFileResult {
    data class Valid(val file: SettingsFile) : SettingsFileResult

    /** Not JSON, not a settings file of this app, or damaged. */
    data object NotSettingsFile : SettingsFileResult

    /** Written by a newer version of the app. */
    data object TooNew : SettingsFileResult
}

object SettingsFileCodec {
    fun encode(file: SettingsFile): String = settingsJson.encodeToString(SettingsFile.serializer(), file)

    fun decode(text: String): SettingsFileResult {
        val file = try {
            settingsJson.decodeFromString(SettingsFile.serializer(), text)
        } catch (e: SerializationException) {
            return SettingsFileResult.NotSettingsFile
        } catch (e: IllegalArgumentException) {
            return SettingsFileResult.NotSettingsFile
        }
        return when {
            file.app != SETTINGS_FILE_APP || file.format < 1 -> SettingsFileResult.NotSettingsFile
            file.format > SETTINGS_FILE_FORMAT -> SettingsFileResult.TooNew
            else -> SettingsFileResult.Valid(file)
        }
    }
}

/**
 * The settings of this device as a file. API keys, the BiliBili login, onboarding, sync and backup state are
 * not part of it.
 */
fun buildSettingsFile(
    prefs: UserPreferences,
    configs: Map<String, ProviderConfig>,
    now: Long,
): SettingsFile = SettingsFile(
    exportedAt = now,
    activeProvider = prefs.activeProvider,
    providerOrder = prefs.providerOrder,
    providers = configs
        .filterValues { it.baseUrl.isNotBlank() || it.activeModel.isNotBlank() || it.models.isNotEmpty() }
        .mapValues { (_, config) ->
            SettingsProvider(baseUrl = config.baseUrl, activeModel = config.activeModel, models = config.models)
        },
    modelContextTokens = prefs.modelContextTokens,
    useOriginalLanguage = prefs.useOriginalLanguage,
    summaryLanguage = prefs.summaryLanguage,
    theme = prefs.theme,
    dynamicColor = prefs.dynamicColor,
    showThumbnails = prefs.showThumbnails,
    showLength = prefs.showLength,
    summaryLength = prefs.summaryLength,
    autoExtractUrl = prefs.autoExtractUrl,
    isAppendMode = prefs.isAppendMode,
    customBasePrompt = prefs.customBasePrompt,
    additionalSystemPrompt = prefs.additionalSystemPrompt,
    keepSourceText = prefs.keepSourceText,
    profiles = prefs.profileEntries.map { it.toSettingsProfile() },
    selectedProfileId = prefs.selectedProfileId,
)

/**
 * The part of the file this app can use: unknown providers, blank models, an active model that is not in the list,
 * a context window outside the allowed range, an unknown length or theme and the Default profile are left out, and
 * addresses are written the way the app stores them.
 */
fun SettingsFile.sanitized(): SettingsFile {
    val knownProviders = AIProvider.entries.map { it.name }.toSet()
    val cleanProviders = providers
        ?.filterKeys { it in knownProviders }
        ?.mapValues { (name, provider) ->
            val models = provider.models.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            SettingsProvider(
                baseUrl = storableProviderBaseUrl(name, provider.baseUrl),
                activeModel = provider.activeModel.takeIf { it in models } ?: models.firstOrNull().orEmpty(),
                models = models,
            )
        }
    return copy(
        activeProvider = activeProvider?.takeIf { it in knownProviders },
        providerOrder = providerOrder?.filter { it in knownProviders }?.distinct(),
        providers = cleanProviders,
        modelContextTokens = modelContextTokens?.filter { (key, tokens) ->
            val provider = key.substringBefore('|', "")
            val model = key.substringAfter('|', "")
            provider in knownProviders && model.isNotBlank() && tokens in MIN_CONTEXT_TOKENS..MAX_CONTEXT_TOKENS
        },
        theme = theme?.takeIf { it in themeRange },
        summaryLength = summaryLength?.takeIf { name -> SummaryLength.entries.any { it.name == name } },
        profiles = profiles
            ?.filter { it.id.isNotBlank() && it.id != DEFAULT_PROFILE_ID }
            ?.distinctBy { it.id },
    )
}

/** What importing [this] (already [sanitized]) would change. */
fun SettingsFile.describe(): SettingsImportDescription = SettingsImportDescription(
    providers = providers?.size ?: 0,
    models = providers?.values?.sumOf { it.models.size } ?: 0,
    hasPrompts = customBasePrompt != null || additionalSystemPrompt != null,
    profiles = profiles?.size ?: 0,
    hasOptions = listOf(
        useOriginalLanguage, summaryLanguage, theme, dynamicColor, showThumbnails, showLength, summaryLength,
        autoExtractUrl, isAppendMode, keepSourceText, activeProvider, providerOrder, modelContextTokens,
    ).any { it != null },
)

private fun ProfileEntry.toSettingsProfile() = SettingsProfile(id, name, basePrompt, structuredOutput, updatedAt)

internal fun SettingsProfile.toProfileEntry() = ProfileEntry(id, name, basePrompt, structuredOutput, updatedAt)
