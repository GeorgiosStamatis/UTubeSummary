package io.github.utubesummary.domain.usecase

import kotlinx.coroutines.flow.first
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.llm.defaultSystemPromptPlaceholder
import io.github.utubesummary.model.LogLevel
import io.github.utubesummary.model.MAX_LOG_KEEP_DAYS
import io.github.utubesummary.model.MAX_LOG_KEEP_MB
import io.github.utubesummary.model.MIN_LOG_KEEP_DAYS
import io.github.utubesummary.model.MIN_LOG_KEEP_MB
import javax.inject.Inject

class UpdateUserPreferencesUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend fun setModelContextTokens(provider: String, model: String, tokens: Int?) {
        userPreferencesRepository.setModelContextTokens(provider, model, tokens)
    }

    suspend fun setUseOriginalLanguage(value: Boolean) {
        userPreferencesRepository.setUseOriginalLanguage(value)
    }

    suspend fun setSummaryLanguage(value: String) {
        userPreferencesRepository.setSummaryLanguage(value)
    }

    suspend fun setShowThumbnails(value: Boolean) {
        userPreferencesRepository.setShowThumbnails(value)
    }

    suspend fun setBackgroundNotifications(value: Boolean) {
        userPreferencesRepository.setBackgroundNotifications(value)
    }

    suspend fun setNotificationPermissionAsked(value: Boolean) {
        userPreferencesRepository.setNotificationPermissionAsked(value)
    }

    suspend fun setLogEnabled(value: Boolean) {
        userPreferencesRepository.setLogEnabled(value)
    }

    suspend fun setLogLevel(value: LogLevel) {
        userPreferencesRepository.setLogLevel(value.name)
    }

    suspend fun setLogKeepDays(value: Int) {
        userPreferencesRepository.setLogKeepDays(value.coerceIn(MIN_LOG_KEEP_DAYS, MAX_LOG_KEEP_DAYS))
    }

    suspend fun setLogKeepMb(value: Int) {
        userPreferencesRepository.setLogKeepMb(value.coerceIn(MIN_LOG_KEEP_MB, MAX_LOG_KEEP_MB))
    }

    suspend fun setDynamicColor(value: Boolean) {
        userPreferencesRepository.setDynamicColor(value)
    }

    suspend fun setTheme(value: Int) {
        userPreferencesRepository.setTheme(value)
    }

    suspend fun setActiveProvider(value: String?) {
        userPreferencesRepository.setActiveProvider(value)
    }

    suspend fun setProviderOrder(value: List<String>) {
        userPreferencesRepository.setProviderOrder(value)
    }

    suspend fun setShowLength(value: Boolean) {
        userPreferencesRepository.setShowLength(value)
    }

    suspend fun setSummaryLength(value: String) {
        userPreferencesRepository.setSummaryLength(value)
    }

    suspend fun setAutoExtractUrl(value: Boolean) {
        userPreferencesRepository.setAutoExtractUrl(value)
    }

    suspend fun setBilibiliSessData(data: String, expires: Long) {
        userPreferencesRepository.setBilibiliSessData(data, expires)
    }

    suspend fun clearBilibiliSessData() {
        userPreferencesRepository.clearBilibiliSessData()
    }

    suspend fun setIsAppendMode(value: Boolean) {
        userPreferencesRepository.setIsAppendMode(value)
        if (!value) {
            val currentPrompt = userPreferencesRepository.preferencesFlow.first().customBasePrompt
            if (currentPrompt.isEmpty()) {
                userPreferencesRepository.setCustomBasePrompt(defaultSystemPromptPlaceholder)
            }
        }
    }

    suspend fun setCustomBasePrompt(value: String) {
        userPreferencesRepository.setCustomBasePrompt(value)
    }

    suspend fun setAdditionalSystemPrompt(value: String) {
        userPreferencesRepository.setAdditionalSystemPrompt(value)
    }
}
