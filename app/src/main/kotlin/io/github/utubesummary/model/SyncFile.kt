package io.github.utubesummary.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The version of the sync file format this app writes (2: JSON Lines, one object per line, ending in a footer
 * that shows the file is complete). Files of format 1 (one pretty-printed JSON object) are still read. A file
 * with a higher version is not read.
 */
const val SYNC_FORMAT_VERSION = 2

/** Marks a file as written by this app. */
const val SYNC_FILE_APP = "utubesummary"

/**
 * What one device writes into the sync folder (`history-<deviceId>.json`): its whole History and its
 * remembered deletions. Separate from the domain model on purpose: this is a file format other devices
 * (and later versions) read, so it changes only deliberately.
 */
@Serializable
data class SyncFile(
    val format: Int = SYNC_FORMAT_VERSION,
    val app: String = SYNC_FILE_APP,
    val deviceId: String,
    val deviceName: String,
    val writtenAt: Long,
    val entries: List<SyncEntry> = emptyList(),
    val deletions: List<SyncDeletion> = emptyList(),
    /** The device's custom and edited built-in profiles (not the Default profile). Added after format 1 was written; older files have none. */
    val profiles: List<SyncProfile> = emptyList(),
    val profileDeletions: List<SyncProfileDeletion> = emptyList(),
    /** The questions kept with the entries (0.13.0). Older files have none; an older reader skips the lines. */
    val questions: List<SyncQuestion> = emptyList(),
    val questionDeletions: List<SyncQuestionDeletion> = emptyList(),
)

/** The first line of a sync file of format 2. */
@Serializable
data class SyncHeader(
    val app: String = SYNC_FILE_APP,
    val format: Int = SYNC_FORMAT_VERSION,
    val deviceId: String,
    val deviceName: String,
    val writtenAt: Long,
)

/**
 * The last line of a sync file of format 2: how many lines of each kind came before and a digest of them. A file
 * without it, or whose counts or digest do not match, was cut off or damaged and is not read.
 */
@Serializable
data class SyncFooter(
    val entries: Int = 0,
    val deletions: Int = 0,
    val profiles: Int = 0,
    val profileDeletions: Int = 0,
    /** The number of `question` and `questionDeletion` lines (0.13.0); an older file has none, which counts as 0. */
    val questions: Int = 0,
    val questionDeletions: Int = 0,
    val digest: String = "",
)

@Serializable
data class SyncProfile(
    val id: String,
    val name: String = "",
    val basePrompt: String = "",
    val structuredOutput: Boolean = false,
    val updatedAt: Long = 0L,
)

@Serializable
data class SyncProfileDeletion(
    val id: String,
    val deletedAt: Long,
)

/** One question with its answer (docs/SAVED_QUESTIONS.md, section 7.1). */
@Serializable
data class SyncQuestion(
    val id: String,
    val entryKey: String,
    val question: String,
    val answer: String,
    val askedAt: Long,
    val provider: String? = null,
    val model: String? = null,
    val fromSummary: Boolean = false,
    val shortened: Boolean = false,
    val textCut: Boolean = false,
)

/** A question deleted by the user (section 7.2). */
@Serializable
data class SyncQuestionDeletion(
    val id: String,
    val entryKey: String,
    val deletedAt: Long,
)

@Serializable
data class SyncEntry(
    val title: String,
    val author: String = "",
    val createdOn: Long = 0L,
    /** [SummaryType] name. */
    val type: String,
    /** [VideoSubtype] name, or null. */
    val subtype: String? = null,
    val sourceLink: String? = null,
    val sourceText: String? = null,
    /** [SummaryLength] name of the summary shown first. */
    val length: String,
    val pinned: Boolean = false,
    val pinnedAt: Long = 0L,
    /** Every summary of the entry. */
    val results: List<SyncResult> = emptyList(),
)

@Serializable
data class SyncResult(
    /** [SummaryLength] name. */
    val length: String,
    val summary: String,
    val provider: String? = null,
    val model: String? = null,
    val overview: String? = null,
    val keyPoints: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val profileId: String? = null,
    val profileName: String? = null,
    val language: String? = null,
    val createdOn: Long = 0L,
    val sourceFingerprint: String? = null,
)

@Serializable
data class SyncDeletion(
    val entryKey: String,
    val variantKey: String = "",
    val deletedAt: Long,
)

/** This device as the sync sees it: a stable id (names its file) and the name shown to the user. */
data class SyncDevice(val id: String, val name: String)

/** The file name of a device's History in the sync folder. */
fun syncFileName(deviceId: String): String = "history-$deviceId.json"

private val syncFileNamePattern = Regex("""history-.+\.json""")

/** Whether [fileName] looks like the History file of some device (or a copy of one made by a cloud drive). */
fun isSyncFileName(fileName: String): Boolean = syncFileNamePattern.matches(fileName)

private val deviceFilePattern = Regex("""history-([A-Za-z0-9]+)\.json""")

/**
 * The device id in the name of a device's own file (`history-<id>.json`), or null for any other name, such as a
 * copy a cloud drive made (`history-abc (1).json`, `history-abc copy.json`).
 */
fun syncFileDeviceId(fileName: String): String? = deviceFilePattern.matchEntire(fileName)?.groupValues?.get(1)

private val snapshotCopyPattern = Regex("""snapshot-\d{4}-\d{2}-\d{2}(?: \(\d+\)| copy[^.]*)\.json""")

/** Whether [fileName] is a copy of a daily snapshot that a cloud drive made (`snapshot-2026-12-03 (1).json`). */
fun isSnapshotCopyName(fileName: String): Boolean = snapshotCopyPattern.matches(fileName)

/** The copy of the whole History that is written once a day, so a mistake can be undone. */
fun snapshotFileName(date: LocalDate): String = "snapshot-$date.json"

/** The copy of the History made just before a restore, as older versions wrote it (one file, overwritten). */
const val SNAPSHOT_BEFORE_RESTORE_FILE = "snapshot-before-restore.json"

private val beforeRestoreFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").withZone(ZoneOffset.UTC)
private val beforeRestorePattern = Regex("""snapshot-before-restore-(\d{4}-\d{2}-\d{2}-\d{6})\.json""")

/** The name of the copy made just before a restore at [at]; the last few of them are kept. */
fun beforeRestoreFileName(at: Instant): String = "snapshot-before-restore-${beforeRestoreFormat.format(at)}.json"

/** When the restore of the copy named [fileName] happened (UTC), or null when it is not such a name. */
fun beforeRestoreInstant(fileName: String): Instant? =
    beforeRestorePattern.matchEntire(fileName)?.groupValues?.get(1)?.let {
        runCatching { LocalDateTime.parse(it, beforeRestoreFormat).toInstant(ZoneOffset.UTC) }.getOrNull()
    }

/** Whether [fileName] is a copy made before a restore: the old single file or one with a time in its name. */
fun isBeforeRestoreFileName(fileName: String): Boolean =
    fileName == SNAPSHOT_BEFORE_RESTORE_FILE || beforeRestoreInstant(fileName) != null

private val snapshotFileNamePattern = Regex("""snapshot-(\d{4}-\d{2}-\d{2})\.json""")

/** The day of a daily snapshot's file name, or null when [fileName] is not one (the restore copy is not). */
fun snapshotDate(fileName: String): LocalDate? =
    snapshotFileNamePattern.matchEntire(fileName)?.groupValues?.get(1)
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

fun HistorySummary.toSyncEntry(): SyncEntry = SyncEntry(
    title = title,
    author = author,
    createdOn = createdOn,
    type = type.name,
    subtype = subtype?.name,
    sourceLink = sourceLink,
    sourceText = sourceText,
    length = length.name,
    pinned = pinned,
    pinnedAt = pinnedAt,
    results = allResultsOldestFirst().map { it.toSyncResult() },
)

fun HistoryLengthResult.toSyncResult(): SyncResult = SyncResult(
    length = length.name,
    summary = summary,
    provider = provider,
    model = model,
    overview = overview,
    keyPoints = keyPoints,
    tags = tags,
    profileId = profileId,
    profileName = profileName,
    language = language,
    createdOn = createdOn,
    sourceFingerprint = sourceFingerprint,
)

/**
 * The entry as a History entry of this device, or null when it cannot be read (an unknown type or a
 * summary without a known length). The entry gets a new id: ids are only meaningful on one device.
 */
fun SyncEntry.toHistorySummary(): HistorySummary? {
    val entryType = SummaryType.entries.firstOrNull { it.name == type } ?: return null
    val shownLength = SummaryLength.entries.firstOrNull { it.name == length } ?: return null
    val readResults = results.map { it.toHistoryResult() ?: return null }
    if (readResults.isEmpty()) return null
    val current = linkedMapOf<SummaryLength, HistoryLengthResult>()
    val others = mutableListOf<HistoryLengthResult>()
    // Newest of each length is the current one (the same rule as when a summary is added).
    for (result in readResults.sortedByDescending { it.createdOn }) {
        if (current.containsKey(result.length)) others += result else current[result.length] = result
    }
    return HistorySummary(
        title = title,
        author = author,
        createdOn = createdOn,
        length = shownLength,
        type = entryType,
        subtype = subtype?.let { name -> VideoSubtype.entries.firstOrNull { it.name == name } },
        sourceLink = sourceLink,
        sourceText = sourceText,
        lengthResults = current,
        alternatives = others,
        pinned = pinned,
        pinnedAt = pinnedAt,
    )
}

private fun SyncResult.toHistoryResult(): HistoryLengthResult? {
    val resultLength = SummaryLength.entries.firstOrNull { it.name == length } ?: return null
    return HistoryLengthResult(
        length = resultLength,
        summary = summary,
        provider = provider,
        model = model,
        overview = overview,
        keyPoints = keyPoints,
        tags = tags,
        profileId = profileId,
        profileName = profileName,
        language = language,
        createdOn = createdOn,
        sourceFingerprint = sourceFingerprint,
    )
}

fun HistoryDeletion.toSyncDeletion() = SyncDeletion(entryKey, variantKey, deletedAt)

fun SyncDeletion.toHistoryDeletion() = HistoryDeletion(entryKey, variantKey, deletedAt)

fun ProfileEntry.toSyncProfile() = SyncProfile(id, name, basePrompt, structuredOutput, updatedAt)

fun SyncProfile.toProfileEntry() = ProfileEntry(id, name, basePrompt, structuredOutput, updatedAt)

fun ProfileDeletion.toSyncProfileDeletion() = SyncProfileDeletion(id, deletedAt)

fun SyncProfileDeletion.toProfileDeletion() = ProfileDeletion(id, deletedAt)

/** A kept question as written in a sync file; the entry key is written as this device knows it. */
fun HistoryQuestion.toSyncQuestion() = SyncQuestion(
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

/** The question as this device keeps it; an entry key written by an older version is read as it is now. */
fun SyncQuestion.toHistoryQuestion() = HistoryQuestion(
    id = id,
    entryKey = canonicalEntryKey(entryKey),
    question = question,
    answer = answer,
    askedAt = askedAt,
    provider = provider,
    model = model,
    fromSummary = fromSummary,
    shortened = shortened,
    textCut = textCut,
)

fun QuestionDeletion.toSyncQuestionDeletion() = SyncQuestionDeletion(id, entryKey, deletedAt)

fun SyncQuestionDeletion.toQuestionDeletion() = QuestionDeletion(id, canonicalEntryKey(entryKey), deletedAt)
