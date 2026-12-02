package io.github.utubesummary.data.provider

import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Before the app upgrades the History database from [oldVersion], saves a copy of it as [copyFile] (one copy; an
 * older one is replaced). It only looks at the database, never changes it, and never throws: a copy that cannot
 * be made must not stop the app from starting. A database that is already newer (or does not exist) is left alone.
 */
fun copyDatabaseBeforeUpgrade(databaseFile: File, copyFile: File, oldVersion: Int) {
    if (!databaseFile.isFile) return
    try {
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            if (database.version != oldVersion) return
            copyFile.parentFile?.mkdirs()
            copyFile.delete()
            // Writes a consistent copy even when recent changes are still in the write-ahead log.
            database.execSQL("VACUUM INTO ?", arrayOf<Any>(copyFile.path))
        }
    } catch (e: Exception) {
        copyFile.delete()
    }
}
