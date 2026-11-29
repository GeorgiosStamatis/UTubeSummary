package io.github.utubesummary.model

import java.security.MessageDigest

private const val TEXT_KEY_HEX_LENGTH = 32

/**
 * Identifies a History entry across devices: its source link, or for pasted text the text itself
 * (as a hash, so the key stays short). Null for an entry that has neither, which stays on its device.
 * The same trimming is used by the repository when it merges entries of the same source.
 */
fun historyEntryKey(sourceLink: String?, sourceText: String?): String? {
    val link = sourceLink?.trim()
    if (!link.isNullOrEmpty()) return "link:$link"
    val text = sourceText?.trim()
    if (!text.isNullOrEmpty()) return "text:" + sha256Hex(text).take(TEXT_KEY_HEX_LENGTH)
    return null
}

fun historyEntryKey(entry: HistorySummary): String? = historyEntryKey(entry.sourceLink, entry.sourceText)

/**
 * Identifies one summary of an entry: profile, language and length. Two results with the same key are
 * the same variant (the same rule as [isSameVariant]); the newer one replaces the older.
 */
fun historyVariantKey(result: HistoryLengthResult): String =
    "${result.profileId ?: DEFAULT_PROFILE_ID}|${result.language.orEmpty()}|${result.length.name}"

private fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
