package io.github.utubesummary.data.provider

import io.github.utubesummary.domain.provider.MAX_SAVED_TEXT_CHARS
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.model.SavedTextsUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * One UTF-8 file per entry in [directory]. The app gives it a folder that Android leaves out of the cloud backup
 * and the device transfer. A file is written under a temporary name and renamed, so a text is either complete
 * or not there.
 */
class FileSourceTextArchive(private val directory: File) : SourceTextArchive {

    override suspend fun save(key: String, text: String) = withContext(Dispatchers.IO) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("The folder for saved texts cannot be created.")
        val target = fileOf(key)
        val temporary = File(directory, target.name + TEMPORARY_SUFFIX)
        temporary.writeText(text.take(MAX_SAVED_TEXT_CHARS), Charsets.UTF_8)
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IOException("The text cannot be saved.")
        }
    }

    override suspend fun load(key: String): String? = withContext(Dispatchers.IO) {
        fileOf(key).takeIf { it.isFile }?.readText(Charsets.UTF_8)
    }

    override suspend fun delete(key: String) {
        withContext(Dispatchers.IO) { fileOf(key).delete() }
    }

    override suspend fun keepOnly(keys: Set<String>) {
        withContext(Dispatchers.IO) {
            val keep = keys.map { fileOf(it).name }.toSet()
            textFiles().filter { it.name !in keep }.forEach { it.delete() }
            // A crash while saving leaves a temporary file behind; a recent one may still be being written.
            val staleBefore = System.currentTimeMillis() - STALE_TEMPORARY_MILLIS
            temporaryFiles().filter { it.lastModified() < staleBefore }.forEach { it.delete() }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { directory.listFiles()?.forEach { it.delete() } }
    }

    override suspend fun usage(): SavedTextsUsage = withContext(Dispatchers.IO) {
        val files = textFiles()
        SavedTextsUsage(count = files.size, bytes = files.sumOf { it.length() })
    }

    private fun textFiles(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(TEXT_SUFFIX) }?.toList().orEmpty()

    private fun temporaryFiles(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(TEXT_SUFFIX + TEMPORARY_SUFFIX) }?.toList().orEmpty()

    private fun fileOf(key: String): File = File(directory, sha256Hex(key) + TEXT_SUFFIX)

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val TEXT_SUFFIX = ".txt"
        const val TEMPORARY_SUFFIX = ".tmp"
        const val STALE_TEMPORARY_MILLIS = 60L * 60 * 1000
    }
}
