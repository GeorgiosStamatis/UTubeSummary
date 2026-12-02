package io.github.utubesummary.domain.usecase

import io.github.utubesummary.testutil.FakeDatabaseMaintenance
import io.github.utubesummary.testutil.FakeImageCacheStorage
import io.github.utubesummary.testutil.FakeSourceTextArchive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorageUseCasesTest {

    private val database = FakeDatabaseMaintenance()
    private val archive = FakeSourceTextArchive()
    private val images = FakeImageCacheStorage()

    private fun TestScope.dispatcher() = UnconfinedTestDispatcher(testScheduler)

    private fun TestScope.getUsage() =
        GetStorageUsageUseCase(database, GetSavedTextsUsageUseCase(archive, dispatcher()), images, dispatcher())

    @Test
    fun `the usage adds up the database, the saved texts and the images`() = runTest {
        database.size = 4_096L
        archive.texts["a"] = "12345"
        images.size = 10_000L

        val usage = getUsage()()

        assertEquals(4_096L, usage.databaseBytes)
        assertEquals(1, usage.savedTexts.count)
        assertEquals(5L, usage.savedTexts.bytes)
        assertEquals(10_000L, usage.imageCacheBytes)
    }

    @Test
    fun `a database that cannot be read counts as nothing`() = runTest {
        database.fail = true
        images.size = 7L

        val usage = getUsage()()

        assertEquals(0L, usage.databaseBytes)
        assertEquals(7L, usage.imageCacheBytes)
    }

    @Test
    fun `clearing the image cache empties it`() = runTest {
        images.size = 10_000L

        ClearImageCacheUseCase(images, dispatcher())()

        assertEquals(0L, images.size)
    }
}
