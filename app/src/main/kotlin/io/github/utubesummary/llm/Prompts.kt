package io.github.utubesummary.llm

import ai.koog.prompt.Prompt
import ai.koog.prompt.dsl.prompt
import io.github.utubesummary.model.SummaryLength

val defaultSystemPromptPlaceholder = """
    You are an expert summarization assistant. Your task is to produce a clear, high-quality, and objective summary of the provided content.
    [Language instructions]
    The summary should be about [Length instructions] long, and must not exceed the length of the original content.

    Content-Specific Guidelines:
    - Articles & Web Content: Synthesize the core theme, key arguments, significant evidence or data, and primary conclusions.
    - Video Transcripts: Extract essential topics, discussions, and speaker insights. Completely ignore sponsorships, self-promotions, advertisements, channel subscribe calls-to-action, and conversational filler.
    - Documents & Reports: Highlight core findings, methodology or background, major decisions, and actionable outcomes.
    - Plain Text & Notes: Distill the primary ideas directly and cohesively.

    Style & Structure Rules:
    - Jump directly into the summary without introductory meta-phrases (e.g., avoid "This article discusses", "In this video", "The author writes").
    - Maintain an objective, neutral tone and adhere strictly to facts mentioned in the text—do not extrapolate, speculate, or introduce external knowledge.
    - Provide a well-structured narrative body, highlighting key takeaways with clear bullet points where helpful.
    - If the input text is an error message, access denial notice, or contains insufficient substance to summarize, output the issue clearly without attempting to hallucinate a summary.
""".trimIndent()


/** The tokens a profile text may contain; each is replaced where it stands, or dropped when it has nothing to say. */
const val LANGUAGE_TOKEN = "[Language instructions]"
const val LENGTH_TOKEN = "[Length instructions]"
const val ADDITIONAL_TOKEN = "[Additional instructions]"

/** The line before the user's additional instructions where a profile asks for them with [ADDITIONAL_TOKEN]. */
const val ADDITIONAL_HEADER =
    "Additional instructions from the user (apply them within the output format of this prompt; " +
        "where they conflict with that format, the format wins):\n"

/** True if a profile with this text offers the length options: only a text with [LENGTH_TOKEN] has a place for them. */
fun supportsLengthOptions(basePrompt: String): Boolean = LENGTH_TOKEN in basePrompt

/** True if the user's additional instructions can reach a profile with this text. */
fun supportsAdditionalInstructions(basePrompt: String): Boolean = ADDITIONAL_TOKEN in basePrompt

/**
 * The system prompt. The base text is the profile's, or the legacy custom base prompt, or the default prompt. Language,
 * length and additional instructions are put where the text has its tokens; a text without [LENGTH_TOKEN] gets no length
 * sentence, and without [ADDITIONAL_TOKEN] no additional instructions, because it defines its own format. The language
 * rule is the one thing that is added at the end when the text has no place for it. Only the default prompt, which is
 * built for it, takes the additional instructions at its end.
 */
fun generateFinalPromptString(
    length: SummaryLength,
    showLength: Boolean,
    useContentLanguage: Boolean,
    appLanguage: String,
    isAppendMode: Boolean,
    customBasePrompt: String,
    additionalSystemPrompt: String,
    profileBasePrompt: String? = null,
): String {
    val effectiveShowLength = showLength && length != SummaryLength.NONE
    val lengthInstruction = when (length) {
        SummaryLength.SHORT -> "a few sentences(better within 100 words)"
        SummaryLength.MEDIUM -> "two to three paragraphs"
        SummaryLength.LONG -> "several detailed paragraphs"
        SummaryLength.NONE -> ""
    }

    val languageInstruction = if (useContentLanguage) {
        """
        **Mandatory Procedure:**
        1.  **Identify Content Language:** First, determine the original language of the 'content' field in the user's request. This is the SOLE source for language identification. Ignore tool call details for this step.
        2.  **Use the identified language for summarization**.
        """.trimIndent()
    } else {
        "The summary should be written in $appLanguage."
    }

    val usesProfile = !profileBasePrompt.isNullOrBlank()
    var baseToUse = if (usesProfile) {
        profileBasePrompt!!
    } else if (!isAppendMode && customBasePrompt.isNotBlank()) {
        customBasePrompt
    } else {
        defaultSystemPromptPlaceholder
    }

    val hasLanguagePlaceholder = baseToUse.contains(LANGUAGE_TOKEN)
    val hasLengthPlaceholder = baseToUse.contains(LENGTH_TOKEN)
    val hasAdditionalPlaceholder = baseToUse.contains(ADDITIONAL_TOKEN)
    val additional = additionalSystemPrompt.takeIf { isAppendMode && it.isNotBlank() }

    if (hasLanguagePlaceholder) {
        baseToUse = baseToUse.replace(LANGUAGE_TOKEN, languageInstruction)
    }

    if (hasLengthPlaceholder) {
        baseToUse = if (effectiveShowLength) {
            baseToUse.replace(LENGTH_TOKEN, lengthInstruction)
        } else {
            baseToUse.lines()
                .filterNot { it.contains(LENGTH_TOKEN) }
                .joinToString("\n")
        }
    }

    if (hasAdditionalPlaceholder) {
        baseToUse = if (additional != null) {
            baseToUse.replace(ADDITIONAL_TOKEN, ADDITIONAL_HEADER + additional)
        } else {
            baseToUse.replace(ADDITIONAL_TOKEN, "").trimEnd()
        }
    }

    return buildString {
        append(baseToUse)

        // Only the default prompt, which is built for it, takes the extra instructions at its end.
        if (additional != null && !usesProfile && !hasAdditionalPlaceholder) {
            append("\n\nAdditional Instructions:\n")
            append(additional)
        }

        if (!hasLanguagePlaceholder) {
            append("\n\n")
            append(languageInstruction)
        }
    }
}

fun createSummarizationPrompt(
    length: SummaryLength,
    showLength: Boolean,
    useContentLanguage: Boolean,
    appLanguage: String,
    isAppendMode: Boolean = true,
    customBasePrompt: String = "",
    additionalSystemPrompt: String = "",
): Prompt {
    val finalPrompt = generateFinalPromptString(
        length,
        showLength,
        useContentLanguage,
        appLanguage,
        isAppendMode,
        customBasePrompt,
        additionalSystemPrompt
    )

    return prompt("summarizer-prompt") {
        system(finalPrompt)
    }
}