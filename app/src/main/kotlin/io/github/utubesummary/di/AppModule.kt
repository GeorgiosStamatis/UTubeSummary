package io.github.utubesummary.di

import android.content.Context
import androidx.room3.Room
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.serialization.kotlinx.json.json
import io.github.utubesummary.data.AIProviderConfigDao
import io.github.utubesummary.data.AppDatabase
import io.github.utubesummary.data.HistoryDao
import io.github.utubesummary.data.HistoryQuestionDao
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.llm.LLMHandler
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.MODEL_TIMEOUT_MILLIS
import io.github.utubesummary.data.provider.AndroidRequestObserver
import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.RequestRunner
import io.github.utubesummary.domain.provider.ScopedRequestRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import io.github.utubesummary.llm.SummarizationProgress
import javax.inject.Singleton
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IdGenerator
import io.github.utubesummary.domain.provider.RandomIdGenerator
import io.github.utubesummary.domain.provider.SystemClock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.data.provider.CoilImageCacheStorage
import io.github.utubesummary.data.provider.FileSourceTextArchive
import io.github.utubesummary.data.provider.copyDatabaseBeforeUpgrade
import io.github.utubesummary.data.provider.SqliteDatabaseMaintenance
import io.github.utubesummary.domain.provider.DatabaseMaintenance
import io.github.utubesummary.domain.provider.ImageCacheStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private const val DATABASE_NAME = "utubesummary_db"
private const val CONNECT_TIMEOUT_MILLIS = 30_000L
private const val REQUEST_TIMEOUT_MARGIN_MILLIS = 60_000L

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun provideClock(): Clock = SystemClock

    /** The saved texts live in the folder Android leaves out of the backup. */
    @Provides
    @Singleton
    fun provideSourceTextArchive(@ApplicationContext context: Context): SourceTextArchive =
        FileSourceTextArchive(context.noBackupFilesDir.resolve("source_texts"))

    @Provides
    @Singleton
    fun provideDatabaseMaintenance(@ApplicationContext context: Context): DatabaseMaintenance =
        SqliteDatabaseMaintenance(context.getDatabasePath(DATABASE_NAME))

    @Provides
    @Singleton
    fun provideImageCacheStorage(@ApplicationContext context: Context): ImageCacheStorage =
        CoilImageCacheStorage(context)

    @Provides
    @Singleton
    fun provideIdGenerator(): IdGenerator = RandomIdGenerator

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        val migrationV2 = object : Migration(1, 2) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE history ADD COLUMN provider TEXT DEFAULT NULL")
                connection.execSQL("ALTER TABLE history ADD COLUMN model TEXT DEFAULT NULL")
                connection.execSQL("ALTER TABLE history ADD COLUMN lengthResults TEXT DEFAULT NULL")
                connection.execSQL("CREATE TABLE IF NOT EXISTS `ai_provider_config` (`provider` TEXT NOT NULL, `apiKey` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `active_model` TEXT NOT NULL, `models` TEXT DEFAULT NULL, PRIMARY KEY(`provider`))")
            }
        }

        // Keep every profile's result: older results of an item, pinning and the profile filter keys.
        val migrationV3 = object : Migration(2, 3) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE history ADD COLUMN alternatives TEXT DEFAULT NULL")
                connection.execSQL("ALTER TABLE history ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE history ADD COLUMN variantKeys TEXT NOT NULL DEFAULT ''")
            }
        }

        // History sync: when a pin last changed, and the deletions that have to reach the other devices.
        val migrationV4 = object : Migration(3, 4) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE history ADD COLUMN pinnedAt INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("CREATE TABLE IF NOT EXISTS `history_deletions` (`entryKey` TEXT NOT NULL, `variantKey` TEXT NOT NULL DEFAULT '', `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`entryKey`, `variantKey`))")
            }
        }

        // Search: what the search compares, filled in for the existing rows at the first start (see `ensureDeduplicated`).
        val migrationV5 = object : Migration(4, 5) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE history ADD COLUMN searchText TEXT NOT NULL DEFAULT ''")
            }
        }

        // Questions kept with the History entries: the entry key (filled in for the existing rows at the first
        // start, see `ensureDeduplicated`) and the table of the questions.
        val migrationV6 = object : Migration(5, 6) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE history ADD COLUMN entryKey TEXT DEFAULT NULL")
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `history_questions` (`id` TEXT NOT NULL, `entryKey` TEXT NOT NULL, " +
                        "`question` TEXT NOT NULL, `answer` TEXT NOT NULL, `askedAt` INTEGER NOT NULL, " +
                        "`provider` TEXT DEFAULT NULL, `model` TEXT DEFAULT NULL, " +
                        "`fromSummary` INTEGER NOT NULL DEFAULT 0, `shortened` INTEGER NOT NULL DEFAULT 0, " +
                        "`textCut` INTEGER NOT NULL DEFAULT 0, `searchText` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))"
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_history_questions_entryKey` ON `history_questions` (`entryKey`)"
                )
            }
        }

        // Questions in the sync: the remembered deletions of single questions.
        val migrationV7 = object : Migration(6, 7) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `history_question_deletions` (`id` TEXT NOT NULL, " +
                        "`entryKey` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        // A copy of the database as it was, in case the upgrade goes wrong (it is not in the Android backup).
        copyDatabaseBeforeUpgrade(
            databaseFile = context.getDatabasePath(DATABASE_NAME),
            copyFile = context.noBackupFilesDir.resolve("db_backup").resolve("$DATABASE_NAME.before-upgrade"),
            oldVersion = 4,
        )
        copyDatabaseBeforeUpgrade(
            databaseFile = context.getDatabasePath(DATABASE_NAME),
            copyFile = context.noBackupFilesDir.resolve("db_backup").resolve("$DATABASE_NAME.before-upgrade"),
            oldVersion = 5,
        )
        copyDatabaseBeforeUpgrade(
            databaseFile = context.getDatabasePath(DATABASE_NAME),
            copyFile = context.noBackupFilesDir.resolve("db_backup").resolve("$DATABASE_NAME.before-upgrade"),
            oldVersion = 6,
        )

        return Room.databaseBuilder<AppDatabase>(
            context,
            DATABASE_NAME
        )
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(migrationV2, migrationV3, migrationV4, migrationV5, migrationV6, migrationV7)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
            .build()
    }

    @Provides
    @Singleton
    fun provideHistoryDao(appDatabase: AppDatabase): HistoryDao {
        return appDatabase.historyDao()
    }

    @Provides
    @Singleton
    fun provideHistoryQuestionDao(appDatabase: AppDatabase): HistoryQuestionDao {
        return appDatabase.historyQuestionDao()
    }

    @Provides
    @Singleton
    fun provideAIProviderConfigDao(appDatabase: AppDatabase): AIProviderConfigDao {
        return appDatabase.aiProviderConfigDao()
    }

    @Provides
    @Singleton
    fun provideLLMHandler(
        @ApplicationContext context: Context,
        httpClient: HttpClient,
        userPreferencesRepository: UserPreferencesRepository,
        progress: SummarizationProgress,
        debugLog: LlmDebugLog,
    ): LLMHandler {
        return LLMHandler(context, httpClient, userPreferencesRepository, progress, debugLog)
    }

    @Provides
    @Singleton
    fun provideLlmGateway(handler: LLMHandler): LlmGateway = handler

    @Provides
    @Singleton
    fun provideHttpClient(): HttpClient {
        return HttpClient(Android) {
            install(HttpCookies) {
                storage = AcceptAllCookiesStorage()
            }
            install(ContentNegotiation) { json() }
            // The engine's own limit (about 100 s of silence) is shorter than a slow model needs. Koog installs its own
            // HttpTimeout (900 s) over these on its calls, and the limits of the requests themselves (RequestTimeout.kt)
            // decide; a cut after about 100 s therefore comes from outside the app (see `retryOnceIfDropped`).
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                socketTimeoutMillis = MODEL_TIMEOUT_MILLIS
                requestTimeoutMillis = MODEL_TIMEOUT_MILLIS + REQUEST_TIMEOUT_MARGIN_MILLIS
            }
        }
    }

    /** Model requests run in the scope of the app, with a foreground service and notifications around them. */
    @Provides
    @Singleton
    fun provideRequestRunner(observer: AndroidRequestObserver): RequestRunner =
        ScopedRequestRunner(CoroutineScope(SupervisorJob() + Dispatchers.Default), observer)
}