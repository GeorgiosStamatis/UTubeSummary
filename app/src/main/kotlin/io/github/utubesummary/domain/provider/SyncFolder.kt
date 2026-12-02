package io.github.utubesummary.domain.provider

import java.io.InputStream
import java.io.OutputStream

/** A file in the sync folder and when it was last changed (milliseconds since 1970). */
data class SyncFolderFile(val name: String, val modifiedAt: Long)

/**
 * The shared folder the devices synchronize through (a folder of a cloud drive, chosen with Android's
 * file picker). Every method may throw an `IOException` when the folder cannot be reached.
 */
interface SyncFolder {
    /** The files in the folder (not in sub-folders). */
    suspend fun list(): List<SyncFolderFile>

    /** Opens the file called [name] for reading. The caller closes the stream. */
    suspend fun openRead(name: String): InputStream

    /**
     * Creates the file called [name], or empties it if it exists, and opens it for writing. The new content is
     * in place when the caller closes the stream.
     */
    suspend fun openWrite(name: String): OutputStream

    /** The text of the file called [name]. */
    suspend fun read(name: String): String = openRead(name).bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** Creates or replaces the file called [name]. */
    suspend fun write(name: String, content: String) {
        openWrite(name).bufferedWriter(Charsets.UTF_8).use { it.write(content) }
    }

    /** Deletes the file called [name]; nothing happens if it does not exist. */
    suspend fun delete(name: String)
}
