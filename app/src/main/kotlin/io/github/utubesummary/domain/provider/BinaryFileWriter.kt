package io.github.utubesummary.domain.provider

import java.io.OutputStream

/** Opens the file the user chose as the destination, for writing bytes. The caller closes the stream. */
interface BinaryFileWriter {
    suspend fun open(uriString: String): OutputStream
}
