package io.github.utubesummary

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps every language complete: a string that is added to `values/strings.xml` needs its translation in all other
 * languages in the same commit (AGENTS.md). Lint's MissingTranslation is switched off, so this test is the check.
 * Strings that must not be translated carry `translatable="false"` in the default file.
 */
class StringResourcesTest {

    /** The languages of the app, besides English. A new language is added here once it is complete. */
    private val languages = listOf("ar", "cs", "de", "es", "fr", "it", "ja", "pt", "tr", "uk", "zh")

    private val resDir: File? = listOf(File("src/main/res"), File("app/src/main/res")).firstOrNull { it.isDirectory }

    private val placeholder = Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXc%]""")

    private class Entry(val text: String, val translatable: Boolean)

    private fun read(file: File): Map<String, Entry> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val strings = document.getElementsByTagName("string")
        return (0 until strings.length).map { strings.item(it) as Element }.associate { element ->
            element.getAttribute("name") to Entry(
                text = element.textContent,
                translatable = element.getAttribute("translatable") != "false",
            )
        }
    }

    private fun stringsOf(language: String?): Map<String, Entry> {
        val folder = if (language == null) "values" else "values-$language"
        return read(File(resDir!!, "$folder/strings.xml"))
    }

    @Test
    fun `the languages of the app are the ones this test knows`() {
        assumeTrue(resDir != null, "res folder not found from ${File(".").absolutePath}")

        val found = resDir!!.listFiles { file -> file.isDirectory && file.name.startsWith("values-") }
            .orEmpty()
            .filter { File(it, "strings.xml").isFile }
            .map { it.name.removePrefix("values-") }
            .sorted()

        assertEquals(languages, found, "A language folder was added or removed: update `languages` in StringResourcesTest")
    }

    @Test
    fun `every language has every translatable string and no other`() {
        assumeTrue(resDir != null, "res folder not found from ${File(".").absolutePath}")
        val default = stringsOf(null)
        val expected = default.filterValues { it.translatable }.keys

        val problems = languages.flatMap { language ->
            val strings = stringsOf(language)
            val missing = expected - strings.keys
            val extra = strings.keys - default.keys
            listOfNotNull(
                missing.takeIf { it.isNotEmpty() }?.let { "$language lacks ${it.size}: ${it.sorted().take(8)}" },
                extra.takeIf { it.isNotEmpty() }?.let { "$language has strings that English lacks: ${it.sorted()}" },
            )
        }

        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `placeholders are the same as in English`() {
        assumeTrue(resDir != null, "res folder not found from ${File(".").absolutePath}")
        val default = stringsOf(null)

        val problems = languages.flatMap { language ->
            stringsOf(language).mapNotNull { (name, entry) ->
                val english = default[name] ?: return@mapNotNull null
                val expected = placeholder.findAll(english.text).map { it.value }.sorted().toList()
                val actual = placeholder.findAll(entry.text).map { it.value }.sorted().toList()
                if (expected == actual) null else "$language/$name: $actual instead of $expected"
            }
        }

        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `no string is empty and none breaks the resource build`() {
        assumeTrue(resDir != null, "res folder not found from ${File(".").absolutePath}")

        val problems = (listOf<String?>(null) + languages).flatMap { language ->
            stringsOf(language).mapNotNull { (name, entry) ->
                val text = entry.text
                val label = "${language ?: "en"}/$name"
                when {
                    text.isBlank() -> "$label is empty"
                    // A leading @ or ? is read as a resource reference.
                    (text.startsWith("@") || text.startsWith("?")) -> "$label starts with ${text.first()} (escape it with a backslash)"
                    // A plain ' must be written \' unless the whole text is in double quotes.
                    !(text.startsWith("\"") && text.endsWith("\"")) && Regex("""(?<!\\)'""").containsMatchIn(text) ->
                        "$label has an unescaped apostrophe"

                    else -> null
                }
            }
        }

        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }
}
