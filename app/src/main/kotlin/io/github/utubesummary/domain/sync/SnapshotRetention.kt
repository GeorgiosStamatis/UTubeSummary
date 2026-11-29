package io.github.utubesummary.domain.sync

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** How many of the newest daily snapshots are kept. */
const val SNAPSHOTS_KEPT_DAILY = 7

/** How many earlier months keep their newest snapshot as well. */
const val SNAPSHOT_MONTHS_KEPT = 3

/** The day of [millis] (milliseconds since 1970), in UTC so the result does not depend on the phone's zone. */
fun utcDateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Which daily snapshots stay: the [SNAPSHOTS_KEPT_DAILY] newest, plus the newest one of each of the
 * [SNAPSHOT_MONTHS_KEPT] calendar months before the month of [today]. Everything else can be deleted.
 */
fun snapshotsToKeep(dates: Collection<LocalDate>, today: LocalDate): Set<LocalDate> {
    val newestFirst = dates.distinct().sortedDescending()
    val keep = newestFirst.take(SNAPSHOTS_KEPT_DAILY).toMutableSet()
    val thisMonth = YearMonth.from(today)
    for (monthsBack in 1..SNAPSHOT_MONTHS_KEPT) {
        val month = thisMonth.minusMonths(monthsBack.toLong())
        newestFirst.firstOrNull { YearMonth.from(it) == month }?.let { keep += it }
    }
    return keep
}
