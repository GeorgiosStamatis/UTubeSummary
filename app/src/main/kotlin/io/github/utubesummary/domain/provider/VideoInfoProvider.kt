package io.github.utubesummary.domain.provider

/** The title and channel of a video, as the video site publishes them. */
data class VideoInfo(val title: String, val author: String?)

/** Looks up the title of a YouTube video without downloading its page or transcript. */
interface VideoInfoProvider {
    /** Null when the lookup fails (offline, private video, not embeddable); it never throws except for cancellation. */
    suspend fun videoInfo(videoId: String): VideoInfo?
}
