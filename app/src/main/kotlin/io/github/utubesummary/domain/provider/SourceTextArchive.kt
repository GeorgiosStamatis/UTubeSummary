package io.github.utubesummary.domain.provider

import io.github.utubesummary.model.SavedTextsUsage

/** The longest text that is saved for one entry; a longer one is cut (about 1 MB, about 20 hours of speech). */
const val MAX_SAVED_TEXT_CHARS = 1_000_000

/**
 * The extracted text (transcript, article, document text) of History entries, saved on this device so questions
 * can be asked about an entry later. It lives outside the backup, is never part of the sync files, and is
 * deleted with its entry. The key is the source of the entry (see `historyEntryKey`), not its id.
 */
interface SourceTextArchive {
    suspend fun save(key: String, text: String)

    suspend fun load(key: String): String?

    suspend fun delete(key: String)

    /** Deletes every saved text whose key is not in [keys]. */
    suspend fun keepOnly(keys: Set<String>)

    suspend fun clear()

    suspend fun usage(): SavedTextsUsage
}

/** Saves nothing; for code that does not take part in saving texts (and for tests). */
object NoSourceTextArchive : SourceTextArchive {
    override suspend fun save(key: String, text: String) = Unit

    override suspend fun load(key: String): String? = null

    override suspend fun delete(key: String) = Unit

    override suspend fun keepOnly(keys: Set<String>) = Unit

    override suspend fun clear() = Unit

    override suspend fun usage(): SavedTextsUsage = SavedTextsUsage()
}
