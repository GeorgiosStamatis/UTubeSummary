package io.github.utubesummary.vm

import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.SUMMARY_LANGUAGE_CONTENT
import io.github.utubesummary.model.SummarizationStep
import io.github.utubesummary.domain.usecase.supportsLength
import io.github.utubesummary.model.LogLevel
import io.github.utubesummary.model.SummaryProfile
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.model.HistoryAskPhase
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.model.ImportResult
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.ProviderTestResult
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsImportDescription
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.domain.usecase.UpdateOutcome

data class AppStartAction(
    val content: String? = null,
    val autoTrigger: Boolean = false,
    val initialSummary: SummaryOutput? = null,
    val lengthResults: Map<SummaryLength, SummaryOutput> = emptyMap(),
)

data class SettingsUiState(
    val useOriginalLanguage: Boolean = true,
    val summaryLanguage: String = SUMMARY_LANGUAGE_CONTENT,
    val dynamicColor: Boolean = true,
    val showThumbnails: Boolean = true,
    val backgroundNotifications: Boolean = true,
    val notificationPermissionAsked: Boolean = false,
    val logEnabled: Boolean = false,
    val logLevel: LogLevel = LogLevel.WARNING,
    val logFolderUri: String = "",
    val logKeepDays: Int = 7,
    val logKeepMb: Int = 10,
    val theme: Int = 0,
    val apiKey: String? = null,
    val baseUrl: String? = null,
    val activeProvider: AIProvider? = null,
    val providerConfigs: Map<String, ProviderConfig> = emptyMap(),
    val activeModel: String? = null,
    val autoExtractUrl: Boolean = true,
    val showLength: Boolean = true,
    val summaryLength: SummaryLength = SummaryLength.MEDIUM,
    val bilibiliSessData: String = "",
    val bilibiliSessDataExpires: Long = 0L,
    val isAppendMode: Boolean = true,
    val customBasePrompt: String = "",
    val additionalSystemPrompt: String = "",
    val providerOrder: List<String> = emptyList(),
    val profiles: List<SummaryProfile> = emptyList(),
    val selectedProfileId: String = DEFAULT_PROFILE_ID,
    /** Context windows the user entered per model, by [io.github.utubesummary.model.modelContextKey]. */
    val modelContextTokens: Map<String, Int> = emptyMap(),
) {
    /** The selected profile; null while the profiles are not loaded. */
    val selectedProfile: SummaryProfile?
        get() = profiles.firstOrNull { it.id == selectedProfileId }

    /** The length options (chips, length sentence) apply: they are on and the selected profile has a place for them. */
    val lengthOptionsApply: Boolean
        get() = showLength && (selectedProfile?.let { supportsLength(it) } ?: true)
}

data class SummarizationState(
    val isLoading: Boolean = false,
    val summaryResult: SummaryOutput? = null,
    val error: SummaryException? = null,
    val lengthResults: Map<SummaryLength, SummaryOutput> = emptyMap(),
    /** Profile used for [summaryResult]; null when unknown (e.g. restored from history). */
    val profileId: String? = null,
    /** What the running summarization is doing and since when; null when idle. */
    val step: SummarizationStep? = null,
    /** Language setting used for [summaryResult]; null when unknown (e.g. restored from history). */
    val language: String? = null,
)

/** State of the "Test" button in the AI provider dialog. */
sealed interface ProviderTestState {
    data object Idle : ProviderTestState
    data object Testing : ProviderTestState
    data class Done(val result: ProviderTestResult) : ProviderTestState
}

/** One question in the conversation about the current content. */
data class ChatTurn(
    val question: String,
    val answer: String? = null,
    val error: SummaryException? = null,
    /** The answer was made from the stored summaries because the text could not be read again. */
    val summaryOnly: Boolean = false,
    /** The saved text was cut at its limit, so the answer may miss the end of the source. */
    val textCut: Boolean = false,
    /** The text was shortened to fit the model's context window, so the answer may miss the end of the source. */
    val textShortened: Boolean = false,
    /** The text could not be read again, so the answer can be offered from the summaries. */
    val sourceUnavailable: Boolean = false,
    /** The id of the kept question ([HistoryQuestion.id]); null until the answer is kept. */
    val id: String? = null,
    /** When the answer arrived (milliseconds since 1970); 0 for a turn that is not kept. */
    val askedAt: Long = 0L,
    /** Who answered (provider name and model id), shown with a kept question. */
    val provider: String? = null,
    val model: String? = null,
)

/** A question deleted from a conversation: the entry it belonged to (a History entry id; empty on Home) and the question. */
data class DeletedQuestion(val entryId: String, val question: HistoryQuestion)

data class ChatState(
    /** The extracted text is still in memory, so questions can be asked. */
    val canAsk: Boolean = false,
    val turns: List<ChatTurn> = emptyList(),
    val isAsking: Boolean = false,
    /** What a question about a History entry waits for right now; null when nothing is asked. */
    val phase: HistoryAskPhase? = null,
    /** The estimated tokens sent with each question when the text is large; 0 when it is not (or not known yet). */
    val largeTextTokens: Int = 0,
    /** When the running question was sent (milliseconds since 1970), so the screen can count the seconds; 0 when none runs. */
    val askingSince: Long = 0L,
)

enum class ImportFailure { INVALID_FILE, TOO_LARGE, UNREADABLE }

/** Progress of importing video summaries from a backup file (Settings). */
sealed interface ImportState {
    data object Idle : ImportState
    data object Importing : ImportState
    data class Done(val result: ImportResult) : ImportState
    data class Failed(val reason: ImportFailure) : ImportState
}

/** Importing a settings file (Settings): read, confirm, apply. */
sealed interface SettingsFileState {
    data object Idle : SettingsFileState
    data object Reading : SettingsFileState

    /** The file is valid; [description] says what an import would replace. Nothing is changed yet. */
    data class Confirm(val file: SettingsFile, val description: SettingsImportDescription) : SettingsFileState
    data object Applying : SettingsFileState

    /** [providersWithoutKey]: imported providers that still need an API key on this device. */
    data class Done(val providersWithoutKey: Int) : SettingsFileState
    data class Failed(val reason: SettingsFileFailure) : SettingsFileState
}

enum class SettingsFileFailure { NOT_A_SETTINGS_FILE, TOO_NEW, TOO_LARGE, EMPTY, UNREADABLE, APPLY_FAILED }

/** Whether a History entry is being updated (fetched again and re-summarized). */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState

    /** [done] of [total] summaries of the entry [entryId] are made again; [total] is 0 while the source is fetched. */
    data class Running(val entryId: String, val done: Int, val total: Int) : UpdateUiState
}

/** How an update ended, for the message shown to the user. */
sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data class Updated(val updated: Int, val skipped: Int) : UpdateResult
    data class Partial(val updated: Int, val total: Int) : UpdateResult
    data object Cancelled : UpdateResult
    data class Failed(val error: SummaryException) : UpdateResult
}

/** Maps what the use case reports to the result that is shown. */
fun updateResultOf(outcome: UpdateOutcome): UpdateResult = when {
    outcome.failed > 0 -> UpdateResult.Partial(outcome.updated, outcome.updated + outcome.failed)
    outcome.updated > 0 -> UpdateResult.Updated(outcome.updated, outcome.skipped)
    else -> UpdateResult.UpToDate
}

