package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SYNC_FILE_APP
import io.github.utubesummary.model.SYNC_FORMAT_VERSION
import io.github.utubesummary.model.SyncDeletion
import io.github.utubesummary.model.SyncEntry
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncFooter
import io.github.utubesummary.model.SyncHeader
import io.github.utubesummary.model.SyncProfile
import io.github.utubesummary.model.SyncProfileDeletion
import io.github.utubesummary.model.SyncQuestion
import io.github.utubesummary.model.SyncQuestionDeletion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.BufferedReader
import java.io.StringReader
import java.security.MessageDigest

/** What reading a sync file gave. */
sealed interface SyncFileReadResult {
    data class Ok(val file: SyncFile) : SyncFileReadResult

    /** Written by a newer version of the app: not read, so an old app never merges what it does not understand. */
    data class TooNew(val version: Int, val deviceName: String?) : SyncFileReadResult

    /** Not a sync file of this app, damaged, or cut off (no matching last line). */
    data object Invalid : SyncFileReadResult
}

private const val KEY_HEADER = "header"
private const val KEY_ENTRY = "entry"
private const val KEY_DELETION = "deletion"
private const val KEY_PROFILE = "profile"
private const val KEY_PROFILE_DELETION = "profileDeletion"
private const val KEY_QUESTION = "question"
private const val KEY_QUESTION_DELETION = "questionDeletion"
private const val KEY_END = "end"

private val lineJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Writes a sync file of format 2 one line at a time: a header line, then one line per entry, deletion, profile,
 * profile deletion, question and question deletion, then a footer line with the counts and a digest of the lines in between. Nothing is held in
 * memory but the current line, so the History can be written page by page. The digest also covers the device id and
 * name (not the time), so [finish] tells whether the content differs from what was written before.
 */
class SyncFileWriter(private val out: Appendable, header: SyncHeader) {
    private val digest = MessageDigest.getInstance("SHA-256")
    private var entries = 0
    private var deletions = 0
    private var profiles = 0
    private var profileDeletions = 0
    private var questions = 0
    private var questionDeletions = 0

    init {
        digest.update("${header.deviceId}\n${header.deviceName}\n".toByteArray(Charsets.UTF_8))
        writeRaw(buildJsonObject { put(KEY_HEADER, lineJson.encodeToJsonElement(SyncHeader.serializer(), header)) }.toString())
    }

    fun entry(entry: SyncEntry) {
        entries++
        writeBody(KEY_ENTRY, lineJson.encodeToJsonElement(SyncEntry.serializer(), entry))
    }

    fun deletion(deletion: SyncDeletion) {
        deletions++
        writeBody(KEY_DELETION, lineJson.encodeToJsonElement(SyncDeletion.serializer(), deletion))
    }

    fun profile(profile: SyncProfile) {
        profiles++
        writeBody(KEY_PROFILE, lineJson.encodeToJsonElement(SyncProfile.serializer(), profile))
    }

    fun profileDeletion(deletion: SyncProfileDeletion) {
        profileDeletions++
        writeBody(KEY_PROFILE_DELETION, lineJson.encodeToJsonElement(SyncProfileDeletion.serializer(), deletion))
    }

    fun question(question: SyncQuestion) {
        questions++
        writeBody(KEY_QUESTION, lineJson.encodeToJsonElement(SyncQuestion.serializer(), question))
    }

    fun questionDeletion(deletion: SyncQuestionDeletion) {
        questionDeletions++
        writeBody(KEY_QUESTION_DELETION, lineJson.encodeToJsonElement(SyncQuestionDeletion.serializer(), deletion))
    }

    /** Writes the last line and returns what it says. */
    fun finish(): SyncFooter {
        val footer = SyncFooter(
            entries = entries,
            deletions = deletions,
            profiles = profiles,
            profileDeletions = profileDeletions,
            questions = questions,
            questionDeletions = questionDeletions,
            digest = digest.digest().toHex(),
        )
        writeRaw(buildJsonObject { put(KEY_END, lineJson.encodeToJsonElement(SyncFooter.serializer(), footer)) }.toString())
        return footer
    }

    private fun writeBody(key: String, element: JsonElement) {
        val line = buildJsonObject { put(key, element) }.toString()
        digest.update(line.toByteArray(Charsets.UTF_8))
        digest.update(NEWLINE_BYTE)
        writeRaw(line)
    }

    private fun writeRaw(line: String) {
        out.append(line).append('\n')
    }

    private companion object {
        const val NEWLINE_BYTE = '\n'.code.toByte()
    }
}

/** An [Appendable] that keeps nothing: used to find out what a file would say without writing it. */
object DiscardingAppendable : Appendable {
    override fun append(csq: CharSequence?): Appendable = this

    override fun append(csq: CharSequence?, start: Int, end: Int): Appendable = this

    override fun append(c: Char): Appendable = this
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

/** Reads and writes the sync file as readable text: JSON Lines (format 2), and still format 1, one JSON object. */
object SyncFileCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** The whole file as text (format 2). Big Histories are written line by line with [SyncFileWriter] instead. */
    fun encode(file: SyncFile): String {
        val text = StringBuilder()
        val writer = SyncFileWriter(text, SyncHeader(file.app, SYNC_FORMAT_VERSION, file.deviceId, file.deviceName, file.writtenAt))
        file.entries.forEach(writer::entry)
        file.deletions.forEach(writer::deletion)
        file.profiles.forEach(writer::profile)
        file.profileDeletions.forEach(writer::profileDeletion)
        file.questions.forEach(writer::question)
        file.questionDeletions.forEach(writer::questionDeletion)
        writer.finish()
        return text.toString()
    }

    fun decode(text: String): SyncFileReadResult = decode(BufferedReader(StringReader(text)))

    /** Reads a file of either format; the reader is not closed. */
    fun decode(reader: BufferedReader): SyncFileReadResult {
        val first = reader.readLine() ?: return SyncFileReadResult.Invalid
        val firstObject = parseObject(first)
        if (firstObject != null && firstObject.containsKey(KEY_HEADER)) return decodeLines(firstObject, reader)
        // Format 1: one pretty-printed JSON object, of which the first line is only its opening brace.
        return decodeFormat1(first + "\n" + reader.readText())
    }

    /**
     * What the last line of a file of format 2 says, or null for a file without one (also format 1). Used to
     * find out whether a file already holds what would be written, without parsing every entry.
     */
    fun readFooter(reader: BufferedReader): SyncFooter? {
        var last: String? = null
        reader.forEachLine { if (it.isNotBlank()) last = it }
        val end = last?.let { parseObject(it) }?.get(KEY_END) ?: return null
        return runCatching { lineJson.decodeFromJsonElement(SyncFooter.serializer(), end) }.getOrNull()
    }

    private fun decodeLines(headerLine: JsonObject, reader: BufferedReader): SyncFileReadResult {
        val header = runCatching {
            lineJson.decodeFromJsonElement(SyncHeader.serializer(), headerLine.getValue(KEY_HEADER))
        }.getOrNull() ?: return SyncFileReadResult.Invalid
        if (header.app != SYNC_FILE_APP) return SyncFileReadResult.Invalid
        if (header.format > SYNC_FORMAT_VERSION) return SyncFileReadResult.TooNew(header.format, header.deviceName)

        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("${header.deviceId}\n${header.deviceName}\n".toByteArray(Charsets.UTF_8))
        val entries = mutableListOf<SyncEntry>()
        val deletions = mutableListOf<SyncDeletion>()
        val profiles = mutableListOf<SyncProfile>()
        val profileDeletions = mutableListOf<SyncProfileDeletion>()
        val questions = mutableListOf<SyncQuestion>()
        val questionDeletions = mutableListOf<SyncQuestionDeletion>()
        var footer: SyncFooter? = null
        var line = reader.readLine()
        while (line != null) {
            if (line.isNotBlank()) {
                // Nothing may follow the last line.
                if (footer != null) return SyncFileReadResult.Invalid
                val obj = parseObject(line) ?: return SyncFileReadResult.Invalid
                val end = obj[KEY_END]
                if (end != null) {
                    footer = runCatching { lineJson.decodeFromJsonElement(SyncFooter.serializer(), end) }.getOrNull()
                        ?: return SyncFileReadResult.Invalid
                } else {
                    digest.update(line.toByteArray(Charsets.UTF_8))
                    digest.update('\n'.code.toByte())
                    val read = runCatching {
                        obj[KEY_ENTRY]?.let { entries += lineJson.decodeFromJsonElement(SyncEntry.serializer(), it) }
                        obj[KEY_DELETION]?.let { deletions += lineJson.decodeFromJsonElement(SyncDeletion.serializer(), it) }
                        obj[KEY_PROFILE]?.let { profiles += lineJson.decodeFromJsonElement(SyncProfile.serializer(), it) }
                        obj[KEY_PROFILE_DELETION]?.let {
                            profileDeletions += lineJson.decodeFromJsonElement(SyncProfileDeletion.serializer(), it)
                        }
                        obj[KEY_QUESTION]?.let { questions += lineJson.decodeFromJsonElement(SyncQuestion.serializer(), it) }
                        obj[KEY_QUESTION_DELETION]?.let {
                            questionDeletions += lineJson.decodeFromJsonElement(SyncQuestionDeletion.serializer(), it)
                        }
                    }
                    // A line of a kind this version does not know is skipped (but still part of the digest).
                    if (read.isFailure) return SyncFileReadResult.Invalid
                }
            }
            line = reader.readLine()
        }

        val end = footer ?: return SyncFileReadResult.Invalid
        val complete = end.entries == entries.size && end.deletions == deletions.size &&
            end.profiles == profiles.size && end.profileDeletions == profileDeletions.size &&
            end.questions == questions.size && end.questionDeletions == questionDeletions.size &&
            (end.digest.isEmpty() || end.digest == digest.digest().toHex())
        if (!complete) return SyncFileReadResult.Invalid
        return SyncFileReadResult.Ok(
            SyncFile(
                format = header.format,
                app = header.app,
                deviceId = header.deviceId,
                deviceName = header.deviceName,
                writtenAt = header.writtenAt,
                entries = entries,
                deletions = deletions,
                profiles = profiles,
                profileDeletions = profileDeletions,
                questions = questions,
                questionDeletions = questionDeletions,
            )
        )
    }

    private fun decodeFormat1(text: String): SyncFileReadResult {
        val root: JsonObject = parseObject(text) ?: return SyncFileReadResult.Invalid
        if ((root["app"] as? JsonPrimitive)?.contentOrNull != SYNC_FILE_APP) return SyncFileReadResult.Invalid
        val version = (root["format"] as? JsonPrimitive)?.intOrNull ?: return SyncFileReadResult.Invalid
        if (version > SYNC_FORMAT_VERSION) {
            return SyncFileReadResult.TooNew(version, (root["deviceName"] as? JsonPrimitive)?.contentOrNull)
        }
        val file = runCatching { json.decodeFromString(SyncFile.serializer(), text) }.getOrNull()
            ?: return SyncFileReadResult.Invalid
        return SyncFileReadResult.Ok(file)
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
}
