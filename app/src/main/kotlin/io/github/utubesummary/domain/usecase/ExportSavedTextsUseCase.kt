package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.BinaryFileWriter
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.model.historyEntryKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/**
 * Writes the saved texts into one ZIP file the user chose: one readable text file per History entry, named
 * after its title and its source. It is a copy for the user to keep (the texts are not in the backup or the
 * sync files); nothing is changed on the device. Returns how many texts were written; when there are none,
 * nothing is written.
 */
class ExportSavedTextsUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val sourceTextArchive: SourceTextArchive,
    private val writer: BinaryFileWriter,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(uri: String): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            if (sourceTextArchive.usage().count == 0) return@runCatching 0
            var written = 0
            val usedNames = mutableSetOf<String>()
            ZipOutputStream(writer.open(uri)).use { zip ->
                for (entry in historyRepository.getAllSummaries()) {
                    val key = historyEntryKey(entry.sourceLink, null) ?: continue
                    val text = sourceTextArchive.load(key) ?: continue
                    val name = uniqueName(zipEntryName(entry.title, key), usedNames)
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    written++
                }
            }
            written
        }
    }
}

private val unsafeNameCharacters = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

/** "Title [source key].txt" with characters that file systems refuse replaced, and a bounded length. */
internal fun zipEntryName(title: String, key: String): String {
    val safeTitle = title.replace(unsafeNameCharacters, "_").trim().take(80).ifBlank { "entry" }
    val safeKey = key.replace(unsafeNameCharacters, "_").take(120)
    return "$safeTitle [$safeKey].txt"
}

private fun uniqueName(name: String, used: MutableSet<String>): String {
    if (used.add(name)) return name
    var number = 2
    while (!used.add("${name.removeSuffix(".txt")} ($number).txt")) number++
    return "${name.removeSuffix(".txt")} ($number).txt"
}
