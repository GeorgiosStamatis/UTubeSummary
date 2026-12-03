package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.beforeRestoreInstant
import io.github.utubesummary.model.isBeforeRestoreFileName
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** How many of the newest daily snapshots are kept. */
const val SNAPSHOTS_KEPT = 3

/** The day of [millis] (milliseconds since 1970), in UTC so the result does not depend on the phone's zone. */
fun utcDateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** How many of the copies made before a restore are kept (the newest). */
const val BEFORE_RESTORE_COPIES_KEPT = 3

/**
 * Which of the copies made before a restore can be deleted: all but the [BEFORE_RESTORE_COPIES_KEPT] newest. The old
 * single copy (`snapshot-before-restore.json`) has no time and counts as the oldest.
 */
fun beforeRestoreCopiesToDelete(fileNames: Collection<String>): List<String> =
    fileNames.filter { isBeforeRestoreFileName(it) }
        .sortedByDescending { beforeRestoreInstant(it) ?: Instant.MIN }
        .drop(BEFORE_RESTORE_COPIES_KEPT)

/** Which daily snapshots stay: the [SNAPSHOTS_KEPT] newest. Everything else can be deleted. */
fun snapshotsToKeep(dates: Collection<LocalDate>): Set<LocalDate> =
    dates.distinct().sortedDescending().take(SNAPSHOTS_KEPT).toSet()
