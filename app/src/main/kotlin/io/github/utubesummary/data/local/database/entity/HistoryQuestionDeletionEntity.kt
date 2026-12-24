package io.github.utubesummary.data.local.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import io.github.utubesummary.model.QuestionDeletion

/** A remembered deletion of one question (see [QuestionDeletion]). */
@Entity(tableName = "history_question_deletions")
data class HistoryQuestionDeletionEntity(
    @PrimaryKey
    val id: String,
    val entryKey: String,
    val deletedAt: Long,
)

fun HistoryQuestionDeletionEntity.toQuestionDeletion() = QuestionDeletion(id, entryKey, deletedAt)

fun QuestionDeletion.toDeletionEntity() = HistoryQuestionDeletionEntity(id, entryKey, deletedAt)
