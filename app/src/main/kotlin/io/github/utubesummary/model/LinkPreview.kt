package io.github.utubesummary.model

/**
 * What is shown about a YouTube link before (and after) it is summarized: the video's own title and channel (null while
 * unknown or when the lookup failed) and the address of its thumbnail, which is derived from the link.
 */
data class LinkPreview(
    val link: String,
    val videoId: String,
    val thumbnailUrl: String,
    val title: String? = null,
    val author: String? = null,
)
