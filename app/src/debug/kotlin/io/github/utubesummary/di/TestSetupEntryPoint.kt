package io.github.utubesummary.di

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.utubesummary.domain.repository.AIProviderConfigRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository

/**
 * Lets the UI tests (`src/androidTest`) set up a provider without typing it into Settings. It is in the debug
 * source set, so release builds do not have it.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TestSetupEntryPoint {
    fun providerConfigs(): AIProviderConfigRepository
    fun preferences(): UserPreferencesRepository
}
