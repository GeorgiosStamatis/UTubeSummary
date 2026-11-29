package io.github.utubesummary.domain.provider

import javax.inject.Qualifier

/** Marks the optional second folder (another cloud) that only receives the daily snapshots. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class BackupFolder
