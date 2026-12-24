package io.github.utubesummary.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.utubesummary.data.provider.AndroidAppLocaleProvider
import io.github.utubesummary.data.provider.AndroidDeviceNameProvider
import io.github.utubesummary.data.provider.AndroidDocumentMetadataProvider
import io.github.utubesummary.data.provider.SafBackupFolder
import io.github.utubesummary.data.provider.SafSyncFolder
import io.github.utubesummary.data.provider.FolderLogWriter
import io.github.utubesummary.data.provider.WorkManagerSyncScheduler
import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.LogFolder
import io.github.utubesummary.data.provider.YouTubeOEmbedVideoInfoProvider
import io.github.utubesummary.domain.provider.VideoInfoProvider
import io.github.utubesummary.domain.usecase.GetLinkPreviewUseCase
import io.github.utubesummary.domain.usecase.KeptQuestions
import io.github.utubesummary.domain.usecase.KeptQuestionsImpl
import io.github.utubesummary.domain.usecase.GetLinkPreviewUseCaseImpl
import io.github.utubesummary.domain.usecase.GetTranscriptUseCase
import io.github.utubesummary.domain.usecase.GetTranscriptUseCaseImpl
import io.github.utubesummary.data.repository.AIProviderConfigRepositoryImpl
import io.github.utubesummary.data.repository.HistoryQuestionRepositoryImpl
import io.github.utubesummary.data.repository.HistoryRepositoryImpl
import io.github.utubesummary.data.repository.UserPreferencesRepositoryImpl
import io.github.utubesummary.domain.provider.AppLocaleProvider
import io.github.utubesummary.domain.provider.BackupFolder
import io.github.utubesummary.domain.provider.DeviceNameProvider
import io.github.utubesummary.domain.provider.SyncChangeListener
import io.github.utubesummary.domain.provider.SyncScheduler
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.provider.SyncFolderAccess
import io.github.utubesummary.domain.provider.ProviderConnectionChecker
import io.github.utubesummary.data.provider.AndroidTextFileReader
import io.github.utubesummary.data.provider.AndroidBinaryFileWriter
import io.github.utubesummary.data.provider.AndroidTextFileWriter
import io.github.utubesummary.data.provider.InMemorySourceTextStore
import io.github.utubesummary.domain.provider.TextFileReader
import io.github.utubesummary.domain.provider.BinaryFileWriter
import io.github.utubesummary.domain.provider.TextFileWriter
import io.github.utubesummary.domain.usecase.ImportVideoSummariesUseCase
import io.github.utubesummary.domain.usecase.ImportVideoSummariesUseCaseImpl
import io.github.utubesummary.data.provider.KtorProviderConnectionChecker
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.domain.usecase.AskAboutContentUseCase
import io.github.utubesummary.domain.usecase.AskAboutContentUseCaseImpl
import io.github.utubesummary.domain.provider.DocumentMetadataProvider
import io.github.utubesummary.domain.repository.AIProviderConfigRepository
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.usecase.ApplySettingsImportUseCase
import io.github.utubesummary.domain.usecase.ApplySettingsImportUseCaseImpl
import io.github.utubesummary.domain.usecase.ExportHistoryUseCase
import io.github.utubesummary.domain.usecase.ExportSettingsUseCase
import io.github.utubesummary.domain.usecase.ExportSettingsUseCaseImpl
import io.github.utubesummary.domain.usecase.ReadSettingsFileUseCase
import io.github.utubesummary.domain.usecase.ReadSettingsFileUseCaseImpl
import io.github.utubesummary.domain.usecase.UpdateHistoryEntryUseCase
import io.github.utubesummary.domain.usecase.UpdateHistoryEntryUseCaseImpl
import io.github.utubesummary.domain.usecase.ExportHistoryUseCaseImpl
import io.github.utubesummary.domain.usecase.SummarizeContentUseCase
import io.github.utubesummary.domain.usecase.SummarizeContentUseCaseImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindLlmDebugLog(impl: FolderLogWriter): LlmDebugLog

    @Binds
    @Singleton
    abstract fun bindLogFolder(impl: FolderLogWriter): LogFolder

    @Binds
    @Singleton
    abstract fun bindVideoInfoProvider(impl: YouTubeOEmbedVideoInfoProvider): VideoInfoProvider

    @Binds
    abstract fun bindGetTranscriptUseCase(impl: GetTranscriptUseCaseImpl): GetTranscriptUseCase

    @Binds
    abstract fun bindGetLinkPreviewUseCase(impl: GetLinkPreviewUseCaseImpl): GetLinkPreviewUseCase

    @Binds
    @Singleton
    abstract fun bindHistoryRepository(impl: HistoryRepositoryImpl): HistoryRepository

    @Binds
    @Singleton
    abstract fun bindHistoryQuestionRepository(impl: HistoryQuestionRepositoryImpl): HistoryQuestionRepository

    @Binds
    abstract fun bindKeptQuestions(impl: KeptQuestionsImpl): KeptQuestions

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(impl: UserPreferencesRepositoryImpl): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAIProviderConfigRepository(impl: AIProviderConfigRepositoryImpl): AIProviderConfigRepository

    @Binds
    @Singleton
    abstract fun bindDocumentMetadataProvider(impl: AndroidDocumentMetadataProvider): DocumentMetadataProvider

    @Binds
    @Singleton
    abstract fun bindAppLocaleProvider(impl: AndroidAppLocaleProvider): AppLocaleProvider

    @Binds
    @Singleton
    abstract fun bindProviderConnectionChecker(impl: KtorProviderConnectionChecker): ProviderConnectionChecker

    @Binds
    @Singleton
    abstract fun bindSourceTextStore(impl: InMemorySourceTextStore): SourceTextStore

    @Binds
    @Singleton
    abstract fun bindAskAboutContentUseCase(impl: AskAboutContentUseCaseImpl): AskAboutContentUseCase

    @Binds
    @Singleton
    abstract fun bindTextFileReader(impl: AndroidTextFileReader): TextFileReader

    @Binds
    @Singleton
    abstract fun bindUpdateHistoryEntryUseCase(impl: UpdateHistoryEntryUseCaseImpl): UpdateHistoryEntryUseCase

    @Binds
    @Singleton
    abstract fun bindExportHistoryUseCase(impl: ExportHistoryUseCaseImpl): ExportHistoryUseCase

    @Binds
    @Singleton
    abstract fun bindExportSettingsUseCase(impl: ExportSettingsUseCaseImpl): ExportSettingsUseCase

    @Binds
    @Singleton
    abstract fun bindReadSettingsFileUseCase(impl: ReadSettingsFileUseCaseImpl): ReadSettingsFileUseCase

    @Binds
    @Singleton
    abstract fun bindApplySettingsImportUseCase(impl: ApplySettingsImportUseCaseImpl): ApplySettingsImportUseCase

    @Binds
    @Singleton
    abstract fun bindTextFileWriter(impl: AndroidTextFileWriter): TextFileWriter

    @Binds
    @Singleton
    abstract fun bindBinaryFileWriter(impl: AndroidBinaryFileWriter): BinaryFileWriter

    @Binds
    @Singleton
    abstract fun bindImportVideoSummariesUseCase(impl: ImportVideoSummariesUseCaseImpl): ImportVideoSummariesUseCase

    @Binds
    @Singleton
    abstract fun bindSummarizeContentUseCase(impl: SummarizeContentUseCaseImpl): SummarizeContentUseCase

    @Binds
    @Singleton
    abstract fun bindSyncFolder(impl: SafSyncFolder): SyncFolder

    @Binds
    @Singleton
    abstract fun bindSyncFolderAccess(impl: SafSyncFolder): SyncFolderAccess

    @Binds
    abstract fun bindDeviceNameProvider(impl: AndroidDeviceNameProvider): DeviceNameProvider

    @Binds
    @Singleton
    @BackupFolder
    abstract fun bindBackupFolder(impl: SafBackupFolder): SyncFolder

    @Binds
    abstract fun bindSyncScheduler(impl: WorkManagerSyncScheduler): SyncScheduler

    @Binds
    abstract fun bindSyncChangeListener(impl: SyncTrigger): SyncChangeListener
}
