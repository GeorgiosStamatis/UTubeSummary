package io.github.utubesummary.data.local.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.searchText

/** A question kept with its History entry (see [HistoryQuestion]); [searchText] is what the History search compares. */
@Entity(tableName = "history_questions", indices = [Index(value = ["entryKey"])])
data class HistoryQuestionEntity(
    @PrimaryKey
    val id: String,
    val entryKey: String,
    val question: String,
    val answer: String,
    val askedAt: Long,
    @ColumnInfo(defaultValue = "NULL")
    val provider: String? = null,
    @ColumnInfo(defaultValue = "NULL")
    val model: String? = null,
    @ColumnInfo(defaultValue = "0")
    val fromSummary: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val shortened: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val textCut: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val searchText: String = "",
)

fun HistoryQuestionEntity.toQuestion() = HistoryQuestion(
    id = id,
    entryKey = entryKey,
    question = question,
    answer = answer,
    askedAt = askedAt,
    provider = provider,
    model = model,
    fromSummary = fromSummary,
    shortened = shortened,
    textCut = textCut,
)

fun HistoryQuestion.toEntity() = HistoryQuestionEntity(
    id = id,
    entryKey = entryKey,
    question = question,
    answer = answer,
    askedAt = askedAt,
    provider = provider,
    model = model,
    fromSummary = fromSummary,
    shortened = shortened,
    textCut = textCut,
    searchText = searchText(),
)

/** How many questions an entry key has. */
data class QuestionCountRow(val entryKey: String, val count: Int)
