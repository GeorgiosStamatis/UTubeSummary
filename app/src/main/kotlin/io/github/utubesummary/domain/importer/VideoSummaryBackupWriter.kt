package io.github.utubesummary.domain.importer

import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.youtubeVideoId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The text of a backup file and how many videos it holds. */
data class ExportedBackup(val json: String, val count: Int)

private val prettyJson = Json { prettyPrint = true }

/**
 * Writes the YouTube videos of [summaries] in the format [VideoSummaryBackupParser] reads, so an
 * export can be imported again. Only videos fit this format; other entries are left out. The text
 * of each video is its current (newest) summary.
 */
fun buildVideoSummaryBackup(summaries: List<HistorySummary>): ExportedBackup {
    val videos = summaries.mapNotNull { videoBackupElement(it) }
    return ExportedBackup(
        json = prettyJson.encodeToString(JsonElement.serializer(), JsonArray(videos)),
        count = videos.size,
    )
}

/** The backup entry of [summary], or null when it does not fit the format (not a YouTube video, or no text). */
fun videoBackupElement(summary: HistorySummary): JsonObject? {
    val videoId = youtubeVideoId(summary.sourceLink) ?: return null
    val text = summary.summary.trim().takeIf { it.isNotEmpty() } ?: return null
    return buildJsonObject {
        put("video_id", videoId)
        put("video_url", "https://www.youtube.com/watch?v=$videoId")
        put("video_title", summary.title)
        put("video_uploader", summary.author)
        put("update_time", summary.createdOn / 1000)
        // The importer expects the summary as a JSON string holding a list of chapters.
        put(
            "video_summary",
            buildJsonArray { add(buildJsonObject { put("Chapter", text) }) }.toString()
        )
    }
}

/**
 * Writes the same backup as [buildVideoSummaryBackup] one video at a time into [out], so the History does not
 * have to be held in memory. Call [add] for every entry and [finish] at the end.
 */
class VideoSummaryBackupWriter(private val out: Appendable) {
    private var count = 0

    init {
        out.append("[")
    }

    /** Adds [summary] if it fits the format; returns whether it did. */
    fun add(summary: HistorySummary): Boolean {
        val element = videoBackupElement(summary) ?: return false
        out.append(if (count == 0) "\n" else ",\n").append(prettyJson.encodeToString(JsonElement.serializer(), element))
        count++
        return true
    }

    /** Closes the list and returns how many videos it holds. */
    fun finish(): Int {
        out.append(if (count == 0) "]" else "\n]")
        return count
    }
}
