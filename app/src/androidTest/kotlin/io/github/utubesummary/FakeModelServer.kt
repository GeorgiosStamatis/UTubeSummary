package io.github.utubesummary

import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * A model server inside the test, at an address only this device can reach. It answers every request like an
 * OpenAI-compatible server and always with the same summary, so the tests need no API key and no network.
 */
class FakeModelServer : Closeable {

    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))

    /** The address to enter as the "Custom Provider" URL. */
    val url = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                // Closing the server ends accept() with an exception.
                val client = runCatching { server.accept() }.getOrNull() ?: continue
                thread(isDaemon = true) { client.use(::answer) }
            }
        }
    }

    override fun close() = server.close()

    private fun answer(client: Socket) {
        val input = client.getInputStream().buffered()
        var length = 0
        var chunked = false
        while (true) {
            val line = input.readLine()
            if (line.isEmpty()) break
            val value = line.substringAfter(':').trim()
            if (line.startsWith("Content-Length:", ignoreCase = true)) length = value.toInt()
            if (line.startsWith("Transfer-Encoding:", ignoreCase = true)) chunked = value.equals("chunked", ignoreCase = true)
        }
        // The request has to be read to its end, or closing the connection can cut off the answer.
        input.skipBody(length, chunked)

        val body = reply().toByteArray()
        val head = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        client.getOutputStream().apply {
            write(head.toByteArray())
            write(body)
            flush()
        }
    }

    private fun InputStream.readLine(): String {
        val line = StringBuilder()
        while (true) {
            val byte = read()
            if (byte == -1 || byte == '\n'.code) break
            if (byte != '\r'.code) line.append(byte.toChar())
        }
        return line.toString()
    }

    private fun InputStream.skipBody(length: Int, chunked: Boolean) {
        if (!chunked) {
            readNBytes(length)
            return
        }
        while (true) {
            val size = readLine().substringBefore(';').trim().toInt(16)
            readNBytes(size)
            readLine()
            if (size == 0) break
        }
    }

    private fun reply(): String {
        val summary = JSONObject()
            .put("title", TITLE)
            .put("author", "Jane Doe")
            .put("overview", "Leaves turn sunlight into food for the whole plant.")
            .put("keyPoints", JSONArray(listOf("Light is the energy source", "Water and carbon dioxide go in", "Oxygen comes out")))
            .put("bodySummary", BODY)
            .put("tags", JSONArray(listOf("Biology", "Plants")))
            .put("detectedLanguage", "en")
        val message = JSONObject().put("role", "assistant").put("content", summary.toString())
        return JSONObject()
            .put("id", "chatcmpl-test")
            .put("object", "chat.completion")
            .put("created", 1_800_000_000)
            .put("model", MODEL)
            .put("choices", JSONArray().put(JSONObject().put("index", 0).put("message", message).put("finish_reason", "stop")))
            .put("usage", JSONObject().put("prompt_tokens", 100).put("completion_tokens", 80).put("total_tokens", 180))
            .toString()
    }

    companion object {
        const val MODEL = "test-model"
        const val TITLE = "How plants make food"
        const val BODY = "Plants use light to turn water and carbon dioxide into sugar, and they give off oxygen."
    }
}
