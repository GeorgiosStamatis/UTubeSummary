package io.github.utubesummary.data.provider

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.provider.SyncFolderAccess
import io.github.utubesummary.domain.provider.SyncFolderFile
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A folder of a cloud drive (or any storage) that the user picked with Android's file picker. It is read and
 * written through the Storage Access Framework, so it works with every cloud app that offers its files to other
 * apps (Google Drive, OneDrive, Dropbox). The address of the folder is asked from [address] at every call;
 * anything that goes wrong (no folder chosen, permission gone, cloud app signed out) is reported as an
 * [IOException].
 */
abstract class SafTreeFolder(protected val context: Context) : SyncFolder, SyncFolderAccess {

    /** The address of the folder (a tree address from the picker); empty when none is chosen. */
    protected abstract suspend fun address(): String

    private class Child(val documentId: String, val name: String, val modifiedAt: Long, val isDirectory: Boolean)

    override suspend fun list(): List<SyncFolderFile> = withContext(Dispatchers.IO) {
        guarded {
            children(treeUri()).filterNot { it.isDirectory }.map { SyncFolderFile(it.name, it.modifiedAt) }
        }
    }

    override suspend fun openRead(name: String): InputStream = withContext(Dispatchers.IO) {
        guarded {
            val tree = treeUri()
            val child = find(tree, name) ?: throw FileNotFoundException(name)
            context.contentResolver.openInputStream(documentUri(tree, child))
                ?: throw IOException("The file $name cannot be opened.")
        }
    }

    override suspend fun openWrite(name: String): OutputStream = withContext(Dispatchers.IO) {
        guarded {
            val tree = treeUri()
            val target = find(tree, name)?.let { documentUri(tree, it) }
                ?: DocumentsContract.createDocument(
                    context.contentResolver,
                    DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
                    mimeTypeOf(name),
                    name,
                )
                ?: throw IOException("The file $name cannot be created.")
            // "wt" replaces the old content instead of overwriting its first bytes.
            context.contentResolver.openOutputStream(target, "wt")
                ?: throw IOException("The file $name cannot be written.")
        }
    }

    override suspend fun delete(name: String) {
        withContext(Dispatchers.IO) {
            guarded {
                val tree = treeUri()
                find(tree, name)?.let { DocumentsContract.deleteDocument(context.contentResolver, documentUri(tree, it)) }
            }
        }
    }

    override fun grantAccess(folderUri: String) {
        context.contentResolver.takePersistableUriPermission(
            folderUri.toUri(),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    override fun hasAccess(folderUri: String): Boolean {
        val folder = folderUri.toUri()
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == folder && it.isReadPermission && it.isWritePermission
        }
    }

    override fun folderName(folderUri: String): String? = try {
        val tree = folderUri.toUri()
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(
            rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    } catch (e: RuntimeException) {
        null
    }

    private suspend fun treeUri(): Uri {
        val address = address()
        if (address.isBlank()) throw IOException("No sync folder is chosen.")
        return address.toUri()
    }

    private fun documentUri(tree: Uri, child: Child): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, child.documentId)

    /** The newest file with this name (a cloud drive may keep a duplicate "copy"). */
    private fun find(tree: Uri, name: String): Child? =
        children(tree).filter { it.name == name && !it.isDirectory }.maxByOrNull { it.modifiedAt }

    private fun children(tree: Uri): List<Child> {
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
            ?: throw IOException("The folder cannot be listed.")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        Child(
                            documentId = it.getString(0),
                            name = it.getString(1).orEmpty(),
                            modifiedAt = if (it.isNull(2)) 0L else it.getLong(2),
                            isDirectory = it.getString(3) == DocumentsContract.Document.MIME_TYPE_DIR,
                        )
                    )
                }
            }
        }
    }

    private fun mimeTypeOf(name: String): String = if (name.endsWith(".json")) "application/json" else "text/plain"

    /** Turns the many ways a cloud provider can refuse into the one the sync understands. */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw e
    } catch (e: SecurityException) {
        throw IOException("The app no longer has access to the sync folder. Choose the folder again.", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("The sync folder is not valid any more.", e)
    } catch (e: UnsupportedOperationException) {
        throw IOException("The sync folder does not support this.", e)
    }
}

/** The folder that holds the device files and the daily snapshots; its address is in the settings. */
@Singleton
class SafSyncFolder @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: UserPreferencesRepository,
) : SafTreeFolder(context) {
    override suspend fun address(): String = preferences.preferencesFlow.first().syncFolderUri
}

/** The optional second folder (another cloud) that only receives the daily snapshots. */
@Singleton
class SafBackupFolder @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: UserPreferencesRepository,
) : SafTreeFolder(context) {
    override suspend fun address(): String = preferences.preferencesFlow.first().syncBackupFolderUri
}
