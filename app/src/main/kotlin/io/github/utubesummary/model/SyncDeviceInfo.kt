package io.github.utubesummary.model

/** Why the file of another device could not be shown as a device. */
enum class SyncDeviceProblem {
    /** Written by a newer version of the app. */
    NewerVersion,

    /** Not a sync file of this app, or damaged. */
    Unreadable,
}

/** Another device that uses the sync folder, as its file shows it. */
data class SyncDeviceInfo(
    val fileName: String,
    /** The name the device gave itself; null when the file cannot be read. */
    val deviceName: String?,
    /** When the device last wrote its file, 0 when unknown. */
    val writtenAt: Long = 0L,
    val entryCount: Int = 0,
    val problem: SyncDeviceProblem? = null,
)
