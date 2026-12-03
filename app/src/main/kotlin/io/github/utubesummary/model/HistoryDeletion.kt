package io.github.utubesummary.model

/**
 * A remembered deletion, so it can travel to the other devices when History is synchronized.
 *
 * [entryKey] identifies the entry (see [historyEntryKey]). [variantKey] is empty when the whole entry
 * was deleted, otherwise it names the one summary that was removed (see [historyVariantKey]).
 * Anything of that entry (or variant) made at or before [deletedAt] is gone; something made later is new.
 */
data class HistoryDeletion(
    val entryKey: String,
    val variantKey: String = "",
    val deletedAt: Long,
)

/** How long a deletion is remembered: a device that stays offline longer may bring old entries back. */
const val HISTORY_DELETION_RETENTION_MILLIS: Long = 365L * 24 * 60 * 60 * 1000
