package io.github.utubesummary.domain.provider

import kotlinx.coroutines.flow.StateFlow

/** The folder the log files are written to (chosen with the folder picker), seen from the Logs screen. */
interface LogFolder {
    /** True while writing to the folder fails (the folder is gone, the access was taken away). */
    val problem: StateFlow<Boolean>

    /** Keeps the right to use the folder after the app is closed and the phone restarted. */
    fun grantAccess(folderUri: String)

    /** Whether the app still holds the permission to use the folder. */
    fun hasAccess(folderUri: String): Boolean

    /** The name of the folder as the user knows it, or null if it cannot be read. */
    fun folderName(folderUri: String): String?

    /** Deletes the log files of the app in the folder (other files are left alone). */
    suspend fun deleteAll()
}
