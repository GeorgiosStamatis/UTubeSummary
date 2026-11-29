package io.github.utubesummary.domain.provider

/** A file in the sync folder and when it was last changed (milliseconds since 1970). */
data class SyncFolderFile(val name: String, val modifiedAt: Long)

/**
 * The shared folder the devices synchronize through (a folder of a cloud drive, chosen with Android's
 * file picker). Every method may throw an `IOException` when the folder cannot be reached.
 */
interface SyncFolder {
    /** The files in the folder (not in sub-folders). */
    suspend fun list(): List<SyncFolderFile>

    /** The text of the file called [name]. */
    suspend fun read(name: String): String

    /** Creates or replaces the file called [name]. */
    suspend fun write(name: String, content: String)

    /** Deletes the file called [name]; nothing happens if it does not exist. */
    suspend fun delete(name: String)
}
