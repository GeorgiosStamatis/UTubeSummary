package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.model.SavedTextsUsage
import java.io.IOException

/** Saved texts held in memory. */
class FakeSourceTextArchive : SourceTextArchive {
    val texts = linkedMapOf<String, String>()

    /** Makes [save] fail like a full disk. */
    var failSave = false

    override suspend fun save(key: String, text: String) {
        if (failSave) throw IOException("The disk is full.")
        texts[key] = text
    }

    override suspend fun load(key: String): String? = texts[key]

    override suspend fun delete(key: String) {
        texts.remove(key)
    }

    override suspend fun keepOnly(keys: Set<String>) {
        texts.keys.retainAll(keys)
    }

    override suspend fun clear() {
        texts.clear()
    }

    override suspend fun usage(): SavedTextsUsage =
        SavedTextsUsage(count = texts.size, bytes = texts.values.sumOf { it.toByteArray().size.toLong() })
}
