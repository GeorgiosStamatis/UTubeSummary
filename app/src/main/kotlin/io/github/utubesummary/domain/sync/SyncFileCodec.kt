package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SYNC_FILE_APP
import io.github.utubesummary.model.SYNC_FORMAT_VERSION
import io.github.utubesummary.model.SyncFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** What reading a sync file gave. */
sealed interface SyncFileReadResult {
    data class Ok(val file: SyncFile) : SyncFileReadResult

    /** Written by a newer version of the app: not read, so an old app never merges what it does not understand. */
    data class TooNew(val version: Int, val deviceName: String?) : SyncFileReadResult

    /** Not a sync file of this app, or damaged. */
    data object Invalid : SyncFileReadResult
}

/** Reads and writes the sync file as readable JSON. */
object SyncFileCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: SyncFile): String = json.encodeToString(SyncFile.serializer(), file)

    fun decode(text: String): SyncFileReadResult {
        val root: JsonObject = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return SyncFileReadResult.Invalid
        if ((root["app"] as? JsonPrimitive)?.contentOrNull != SYNC_FILE_APP) return SyncFileReadResult.Invalid
        val version = (root["format"] as? JsonPrimitive)?.intOrNull ?: return SyncFileReadResult.Invalid
        if (version > SYNC_FORMAT_VERSION) {
            return SyncFileReadResult.TooNew(version, (root["deviceName"] as? JsonPrimitive)?.contentOrNull)
        }
        val file = runCatching { json.decodeFromString(SyncFile.serializer(), text) }.getOrNull()
            ?: return SyncFileReadResult.Invalid
        return SyncFileReadResult.Ok(file)
    }
}
