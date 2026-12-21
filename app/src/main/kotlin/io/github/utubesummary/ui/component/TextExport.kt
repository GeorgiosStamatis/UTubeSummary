package io.github.utubesummary.ui.component

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Text up to this many characters is shared as text; a longer one goes as a file (the system limits one share to about 1 MB). */
const val MAX_SHARE_TEXT_CHARS = 100_000

/** Text longer than this is not copied to the clipboard (the system limit for one copy is about 1 MB): it can be saved. */
const val MAX_COPY_CHARS = 500_000

private const val SHARED_DIR = "shared"

/** Opens the share sheet with [text]: as text when it is short, as a Markdown file called [fileName] when it is long. */
suspend fun shareTextOrFile(context: Context, text: String, subject: String?, fileName: String) {
    val intent = Intent(Intent.ACTION_SEND)
    if (text.length <= MAX_SHARE_TEXT_CHARS) {
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, text)
    } else {
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
            // Only the file that is being shared stays.
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, fileName).apply { writeText(text) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        intent.type = "text/markdown"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.clipData = ClipData.newRawUri(fileName, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    subject?.takeIf { it.isNotBlank() }?.let { intent.putExtra(Intent.EXTRA_SUBJECT, it) }
    context.startActivity(Intent.createChooser(intent, null))
}

/** Writes [text] to the file the user chose with the save dialog; false when that fails. */
suspend fun writeTextToUri(context: Context, uri: Uri, text: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open $uri")
        }.isSuccess
    }
