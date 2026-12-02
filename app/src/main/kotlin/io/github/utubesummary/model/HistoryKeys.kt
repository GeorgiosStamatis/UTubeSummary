package io.github.utubesummary.model

import java.net.URI
import java.security.MessageDigest

private const val TEXT_KEY_HEX_LENGTH = 32

/**
 * Identifies a History entry across devices: its source link, or for pasted text the text itself
 * (as a hash, so the key stays short). Null for an entry that has neither, which stays on its device.
 *
 * The same video is one entry whatever the form of its link: every YouTube link form (`watch?v=`,
 * `youtu.be/`, `shorts/`, with or without `si=` and other parameters) gives `video:yt:<id>`; another web link
 * is compared without `www.`/`m.`, `http` or `https`, the fragment, a trailing `/` and tracking parameters.
 * Other links (for example a document of this phone) are compared as they are.
 */
fun historyEntryKey(sourceLink: String?, sourceText: String?): String? {
    val link = sourceLink?.trim()
    if (!link.isNullOrEmpty()) return canonicalLinkKey(link)
    val text = sourceText?.trim()
    if (!text.isNullOrEmpty()) return "text:" + sha256Hex(text).take(TEXT_KEY_HEX_LENGTH)
    return null
}

fun historyEntryKey(entry: HistorySummary): String? = historyEntryKey(entry.sourceLink, entry.sourceText)

/**
 * The key of an entry as it is now, for a key written by an older version (`link:<the link as it was>`): the
 * deletions that older versions remembered and sent keep their meaning.
 */
fun canonicalEntryKey(key: String): String =
    if (key.startsWith(LINK_KEY_PREFIX)) canonicalLinkKey(key.removePrefix(LINK_KEY_PREFIX)) else key

private const val LINK_KEY_PREFIX = "link:"

private val TRACKING_PARAMETERS = setOf("si", "fbclid", "gclid", "feature", "igshid")

private fun canonicalLinkKey(link: String): String {
    youtubeVideoId(link)?.let { return "video:yt:$it" }
    return LINK_KEY_PREFIX + normalizedWebLink(link)
}

/** [link] without the parts that do not tell pages apart; anything that is not an http(s) link stays as it is. */
private fun normalizedWebLink(link: String): String {
    val lower = link.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return link
    val uri = runCatching { URI(link) }.getOrNull() ?: return link
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return link
    val port = if (uri.port != -1) ":${uri.port}" else ""
    val path = uri.rawPath.orEmpty().trimEnd('/')
    val query = uri.rawQuery.orEmpty().split('&')
        .filter { it.isNotEmpty() }
        .filterNot { parameter ->
            val name = parameter.substringBefore('=').lowercase()
            name.startsWith("utm_") || name in TRACKING_PARAMETERS
        }
        .joinToString("&")
    return "https://$host$port$path" + if (query.isNotEmpty()) "?$query" else ""
}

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
