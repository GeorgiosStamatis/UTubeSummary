package io.github.utubesummary.data.provider

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import io.github.utubesummary.domain.provider.DatabaseMaintenance
import io.github.utubesummary.model.isCompactionWorthIt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Compacts the History database through a second connection of its own. SQLite lets a second connection
 * work while the app's connections are idle; if the database is busy the attempt fails and is repeated at the
 * next start.
 */
class SqliteDatabaseMaintenance(
    private val databaseFile: File,
    private val driver: SQLiteDriver = AndroidSQLiteDriver(),
) : DatabaseMaintenance {

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        listOf("", "-wal").sumOf { suffix -> File(databaseFile.path + suffix).takeIf { it.isFile }?.length() ?: 0L }
    }

    override suspend fun compactIfWorthIt(): Boolean = withContext(Dispatchers.IO) {
        if (!databaseFile.isFile) return@withContext false
        try {
            val connection = driver.open(databaseFile.path)
            try {
                connection.execSQL("PRAGMA busy_timeout = $BUSY_TIMEOUT_MILLIS")
                val pageCount = connection.readLong("PRAGMA page_count")
                val freePages = connection.readLong("PRAGMA freelist_count")
                val pageSize = connection.readLong("PRAGMA page_size")
                val worthIt = isCompactionWorthIt(pageCount, freePages, pageSize)
                // The rewrite needs room for a second copy of the file.
                val hasRoom = (databaseFile.parentFile?.usableSpace ?: 0L) > databaseFile.length() * 2
                if (worthIt && hasRoom) connection.execSQL("VACUUM")
                // Gives the write-ahead log back to the file system.
                connection.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
                worthIt && hasRoom
            } finally {
                connection.close()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun SQLiteConnection.readLong(sql: String): Long {
        val statement = prepare(sql)
        try {
            return if (statement.step()) statement.getLong(0) else 0L
        } finally {
            statement.close()
        }
    }

    private companion object {
        const val BUSY_TIMEOUT_MILLIS = 5_000
    }
}
