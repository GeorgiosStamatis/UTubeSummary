package io.github.utubesummary.llm

import io.github.utubesummary.model.SummaryLength
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PromptsTest {

    @Test
    fun `test default prompt replaces placeholders for short length`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.SHORT,
            showLength = true,
            useContentLanguage = true,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = ""
        )

        assertFalse(prompt.contains("[Length instructions]"))
        assertFalse(prompt.contains("[Language instructions]"))
        assertTrue(prompt.contains("The summary should be about a few sentences(better within 100 words) long"))
        assertTrue(prompt.contains("Identify Content Language"))
    }

    @Test
    fun `test default prompt replaces placeholders for long length`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.LONG,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = ""
        )

        assertFalse(prompt.contains("[Length instructions]"))
        assertFalse(prompt.contains("[Language instructions]"))
        assertTrue(prompt.contains("The summary should be about several detailed paragraphs long"))
        assertTrue(prompt.contains("The summary should be written in English."))
    }

    @Test
    fun `test default prompt hides length instruction when showLength is false`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = false,
            useContentLanguage = true,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = ""
        )

        assertFalse(prompt.contains("[Length instructions]"))
        assertFalse(prompt.contains("The summary should be about"))
    }

    @Test
    fun `test default prompt hides length instruction when length is SummaryLength NONE`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.NONE,
            showLength = true,
            useContentLanguage = true,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = ""
        )

        assertFalse(prompt.contains("[Length instructions]"))
        assertFalse(prompt.contains("The summary should be about"))
    }

    @Test
    fun `test custom prompt without placeholders appends length and language instructions`() {
        val customPrompt = "Custom instructions for summarizing."
        val prompt = generateFinalPromptString(
            length = SummaryLength.SHORT,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "French",
            isAppendMode = false,
            customBasePrompt = customPrompt,
            additionalSystemPrompt = ""
        )

        assertTrue(prompt.startsWith("Custom instructions for summarizing."))
        assertTrue(prompt.contains("The summary should be written in French."))
        assertTrue(prompt.contains("The summary should be about a few sentences(better within 100 words) long"))
    }

    @Test
    fun `test append mode adds additional instructions`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = true,
            useContentLanguage = true,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = "Focus on financial statistics."
        )

        assertTrue(prompt.contains("Additional Instructions:"))
        assertTrue(prompt.contains("Focus on financial statistics."))
    }

    @Test
    fun `test default prompt contains video transcript sponsor filtering and objective style guidelines`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = true,
            useContentLanguage = true,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = ""
        )

        assertTrue(prompt.contains("Completely ignore sponsorships, self-promotions, advertisements"))
        assertTrue(prompt.contains("Jump directly into the summary without introductory meta-phrases"))
        assertTrue(prompt.contains("Maintain an objective, neutral tone"))
    }

    @Test
    fun `profile base prompt replaces the default base and interpolates tokens`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.SHORT,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = false,
            customBasePrompt = "legacy custom prompt",
            additionalSystemPrompt = "",
            profileBasePrompt = criticalAnalystPrompt,
        )

        assertTrue(prompt.contains("Critical Analysis"))
        assertFalse(prompt.contains("legacy custom prompt"))
        assertFalse(prompt.contains("[Length instructions]"))
        assertFalse(prompt.contains("[Language instructions]"))
        assertTrue(prompt.contains("The summary should be written in English."))
    }

    @Test
    fun `profile prompt gets additional instructions only in append mode`() {
        fun build(append: Boolean) = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = append,
            customBasePrompt = "",
            additionalSystemPrompt = "Use bullet points",
            profileBasePrompt = technicalAnalysisPrompt,
        )

        assertTrue(build(append = true).contains("Use bullet points"))
        assertFalse(build(append = false).contains("Use bullet points"))
    }

    @Test
    fun `null profile prompt keeps the default behavior`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = "",
            profileBasePrompt = null,
        )

        assertTrue(prompt.contains("You are an expert summarization assistant."))
    }

    @Test
    fun `a chosen language is named in the prompt instead of the content language procedure`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = true,
            useContentLanguage = false,
            appLanguage = "French",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = "",
        )

        assertTrue(prompt.contains("The summary should be written in French."))
        assertFalse(prompt.contains("Identify Content Language"))
    }

    @Test
    fun `a profile gets the additional instructions before its own prompt`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = false,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = "Use bullet points",
            profileBasePrompt = technicalAnalysisPrompt,
        )

        assertTrue(prompt.startsWith(ADDITIONAL_BEFORE_PROFILE_HEADER + "Use bullet points"))
        assertTrue(prompt.indexOf("Use bullet points") < prompt.indexOf("Technical Deep Dive"))
        assertFalse(prompt.contains("Additional Instructions:"))
    }

    @Test
    fun `the default prompt keeps the additional instructions at the end`() {
        val prompt = generateFinalPromptString(
            length = SummaryLength.MEDIUM,
            showLength = false,
            useContentLanguage = false,
            appLanguage = "English",
            isAppendMode = true,
            customBasePrompt = "",
            additionalSystemPrompt = "Use bullet points",
        )

        assertTrue(prompt.indexOf("You are an expert summarization assistant.") < prompt.indexOf("Additional Instructions:\nUse bullet points"))
        assertFalse(prompt.contains(ADDITIONAL_BEFORE_PROFILE_HEADER))
    }
}
