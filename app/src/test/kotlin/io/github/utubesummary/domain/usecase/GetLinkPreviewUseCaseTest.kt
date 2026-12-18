package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.VideoInfo
import io.github.utubesummary.domain.provider.VideoInfoProvider
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GetLinkPreviewUseCaseTest {

    private class FakeVideoInfoProvider(var info: VideoInfo? = VideoInfo("A title", "A channel")) : VideoInfoProvider {
        val asked = mutableListOf<String>()

        override suspend fun videoInfo(videoId: String): VideoInfo? {
            asked += videoId
            return info
        }
    }

    private val prefs = FakeUserPreferencesRepository()
    private val provider = FakeVideoInfoProvider()
    private val useCase = GetLinkPreviewUseCaseImpl(prefs, provider)

    @Test
    fun `a YouTube link gives its title, channel and thumbnail`() = runTest {
        val preview = useCase("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

        assertNotNull(preview)
        assertEquals("dQw4w9WgXcQ", preview!!.videoId)
        assertEquals("A title", preview.title)
        assertEquals("A channel", preview.author)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", preview.thumbnailUrl)
    }

    @Test
    fun `the thumbnail is still shown when the title cannot be found`() = runTest {
        provider.info = null

        val preview = useCase("https://youtu.be/dQw4w9WgXcQ")

        assertNotNull(preview)
        assertNull(preview!!.title)
        assertTrue(preview.thumbnailUrl.endsWith("dQw4w9WgXcQ/mqdefault.jpg"))
    }

    @Test
    fun `nothing is fetched when thumbnails are off`() = runTest {
        prefs.setShowThumbnails(false)

        assertNull(useCase("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `other links and text give no preview`() = runTest {
        assertNull(useCase("https://example.com/article"))
        assertNull(useCase("just some text"))
        assertNull(useCase("content://documents/1"))
        assertNull(useCase(""))
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `the first link in a text is used when auto extract is on`() = runTest {
        val preview = useCase("look at this https://www.youtube.com/watch?v=dQw4w9WgXcQ it is great")

        assertEquals("dQw4w9WgXcQ", preview?.videoId)

        prefs.setAutoExtractUrl(false)
        assertNull(useCase("look at this https://www.youtube.com/watch?v=dQw4w9WgXcQ it is great"))
    }
}
