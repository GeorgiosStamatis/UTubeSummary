package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.VideoInfoProvider
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.LinkPreview
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.youtubeThumbnailUrl
import io.github.utubesummary.model.youtubeVideoId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The title and thumbnail of the YouTube link in [input]; null for anything else or when thumbnails are off. */
interface GetLinkPreviewUseCase {
    suspend operator fun invoke(input: String): LinkPreview?
}

/** Used where no preview is wanted (tests, previews of the UI). */
object NoLinkPreview : GetLinkPreviewUseCase {
    override suspend fun invoke(input: String): LinkPreview? = null
}

class GetLinkPreviewUseCaseImpl @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val videoInfoProvider: VideoInfoProvider,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GetLinkPreviewUseCase {

    override suspend fun invoke(input: String): LinkPreview? = withContext(ioDispatcher) {
        val prefs = userPreferencesRepository.preferencesFlow.first()
        // With thumbnails off nothing is fetched at all: no card, no request to YouTube.
        if (!prefs.showThumbnails) return@withContext null

        // The same rules as Summarize, so the card shows the link that will really be fetched.
        val source = classifySummarySource(input, prefs.autoExtractUrl, documentName = null)
        val link = (source as? SummarySource.Video)?.url ?: return@withContext null
        val videoId = youtubeVideoId(link) ?: return@withContext null
        val thumbnail = youtubeThumbnailUrl(link) ?: return@withContext null

        val info = videoInfoProvider.videoInfo(videoId)
        LinkPreview(
            link = link,
            videoId = videoId,
            thumbnailUrl = thumbnail,
            title = info?.title,
            author = info?.author,
        )
    }
}
