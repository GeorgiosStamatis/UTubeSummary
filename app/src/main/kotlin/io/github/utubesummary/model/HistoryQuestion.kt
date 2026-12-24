package io.github.utubesummary.model

import kotlinx.serialization.Serializable
import java.security.SecureRandom

/**
 * One question asked about a History entry, with its answer (docs/SAVED_QUESTIONS.md, section 3). It belongs to the
 * entry (the video, page or text), found by [entryKey] (see [historyEntryKey]), not to one summary.
 */
@Serializable
data class HistoryQuestion(
    /** 16 lowercase hex characters, made once by the device that asked (see [newQuestionId]); it never changes. */
    val id: String,
    val entryKey: String,
    val question: String,
    val answer: String,
    /** When the answer arrived (milliseconds since 1970); orders the conversation, oldest first. */
    val askedAt: Long,
    /** Who answered (the names of `AIProvider`); display only. */
    val provider: String? = null,
    val model: String? = null,
    /** Answered from the stored summaries only. */
    val fromSummary: Boolean = false,
    /** The text was shortened to fit the model's context window. */
    val shortened: Boolean = false,
    /** The saved text had reached its size limit. */
    val textCut: Boolean = false,
)

/**
 * A remembered deletion of one question, so it reaches the other devices when History is synced (kept for
 * [HISTORY_DELETION_RETENTION_MILLIS], like the deletions of entries). A deleted question never comes back.
 */
data class QuestionDeletion(
    val id: String,
    val entryKey: String,
    val deletedAt: Long,
)

private val questionIdRandom = SecureRandom()
private const val QUESTION_ID_BYTES = 8

/** A new question id: 16 lowercase hexadecimal characters from a secure random source. */
fun newQuestionId(): String {
    val bytes = ByteArray(QUESTION_ID_BYTES).also { questionIdRandom.nextBytes(it) }
    return bytes.joinToString("") { "%02x".format(it) }
}

/** What the History search compares in a question: the question and the answer, normalized like a summary. */
fun HistoryQuestion.searchText(): String = normalizeForSearch("$question\n$answer")
