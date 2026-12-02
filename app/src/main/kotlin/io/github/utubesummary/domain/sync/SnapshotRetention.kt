package io.github.utubesummary.domain.sync

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** How many of the newest daily snapshots are kept. */
const val SNAPSHOTS_KEPT = 3

/** The day of [millis] (milliseconds since 1970), in UTC so the result does not depend on the phone's zone. */
fun utcDateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** Which daily snapshots stay: the [SNAPSHOTS_KEPT] newest. Everything else can be deleted. */
fun snapshotsToKeep(dates: Collection<LocalDate>): Set<LocalDate> =
    dates.distinct().sortedDescending().take(SNAPSHOTS_KEPT).toSet()
