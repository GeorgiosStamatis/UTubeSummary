package io.github.utubesummary.model

/** What the user can see and change about History sync. */
data class SyncSettings(
    val enabled: Boolean = false,
    /** The folder's name as the user knows it; null when it cannot be read (or sync is off). */
    val folderName: String? = null,
    /** The app no longer holds the permission for the chosen folder: it has to be chosen again. */
    val folderAccessLost: Boolean = false,
    val deviceName: String = "",
    /** When the last sync ended, 0 if there was none. */
    val lastTime: Long = 0L,
    val lastAdded: Int = 0,
    val lastRemoved: Int = 0,
    /** Why the last sync failed; empty when it worked. */
    val lastError: String = "",
    /** Automatic syncs wait for Wi-Fi. */
    val wifiOnly: Boolean = false,
    /** A second folder for the daily snapshots is set. */
    val backupEnabled: Boolean = false,
    val backupFolderName: String? = null,
    val backupFolderAccessLost: Boolean = false,
    val backupLastTime: Long = 0L,
    val backupLastError: String = "",
)

/** What checking a folder found. */
sealed interface SyncFolderCheck {
    data object Ok : SyncFolderCheck

    /** A test file could not be written. */
    data object CannotWrite : SyncFolderCheck

    /** The test file was written but is not listed in the folder. */
    data object CannotList : SyncFolderCheck

    /** The test file was written but reads back differently. */
    data object CannotReadBack : SyncFolderCheck

    /** The folder cannot be reached at all (not signed in, removed, no permission). */
    data class Unreachable(val message: String) : SyncFolderCheck
}
