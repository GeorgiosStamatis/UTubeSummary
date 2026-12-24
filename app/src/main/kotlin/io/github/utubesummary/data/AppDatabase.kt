package io.github.utubesummary.data

import androidx.room3.Database
import androidx.room3.RoomDatabase
import io.github.utubesummary.data.local.database.entity.HistoryDeletionEntity
import io.github.utubesummary.data.local.database.entity.HistoryEntity
import io.github.utubesummary.data.local.database.entity.HistoryQuestionDeletionEntity
import io.github.utubesummary.data.local.database.entity.HistoryQuestionEntity

@Database(
    entities = [
        HistoryEntity::class,
        HistoryDeletionEntity::class,
        HistoryQuestionEntity::class,
        HistoryQuestionDeletionEntity::class,
        AIProviderConfigEntity::class,
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun historyQuestionDao(): HistoryQuestionDao
    abstract fun aiProviderConfigDao(): AIProviderConfigDao
}