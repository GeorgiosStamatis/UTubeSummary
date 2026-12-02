package io.github.utubesummary.domain.provider

/** What the app needs to know about a folder the user picked, besides reading and writing its files. */
interface SyncFolderAccess {
    /** Keeps the right to use the folder after the app is closed and the phone restarted. */
    fun grantAccess(folderUri: String)

    /** Whether the app still holds the permission to use the folder (Android takes it away after a restore or a revoke). */
    fun hasAccess(folderUri: String): Boolean

    /** The name of the folder as the user knows it, or null if it cannot be read. */
    fun folderName(folderUri: String): String?
}

/** The name this device suggests for itself (for example the phone model). */
interface DeviceNameProvider {
    fun defaultName(): String
}
