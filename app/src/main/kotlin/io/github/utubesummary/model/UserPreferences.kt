package io.github.utubesummary.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Stored as ProtoBuf. Every field has a fixed [ProtoNumber]: without it numbers follow the
 * declaration order, so inserting or removing a field in the middle would make existing files
 * decode into the wrong fields. NEVER renumber a field; new fields go at the end with the next
 * number.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UserPreferences(
    // state
    @ProtoNumber(1) val isOnboarded: Boolean = false,
    // settings
    @ProtoNumber(2) val useOriginalLanguage: Boolean = true,
    @ProtoNumber(3) val dynamicColor: Boolean = true,
    @ProtoNumber(4) val theme: Int = 0,
    @ProtoNumber(5) val activeProvider: String? = null,
    @ProtoNumber(6) val showLength: Boolean = true,
    @ProtoNumber(7) val summaryLength: String = SummaryLength.MEDIUM.name,
    @ProtoNumber(8) val autoExtractUrl: Boolean = true,
    @ProtoNumber(9) val bilibiliSessData: String = "",
    @ProtoNumber(10) val bilibiliSessDataExpires: Long = 0L,
    @ProtoNumber(11) val isAppendMode: Boolean = true,
    @ProtoNumber(12) val customBasePrompt: String = "",
    @ProtoNumber(13) val additionalSystemPrompt: String = "",
    @ProtoNumber(14) val providerOrder: List<String> = emptyList(),
    @ProtoNumber(15) val showThumbnails: Boolean = true,
    @ProtoNumber(16) val profileEntries: List<ProfileEntry> = emptyList(),
    @ProtoNumber(17) val selectedProfileId: String = DEFAULT_PROFILE_ID,
    // "" = never chosen (falls back to useOriginalLanguage), see SummaryLanguage.kt
    @ProtoNumber(18) val summaryLanguage: String = "",
    // History sync between devices (see SyncHistoryUseCase). Off until the user turns it on.
    @ProtoNumber(19) val syncEnabled: Boolean = false,
    /** The folder chosen with the file picker (a content address); never logged. */
    @ProtoNumber(20) val syncFolderUri: String = "",
    /** Random id of this device; names its file in the folder. Created when sync is first turned on. */
    @ProtoNumber(21) val syncDeviceId: String = "",
    @ProtoNumber(22) val syncDeviceName: String = "",
    /** When the last sync ended (milliseconds since 1970), 0 if none. */
    @ProtoNumber(23) val syncLastTime: Long = 0L,
    @ProtoNumber(24) val syncLastAdded: Int = 0,
    @ProtoNumber(25) val syncLastRemoved: Int = 0,
    /** Why the last sync failed; empty when it worked. */
    @ProtoNumber(26) val syncLastError: String = "",
    /** Automatic syncs wait for an unmetered network (Wi-Fi); "Sync now" never waits. */
    @ProtoNumber(27) val syncWifiOnly: Boolean = false,
    /** Profiles deleted (or reset) on this device, remembered so the deletion reaches the other devices. */
    @ProtoNumber(28) val profileDeletions: List<ProfileDeletion> = emptyList(),
    /** The optional second folder that receives the daily snapshots; empty when there is none. */
    @ProtoNumber(29) val syncBackupFolderUri: String = "",
    /** When the last backup into that folder ended, 0 if none. */
    @ProtoNumber(30) val syncBackupLastTime: Long = 0L,
    /** Why the last backup failed; empty when it worked. */
    @ProtoNumber(31) val syncBackupLastError: String = "",
    /** Save the extracted text of summaries on the device, so questions can be asked about History entries later. */
    @ProtoNumber(32) val keepSourceText: Boolean = true,
    /** The History was joined (one entry per video) and cut to the newest summary of each entry, once. */
    @ProtoNumber(33) val historyLatestOnly: Boolean = false,
    /**
     * The context window (in tokens) the user entered for a model, keyed by [modelContextKey]. A model without an
     * entry uses the window the app knows for it, or none (nothing is cut before a question).
     */
    @ProtoNumber(34) val modelContextTokens: Map<String, Int> = emptyMap(),
    /** Syncs that failed one after the other; a successful sync sets it back to 0 (see [withSyncStatus]). */
    @ProtoNumber(35) val syncFailures: Int = 0,
    /** When the last sync succeeded; 0 when none did since sync was turned on. */
    @ProtoNumber(36) val syncLastSuccessTime: Long = 0L,
    /** The user dismissed the "sync is not working" card; the next failed sync shows it again. */
    @ProtoNumber(37) val syncNoticeDismissed: Boolean = false,
    /** Notifications while a request runs in the background, and when it ends while the app is not in front. */
    @ProtoNumber(38) val backgroundNotifications: Boolean = true,
    /** The app already asked once for the notification permission (at the first Summarize press). */
    @ProtoNumber(39) val notificationPermissionAsked: Boolean = false,
    /** Retired in 0.10.0 (the model requests are now logged at the Debug level); kept so old files still decode. */
    @ProtoNumber(40) val llmDebugLog: Boolean = false,
    /** Write the log files (Settings → Data → Logs); off by default. */
    @ProtoNumber(41) val logEnabled: Boolean = false,
    /** A [LogLevel] name: what the log files record. */
    @ProtoNumber(42) val logLevel: String = LogLevel.WARNING.name,
    /** The folder chosen with the folder picker (a content address); empty when none. Never logged. */
    @ProtoNumber(43) val logFolderUri: String = "",
    /** Log files older than this many days are deleted. */
    @ProtoNumber(44) val logKeepDays: Int = 7,
    /** The log files together stay below this many megabytes; the oldest are deleted first. */
    @ProtoNumber(45) val logKeepMb: Int = 10,
)

/** The key of a model in [UserPreferences.modelContextTokens]. */
fun modelContextKey(provider: String, model: String): String = "$provider|$model"

/** A user-created profile, or a user-edited override of a built-in profile with the same [id]. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ProfileEntry(
    @ProtoNumber(1) val id: String,
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val basePrompt: String = "",
    @ProtoNumber(4) val structuredOutput: Boolean = false,
    /** When the profile was last saved (milliseconds since 1970), 0 for old entries; the newest edit wins when devices sync. */
    @ProtoNumber(5) val updatedAt: Long = 0L,
)

/** A profile that was deleted (or a built-in one that was reset) at [deletedAt]; an edit made later brings it back. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ProfileDeletion(
    @ProtoNumber(1) val id: String,
    @ProtoNumber(2) val deletedAt: Long,
)
