package io.github.utubesummary.data.provider

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.utubesummary.domain.provider.BinaryFileWriter
import java.io.FileNotFoundException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidBinaryFileWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : BinaryFileWriter {
    // "wt" truncates a file that already exists.
    override suspend fun open(uriString: String): OutputStream =
        context.contentResolver.openOutputStream(uriString.toUri(), "wt") ?: throw FileNotFoundException(uriString)
}
