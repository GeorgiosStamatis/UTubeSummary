package io.github.utubesummary

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Keeps the release rule of AGENTS.md: the CHANGELOG has a section for the version that is built, it is not empty and
 * it is at most 500 characters (the release workflow publishes it as the release description), and a version heading
 * appears only once (the release-notes script takes the first match).
 */
class ChangelogRulesTest {

    private val changelog: File? = listOf(File("../CHANGELOG.md"), File("CHANGELOG.md")).firstOrNull { it.isFile }
    private val buildFile: File? =
        listOf(File("build.gradle.kts"), File("app/build.gradle.kts")).firstOrNull { it.isFile }

    private fun currentVersion(): String {
        val text = buildFile!!.readText()
        val match = Regex("""versionName\s*=\s*"([^"]+)"""").find(text)
        assertNotNull(match, "versionName not found in ${buildFile.path}")
        return match!!.groupValues[1]
    }

    /** The text of each `## [version]` section by version, in file order. */
    private fun sections(): List<Pair<String, String>> =
        Regex("""(?m)^## \[([^\]]+)]""").findAll(changelog!!.readText()).toList().let { headings ->
            headings.mapIndexed { index, heading ->
                val end = headings.getOrNull(index + 1)?.range?.first ?: changelog.readText().length
                heading.groupValues[1] to changelog.readText().substring(heading.range.last + 1, end)
            }
        }

    @Test
    fun `the version that is built has a section of at most 500 characters`() {
        assumeTrue(changelog != null && buildFile != null, "CHANGELOG.md or build.gradle.kts not found from ${File(".").absolutePath}")
        val version = currentVersion()

        val section = sections().firstOrNull { it.first.startsWith(version) }?.second
        assertNotNull(section, "CHANGELOG.md has no section [$version]: write it before the release (see AGENTS.md)")

        // The text after the heading line (the date), without the surrounding blank lines.
        val body = section!!.substringAfter('\n').trim()
        assertTrue(body.isNotEmpty(), "The CHANGELOG section [$version] is empty")
        assertTrue(body.length <= 500, "The CHANGELOG section [$version] has ${body.length} characters; the limit is 500")
    }

    @Test
    fun `every version heading appears once`() {
        assumeTrue(changelog != null, "CHANGELOG.md not found from ${File(".").absolutePath}")

        val versions = sections().map { it.first }

        assertEquals(versions.distinct(), versions, "A version heading is repeated in CHANGELOG.md")
    }
}
