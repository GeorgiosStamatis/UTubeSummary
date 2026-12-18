package io.github.utubesummary.data.provider

import io.github.utubesummary.domain.provider.VideoInfo
import io.github.utubesummary.domain.provider.VideoInfoProvider
import io.github.utubesummary.util.AppLog
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

private const val TIMEOUT_MS = 8_000L
private const val MAX_CACHED = 50

/**
 * The title and channel of a video from YouTube's public oEmbed address: one small request, no API key and no page or
 * transcript download. The last answers are kept in memory, so typing in the box or opening the same entry again does
 * not ask twice.
 */
@Singleton
class YouTubeOEmbedVideoInfoProvider @Inject constructor(
    private val httpClient: HttpClient,
) : VideoInfoProvider {

    private val cache = object : LinkedHashMap<String, VideoInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VideoInfo>?) = size > MAX_CACHED
    }

    override suspend fun videoInfo(videoId: String): VideoInfo? {
        synchronized(cache) { cache[videoId] }?.let { return it }
        val info = try {
            withTimeoutOrNull(TIMEOUT_MS) { request(videoId) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.d(TAG, "Video title not available: ${error.message}")
            null
        }
        if (info != null) synchronized(cache) { cache[videoId] = info }
        return info
    }

    private suspend fun request(videoId: String): VideoInfo? {
        val response = httpClient.get("https://www.youtube.com/oembed") {
            parameter("url", "https://www.youtube.com/watch?v=$videoId")
            parameter("format", "json")
        }
        if (!response.status.isSuccess()) return null
        return parseOEmbed(response.bodyAsText())
    }

    private companion object {
        const val TAG = "VideoInfo"
    }
}

/** Reads `title` and `author_name` from an oEmbed answer; null when there is no title. */
internal fun parseOEmbed(body: String): VideoInfo? {
    val json = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    val title = json["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (title.isEmpty()) return null
    val author = json["author_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    return VideoInfo(title, author)
}
