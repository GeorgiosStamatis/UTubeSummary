package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.BinaryFileWriter
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/** Collects what is written to each file the user "chose". */
class FakeBinaryFileWriter : BinaryFileWriter {
    val files = linkedMapOf<String, ByteArrayOutputStream>()

    /** Makes [open] fail like a destination that cannot be written. */
    var failOpen = false

    override suspend fun open(uriString: String): OutputStream {
        if (failOpen) throw IOException("The file cannot be written.")
        return ByteArrayOutputStream().also { files[uriString] = it }
    }
}
