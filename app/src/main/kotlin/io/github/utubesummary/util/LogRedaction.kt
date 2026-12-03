package io.github.utubesummary.util

/** A log line longer than this is cut (a response body, for example). */
private const val MAX_LOG_CHARS = 600

// The end of an address is not the punctuation that may follow it in a sentence.
private val webAddress = Regex("""(https?)://([^\s/?#:"'<>]+)(?::\d+)?[^\s"'<>]*(?<![.,:;)])""", RegexOption.IGNORE_CASE)
private val deviceAddress = Regex("""\b(content|file)://([^\s/"'<>]*)[^\s"'<>]*(?<![.,:;)])""", RegexOption.IGNORE_CASE)

/** An absolute path with at least two parts, such as /storage/emulated/0/Download/x.pdf (not "/player" or "text/html"). */
private val absolutePath = Regex("""(?<![\w:/.])/(?:[\w.\-@+%]+/)+[\w.\-@+%]*""")

private val documentName = Regex(
    """[^\s/\\"'<>]+\.(pdf|docx?|txt|md|png|jpe?g|webp|gif|heic)\b""",
    RegexOption.IGNORE_CASE,
)

private val bearerToken = Regex("""\bBearer\s+[\w.\-~+/=]+""", RegexOption.IGNORE_CASE)
private val secretParameter = Regex(
    """\b(api[_-]?key|key|token|access_token|sig|signature|authorization)=([^&\s"']+)""",
    RegexOption.IGNORE_CASE,
)
private val keyLikeToken = Regex("""\b(?:(?:sk|gsk|xai|pk)[-_][A-Za-z0-9_\-]{16,}|AIza[0-9A-Za-z_\-]{20,})""")

/**
 * [text] for a log of a release build: links keep only the host (it tells which site failed), `content://` and
 * `file://` addresses keep only the authority, paths and the names of documents and images are hidden, and tokens,
 * keys and key parameters are replaced. Status codes, class names, video ids and attempt names stay, so a bug report
 * still shows what failed. A long text is cut. Best effort: a file name with spaces keeps its first words.
 */
fun redactForLog(text: String): String {
    var result = text
        .replace(webAddress) { "${it.groupValues[1]}://${it.groupValues[2]}/…" }
        .replace(deviceAddress) { "${it.groupValues[1]}://${it.groupValues[2]}/…" }
        .replace(absolutePath, "<path>")
        .replace(documentName) { "<file>.${it.groupValues[1]}" }
        .replace(bearerToken, "Bearer …")
        .replace(secretParameter) { "${it.groupValues[1]}=…" }
        .replace(keyLikeToken, "…")
    if (result.length > MAX_LOG_CHARS) result = result.take(MAX_LOG_CHARS) + " …"
    return result
}
