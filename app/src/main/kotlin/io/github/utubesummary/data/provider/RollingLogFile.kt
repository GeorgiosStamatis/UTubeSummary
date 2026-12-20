package io.github.utubesummary.data.provider

import java.io.File

/**
 * A text file that only keeps its newest part: when it grows beyond [maxChars] the oldest half is dropped. All access
 * is serialized, so entries written from different threads do not mix.
 */
class RollingLogFile(
    private val file: File,
    private val maxChars: Int,
) {
    private val lock = Any()

    fun append(text: String) = synchronized(lock) {
        file.parentFile?.mkdirs()
        file.appendText(text)
        if (file.length() > maxChars) {
            val kept = file.readText().takeLast(maxChars / 2)
            // Start at a line break, so the file does not begin in the middle of a line.
            file.writeText(kept.substringAfter('\n', kept))
        }
    }

    fun read(): String = synchronized(lock) { if (file.isFile) file.readText() else "" }

    fun clear() = synchronized(lock) { file.delete(); Unit }
}
