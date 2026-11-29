package io.github.utubesummary.data.local.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import io.github.utubesummary.model.HistoryDeletion

/** A remembered deletion (see [HistoryDeletion]); an empty [variantKey] means the whole entry. */
@Entity(tableName = "history_deletions", primaryKeys = ["entryKey", "variantKey"])
data class HistoryDeletionEntity(
    val entryKey: String,
    @ColumnInfo(defaultValue = "''")
    val variantKey: String = "",
    val deletedAt: Long,
)

fun HistoryDeletionEntity.toDeletion() = HistoryDeletion(entryKey, variantKey, deletedAt)

fun HistoryDeletion.toDeletionEntity() = HistoryDeletionEntity(entryKey, variantKey, deletedAt)
