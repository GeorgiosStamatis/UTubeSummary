package io.github.utubesummary.model

import kotlinx.serialization.Serializable

/** The version of the settings file written today; a file with a higher number was made by a newer app. */
const val SETTINGS_FILE_FORMAT = 1

/** Marks a file as a settings file of this app. */
const val SETTINGS_FILE_APP = "UTubeSummary"

/**
 * The settings of this device in a readable file (Settings, Export settings / Import settings), so a new phone can
 * get them. Every setting is optional: Import changes only what the file has.
 *
 * It never holds a secret or anything of one installation: no API key, no BiliBili login, no sync folder, device
 * id or sync state.
 */
@Serializable
data class SettingsFile(
    val format: Int = SETTINGS_FILE_FORMAT,
    val app: String = SETTINGS_FILE_APP,
    val exportedAt: Long = 0L,
    val activeProvider: String? = null,
    val providerOrder: List<String>? = null,
    /** Address, models and selected model by provider name (`AIProvider.name`). */
    val providers: Map<String, SettingsProvider>? = null,
    /** Context windows the user entered, by [modelContextKey]. */
    val modelContextTokens: Map<String, Int>? = null,
    val useOriginalLanguage: Boolean? = null,
    val summaryLanguage: String? = null,
    val theme: Int? = null,
    val dynamicColor: Boolean? = null,
    val showThumbnails: Boolean? = null,
    val showLength: Boolean? = null,
    val summaryLength: String? = null,
    val autoExtractUrl: Boolean? = null,
    val isAppendMode: Boolean? = null,
    val customBasePrompt: String? = null,
    val additionalSystemPrompt: String? = null,
    val keepSourceText: Boolean? = null,
    val profiles: List<SettingsProfile>? = null,
    val selectedProfileId: String? = null,
)

/** One provider without its API key. */
@Serializable
data class SettingsProvider(
    val baseUrl: String = "",
    val activeModel: String = "",
    val models: List<String> = emptyList(),
)

@Serializable
data class SettingsProfile(
    val id: String,
    val name: String = "",
    val basePrompt: String = "",
    val structuredOutput: Boolean = false,
    val updatedAt: Long = 0L,
)

/** What an import would change, for the confirmation: counts only, nothing secret. */
data class SettingsImportDescription(
    val providers: Int,
    val models: Int,
    val hasPrompts: Boolean,
    val profiles: Int,
    /** Language, theme, length or another option of the screens. */
    val hasOptions: Boolean,
) {
    val isEmpty: Boolean get() = providers == 0 && !hasPrompts && profiles == 0 && !hasOptions
}
