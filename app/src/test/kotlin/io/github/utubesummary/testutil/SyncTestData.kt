package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.provider.SyncFolderFile
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A summary of [length] made at [at]; [profile] and [language] decide which variant it is. */
fun syncResult(
    text: String,
    at: Long,
    length: SummaryLength = SummaryLength.MEDIUM,
    profile: String? = null,
    language: String? = "content",
) = HistoryLengthResult(
    length = length,
    summary = text,
    profileId = profile,
    language = language,
    createdOn = at,
)

/**
 * An entry of [link] with [results], stored the way the repository stores it: the newest result of each
 * length is the current one, the rest are alternatives, and the newest result is the one shown.
 */
fun syncEntry(
    link: String?,
    vararg results: HistoryLengthResult,
    id: String = "id-${link.orEmpty().hashCode()}-${results.size}",
    pinned: Boolean = false,
    pinnedAt: Long = 0L,
    sourceText: String? = null,
): HistorySummary {
    val ordered = results.sortedByDescending { it.createdOn }
    val current = linkedMapOf<SummaryLength, HistoryLengthResult>()
    val others = mutableListOf<HistoryLengthResult>()
    for (result in ordered) {
        if (current.containsKey(result.length)) others += result else current[result.length] = result
    }
    return HistorySummary(
        id = id,
        title = "Title of ${link ?: sourceText}",
        type = SummaryType.ARTICLE,
        sourceLink = link,
        sourceText = sourceText,
        createdOn = ordered.firstOrNull()?.createdOn ?: 0L,
        length = ordered.first().length,
        lengthResults = current,
        alternatives = others,
        pinned = pinned,
        pinnedAt = pinnedAt,
    )
}

/**
 * What an entry means, without its device-local id: for each entry its source key, its pin and each of its
 * summaries. Two Histories with the same canonical form show the same to the user.
 */
fun canonical(entries: List<HistorySummary>): Set<String> = entries.map { entry ->
    val results = entry.allResultsOldestFirst()
        .sortedBy { historyVariantKey(it) }
        .joinToString(";") { "${historyVariantKey(it)}@${it.createdOn}=${it.summary}" }
    "${historyEntryKey(entry)}|pin=${entry.pinned}@${entry.pinnedAt}|$results"
}.toSet()

/** A clock the test moves by hand. */
class TestClock(var now: Long = 1_000L) : Clock {
    override fun nowMillis(): Long = now
}

/** A shared folder held in memory; every device of a test writes into the same one. */
class FakeSyncFolder : SyncFolder {
    val files = linkedMapOf<String, String>()

    /** Names written, in order. */
    val writes = mutableListOf<String>()

    /** Makes every call fail like an unreachable folder. */
    var unreachable = false

    /** Makes writes fail while the folder can still be read (a folder without write permission). */
    var failWrites = false

    /** Writes work but the file never shows up in the listing (a cloud folder that does not list). */
    var hideListing = false

    /** Reads return something else than was written. */
    var corruptReads = false

    /** Called at the start of every listing; a test can make it wait to hold a sync half way. */
    var onList: (suspend () -> Unit)? = null

    private var clock = 0L
    private val modified = mutableMapOf<String, Long>()

    override suspend fun list(): List<SyncFolderFile> {
        onList?.invoke()
        if (unreachable) throw IOException("The folder cannot be reached.")
        if (hideListing) return emptyList()
        return files.keys.map { SyncFolderFile(it, modified.getValue(it)) }
    }

    override suspend fun read(name: String): String {
        if (unreachable) throw IOException("The folder cannot be reached.")
        val content = files[name] ?: throw IOException("No such file: $name")
        return if (corruptReads) content + "?" else content
    }

    override suspend fun openRead(name: String): InputStream = ByteArrayInputStream(read(name).toByteArray(Charsets.UTF_8))

    override suspend fun openWrite(name: String): OutputStream {
        if (unreachable || failWrites) throw IOException("The folder cannot be written.")
        // Like a real file: the content is in place when the stream is closed.
        return object : ByteArrayOutputStream() {
            private var closed = false

            override fun close() {
                if (closed) return
                closed = true
                commit(name, toString(Charsets.UTF_8))
            }
        }
    }

    override suspend fun write(name: String, content: String) {
        if (unreachable || failWrites) throw IOException("The folder cannot be written.")
        commit(name, content)
    }

    private fun commit(name: String, content: String) {
        files[name] = content
        writes += name
        modified[name] = ++clock
    }

    override suspend fun delete(name: String) {
        if (unreachable) throw IOException("The folder cannot be reached.")
        files.remove(name)
        modified.remove(name)
    }

    /** Puts a file there as if another app version or a damaged copy had written it. */
    fun plant(name: String, content: String) {
        files[name] = content
        modified[name] = ++clock
    }
}
