package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SNAPSHOT_BEFORE_RESTORE_FILE
import io.github.utubesummary.model.beforeRestoreFileName
import io.github.utubesummary.model.beforeRestoreInstant
import io.github.utubesummary.model.isBeforeRestoreFileName
import io.github.utubesummary.model.isSnapshotCopyName
import io.github.utubesummary.model.snapshotDate
import io.github.utubesummary.model.snapshotFileName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SnapshotRetentionTest {

    private fun day(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    @Test
    fun `fewer than three snapshots are all kept`() {
        val dates = listOf(day(2026, 11, 29), day(2026, 11, 20))

        assertEquals(dates.toSet(), snapshotsToKeep(dates))
    }

    @Test
    fun `only the three newest snapshots are kept`() {
        val dates = (20..29).map { day(2026, 11, it) }

        assertEquals((27..29).map { day(2026, 11, it) }.toSet(), snapshotsToKeep(dates))
    }

    @Test
    fun `older months keep nothing extra`() {
        val dates = listOf(day(2026, 11, 29), day(2026, 11, 28), day(2026, 11, 27), day(2026, 10, 31), day(2026, 9, 30))

        assertEquals(setOf(day(2026, 11, 29), day(2026, 11, 28), day(2026, 11, 27)), snapshotsToKeep(dates))
    }

    @Test
    fun `after a long break the three newest are still kept even if they are old`() {
        val dates = (1..10).map { day(2026, 10, it) }

        assertEquals((8..10).map { day(2026, 10, it) }.toSet(), snapshotsToKeep(dates))
    }

    @Test
    fun `the order and repeats of the input do not matter`() {
        val dates = listOf(day(2026, 11, 3), day(2026, 11, 29), day(2026, 10, 5), day(2026, 11, 29), day(2026, 10, 28))

        assertEquals(snapshotsToKeep(dates.sorted()), snapshotsToKeep(dates.shuffled()))
    }

    @Test
    fun `a snapshot file name carries its day`() {
        val name = snapshotFileName(day(2026, 11, 29))

        assertEquals("snapshot-2026-11-29.json", name)
        assertEquals(day(2026, 11, 29), snapshotDate(name))
    }

    @Test
    fun `other file names are not daily snapshots`() {
        assertNull(snapshotDate(SNAPSHOT_BEFORE_RESTORE_FILE))
        assertNull(snapshotDate("history-abc.json"))
        assertNull(snapshotDate("snapshot-2026-13-40.json"))
        assertNull(snapshotDate("snapshot-2026-11-29.json.bak"))
    }

    @Test
    fun `the day of a time is taken in UTC`() {
        // 2026-11-29 23:59:59.999 UTC and one millisecond later.
        val endOfDay = day(2026, 11, 30).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        assertEquals(day(2026, 11, 29), utcDateOf(endOfDay - 1))
        assertEquals(day(2026, 11, 30), utcDateOf(endOfDay))
    }

    @Test
    fun `a copy made before a restore carries its time in its name`() {
        val at = Instant.parse("2026-12-03T09:05:07Z")

        val name = beforeRestoreFileName(at)

        assertEquals("snapshot-before-restore-2026-12-03-090507.json", name)
        assertEquals(at, beforeRestoreInstant(name))
        assertTrue(isBeforeRestoreFileName(name))
        assertTrue(isBeforeRestoreFileName(SNAPSHOT_BEFORE_RESTORE_FILE))
        assertNull(beforeRestoreInstant(SNAPSHOT_BEFORE_RESTORE_FILE))
        assertNull(snapshotDate(name))
        assertFalse(isBeforeRestoreFileName("snapshot-2026-12-03.json"))
        assertFalse(isBeforeRestoreFileName("snapshot-before-restore-2026-13-45-999999.json"))
    }

    @Test
    fun `all but the three newest copies made before a restore can be deleted, the old single copy first`() {
        val names = (1..4).map { beforeRestoreFileName(Instant.parse("2026-12-0${it}T10:00:00Z")) } +
            SNAPSHOT_BEFORE_RESTORE_FILE + "snapshot-2026-12-01.json"

        val doomed = beforeRestoreCopiesToDelete(names)

        assertEquals(setOf(SNAPSHOT_BEFORE_RESTORE_FILE, beforeRestoreFileName(Instant.parse("2026-12-01T10:00:00Z"))), doomed.toSet())
    }

    @Test
    fun `three copies or fewer are all kept`() {
        val names = listOf(SNAPSHOT_BEFORE_RESTORE_FILE, beforeRestoreFileName(Instant.parse("2026-12-01T10:00:00Z")))

        assertTrue(beforeRestoreCopiesToDelete(names).isEmpty())
    }

    @Test
    fun `copies of a snapshot made by a cloud drive are recognised`() {
        assertTrue(isSnapshotCopyName("snapshot-2026-12-03 (1).json"))
        assertTrue(isSnapshotCopyName("snapshot-2026-12-03 (12).json"))
        assertTrue(isSnapshotCopyName("snapshot-2026-12-03 copy.json"))
        assertFalse(isSnapshotCopyName("snapshot-2026-12-03.json"))
        assertFalse(isSnapshotCopyName("snapshot-before-restore.json"))
        assertFalse(isSnapshotCopyName("history-abc (1).json"))
    }
}
