package io.github.utubesummary.model

import kotlin.math.ceil

/** Characters per token for plain Latin text (English and most European languages). */
private const val ASCII_CHARS_PER_TOKEN = 4.0

/** Characters per token for other scripts (Greek, Cyrillic, Arabic, CJK...): a token covers fewer of them. */
private const val OTHER_CHARS_PER_TOKEN = 1.7

/** The smallest context window a user can enter in the model settings, and the largest. */
const val MIN_CONTEXT_TOKENS = 1_000
const val MAX_CONTEXT_TOKENS = 100_000_000

/** A rough count of the tokens of [text] (real tokenizers differ by model; the estimate is good to about a third). */
fun estimateTokens(text: String): Int {
    var ascii = 0
    for (c in text) if (c.code < 128) ascii++
    val other = text.length - ascii
    return ceil(ascii / ASCII_CHARS_PER_TOKEN + other / OTHER_CHARS_PER_TOKEN).toInt()
}

/** A text and whether it had to be cut to fit. */
data class FittedText(val text: String, val cut: Boolean)

/**
 * The beginning of [text] that is estimated to need at most [maxTokens] tokens. The cut is moved back to the
 * end of a line or a sentence when there is one in the last 2,000 characters. Nothing is cut when it fits.
 */
fun fitToTokens(text: String, maxTokens: Int): FittedText {
    if (maxTokens <= 0) return FittedText("", text.isNotEmpty())
    if (estimateTokens(text) <= maxTokens) return FittedText(text, false)

    var tokens = 0.0
    var end = text.length
    for (index in text.indices) {
        tokens += if (text[index].code < 128) 1 / ASCII_CHARS_PER_TOKEN else 1 / OTHER_CHARS_PER_TOKEN
        if (tokens > maxTokens) {
            end = index
            break
        }
    }
    val windowStart = (end - 2_000).coerceAtLeast(0)
    val boundary = text.lastIndexOf('\n', end - 1).takeIf { it >= windowStart }
        ?: text.lastIndexOf(". ", end - 1).takeIf { it >= windowStart }?.plus(1)
    return FittedText(text.substring(0, boundary ?: end).trimEnd(), true)
}

/**
 * The tokens left for the source text in a request to a model with a window of [windowTokens], after the
 * instructions, [extraTokens] (the earlier exchanges and the question) and room for the answer.
 */
fun textBudgetTokens(windowTokens: Int, extraTokens: Int): Int {
    val reserve = INSTRUCTION_TOKENS + ANSWER_RESERVE_TOKENS.coerceAtMost(windowTokens / 4)
    // A tiny window still gets a quarter of itself for the text.
    return (windowTokens - reserve - extraTokens).coerceAtLeast(windowTokens / 4)
}

private const val INSTRUCTION_TOKENS = 300
private const val ANSWER_RESERVE_TOKENS = 4_000

/**
 * Reads a context window typed by the user: `256000`, `256,000`, `256k`, `1.5M`. Returns null for anything else
 * or for a number outside [MIN_CONTEXT_TOKENS]..[MAX_CONTEXT_TOKENS].
 */
fun parseTokenCount(input: String): Int? {
    val cleaned = input.trim().lowercase().replace(Regex("[\\s,_]"), "")
    val match = Regex("""(\d+(?:\.\d+)?)([km]?)""").matchEntire(cleaned) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    val factor = when (match.groupValues[2]) {
        "k" -> 1_000.0
        "m" -> 1_000_000.0
        else -> 1.0
    }
    val value = number * factor
    if (value < MIN_CONTEXT_TOKENS || value > MAX_CONTEXT_TOKENS) return null
    return value.toInt()
}
