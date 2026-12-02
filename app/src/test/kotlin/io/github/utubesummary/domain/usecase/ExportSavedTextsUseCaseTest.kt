package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.testutil.FakeBinaryFileWriter
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSourceTextArchive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ExportSavedTextsUseCaseTest {

    private val history = FakeHistoryRepository()
    private val archive = FakeSourceTextArchive()
    private val writer = FakeBinaryFileWriter()

    private fun TestScope.useCase() =
        ExportSavedTextsUseCase(history, archive, writer, UnconfinedTestDispatcher(testScheduler))

    private fun video(id: String, title: String) = HistorySummary(
        title = title,
        type = SummaryType.VIDEO,
        sourceLink = "https://www.youtube.com/watch?v=$id",
    )

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return result
    }

    @Test
    fun `each saved text becomes one readable file in the zip`() = runTest {
        val one = video("dQw4w9WgXcQ", "First: video?")
        history.items += one
        history.items += video("aaaaaaaaaaa", "No saved text")
        archive.texts[historyEntryKey(one)!!] = "the transcript"

        val result = useCase()("content://out")

        assertEquals(1, result.getOrThrow())
        val files = unzip(writer.files.getValue("content://out").toByteArray())
        assertEquals(listOf("First_ video_ [video_yt_dQw4w9WgXcQ].txt"), files.keys.toList())
        assertEquals("the transcript", files.values.single())
    }

    @Test
    fun `nothing is written when there are no saved texts`() = runTest {
        history.items += video("dQw4w9WgXcQ", "A video")

        val result = useCase()("content://out")

        assertEquals(0, result.getOrThrow())
        assertTrue(writer.files.isEmpty())
    }

    @Test
    fun `a destination that cannot be written is a failure`() = runTest {
        val one = video("dQw4w9WgXcQ", "A video")
        history.items += one
        archive.texts[historyEntryKey(one)!!] = "text"
        writer.failOpen = true

        assertTrue(useCase()("content://out").isFailure)
    }

    @Test
    fun `two entries with the same title get different file names`() {
        assertEquals("Same [a].txt", zipEntryName("Same", "a"))
        assertEquals("entry [k].txt", zipEntryName("   ", "k"))
        assertEquals("a_b_c [x_y].txt", zipEntryName("a/b:c", "x:y"))
    }
}
