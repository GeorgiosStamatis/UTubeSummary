package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SNAPSHOT_BEFORE_RESTORE_FILE
import io.github.utubesummary.model.snapshotDate
import io.github.utubesummary.model.snapshotFileName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SnapshotRetentionTest {

    private fun day(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    private val today = day(2026, 11, 29)

    @Test
    fun `fewer than seven snapshots are all kept`() {
        val dates = listOf(day(2026, 11, 29), day(2026, 11, 28), day(2026, 11, 20))

        assertEquals(dates.toSet(), snapshotsToKeep(dates, today))
    }

    @Test
    fun `of many days of this month only the seven newest are kept`() {
        val dates = (20..29).map { day(2026, 11, it) }

        val keep = snapshotsToKeep(dates, today)

        assertEquals((23..29).map { day(2026, 11, it) }.toSet(), keep)
    }

    @Test
    fun `the newest snapshot of each of the three months before is kept`() {
        val recent = (23..29).map { day(2026, 11, it) }
        val older = listOf(
            day(2026, 10, 31), day(2026, 10, 15),
            day(2026, 9, 30), day(2026, 9, 2),
            day(2026, 8, 20),
            day(2026, 7, 31),
        )

        val keep = snapshotsToKeep(recent + older, today)

        assertEquals(recent.toSet() + day(2026, 10, 31) + day(2026, 9, 30) + day(2026, 8, 20), keep)
    }

    @Test
    fun `the month rule works across the turn of the year`() {
        val now = day(2027, 1, 10)
        val recent = (4..10).map { day(2027, 1, it) }
        val older = listOf(day(2026, 12, 31), day(2026, 12, 1), day(2026, 11, 30), day(2026, 10, 31), day(2026, 9, 30))

        val keep = snapshotsToKeep(recent + older, now)

        assertEquals(recent.toSet() + day(2026, 12, 31) + day(2026, 11, 30) + day(2026, 10, 31), keep)
    }

    @Test
    fun `after a long break the seven newest are still kept even if they are old`() {
        val dates = (1..10).map { day(2026, 10, it) }

        val keep = snapshotsToKeep(dates, today)

        assertEquals((4..10).map { day(2026, 10, it) }.toSet(), keep)
    }

    @Test
    fun `the order and repeats of the input do not matter`() {
        val dates = listOf(day(2026, 11, 3), day(2026, 11, 29), day(2026, 10, 5), day(2026, 11, 29), day(2026, 10, 28))

        assertEquals(snapshotsToKeep(dates.sorted(), today), snapshotsToKeep(dates.shuffled(), today))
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
}
