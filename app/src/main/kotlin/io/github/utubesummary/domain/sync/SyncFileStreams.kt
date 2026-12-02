package io.github.utubesummary.domain.sync

import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.model.SyncDeletion
import io.github.utubesummary.model.SyncFooter
import io.github.utubesummary.model.SyncHeader
import io.github.utubesummary.model.SyncProfile
import io.github.utubesummary.model.SyncProfileDeletion
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.toSyncEntry

/** How many entries are read from the database at a time when a sync file is written. */
const val SYNC_PAGE_SIZE = 200

/**
 * Writes the History of [repository] into [out] as a sync file, a page of entries at a time, followed by the
 * given deletions and profiles. Entries without a source are left out (the others cannot be matched). Returns the
 * footer, which says what the file holds; with [DiscardingAppendable] nothing is written and only the footer is made.
 */
suspend fun writeSyncFile(
    out: Appendable,
    header: SyncHeader,
    repository: HistoryRepository,
    deletions: List<SyncDeletion> = emptyList(),
    profiles: List<SyncProfile> = emptyList(),
    profileDeletions: List<SyncProfileDeletion> = emptyList(),
): SyncFooter {
    val writer = SyncFileWriter(out, header)
    repository.forEachSummaryPage(SYNC_PAGE_SIZE) { page ->
        page.filter { historyEntryKey(it) != null }.forEach { writer.entry(it.toSyncEntry()) }
    }
    deletions.forEach(writer::deletion)
    profiles.forEach(writer::profile)
    profileDeletions.forEach(writer::profileDeletion)
    return writer.finish()
}

/** Writes the sync file [name] into this folder (see [writeSyncFile]); returns its footer. */
suspend fun SyncFolder.writeSyncFile(
    name: String,
    header: SyncHeader,
    repository: HistoryRepository,
    deletions: List<SyncDeletion> = emptyList(),
    profiles: List<SyncProfile> = emptyList(),
    profileDeletions: List<SyncProfileDeletion> = emptyList(),
): SyncFooter = openWrite(name).bufferedWriter(Charsets.UTF_8).use { out ->
    writeSyncFile(out, header, repository, deletions, profiles, profileDeletions)
}

/** Reads the sync file [name] of this folder, line by line. */
suspend fun SyncFolder.readSyncFile(name: String): SyncFileReadResult =
    openRead(name).bufferedReader(Charsets.UTF_8).use { SyncFileCodec.decode(it) }

/** What the last line of the sync file [name] says, or null when there is no such file or it has no footer. */
suspend fun SyncFolder.readSyncFooter(name: String): SyncFooter? {
    if (list().none { it.name == name }) return null
    return openRead(name).bufferedReader(Charsets.UTF_8).use { SyncFileCodec.readFooter(it) }
}
