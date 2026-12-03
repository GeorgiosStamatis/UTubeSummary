package io.github.utubesummary.domain.settings

import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SETTINGS_FILE_FORMAT
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsProfile
import io.github.utubesummary.model.SettingsProvider
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.modelContextKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsTransferTest {

    private val prefs = UserPreferences(
        isOnboarded = true,
        activeProvider = "OPENAI",
        providerOrder = listOf("OPENAI", "OLLAMA"),
        theme = 1,
        summaryLanguage = "de",
        customBasePrompt = "My base prompt",
        bilibiliSessData = "SECRET-SESS-DATA",
        bilibiliSessDataExpires = 99L,
        syncEnabled = true,
        syncFolderUri = "content://folder/secret",
        syncDeviceId = "device-id-123",
        syncBackupFolderUri = "content://backup/secret",
        profileEntries = listOf(ProfileEntry(id = "p1", name = "Notes", basePrompt = "Make notes", updatedAt = 5L)),
        modelContextTokens = mapOf(modelContextKey("OPENAI", "gpt-test") to 256_000),
    )

    private val configs = mapOf(
        "OPENAI" to ProviderConfig(apiKey = "sk-very-secret", baseUrl = "", activeModel = "gpt-test", models = listOf("gpt-test", "gpt-2")),
        "OLLAMA" to ProviderConfig(apiKey = "token-secret", baseUrl = "http://192.168.1.5:11434", activeModel = "llama", models = listOf("llama")),
        "GEMINI" to ProviderConfig(apiKey = "only-a-key"),
    )

    @Test
    fun `the exported text holds no secret and nothing of the sync setup`() {
        val text = SettingsFileCodec.encode(buildSettingsFile(prefs, configs, now = 1_000L))

        listOf(
            "sk-very-secret", "token-secret", "only-a-key", "SECRET-SESS-DATA", "content://folder", "content://backup",
            "device-id-123", "apiKey", "bilibili", "sync", "isOnboarded",
        ).forEach { forbidden -> assertFalse(text.contains(forbidden, ignoreCase = true), "found: $forbidden") }
    }

    @Test
    fun `the exported text holds the settings that move to another phone`() {
        val file = buildSettingsFile(prefs, configs, now = 1_000L)

        assertEquals("OPENAI", file.activeProvider)
        assertEquals(listOf("OPENAI", "OLLAMA"), file.providerOrder)
        assertEquals(setOf("OPENAI", "OLLAMA"), file.providers!!.keys)
        assertEquals("http://192.168.1.5:11434", file.providers!!.getValue("OLLAMA").baseUrl)
        assertEquals(listOf("gpt-test", "gpt-2"), file.providers!!.getValue("OPENAI").models)
        assertEquals(1, file.theme)
        assertEquals("My base prompt", file.customBasePrompt)
        assertEquals(listOf(SettingsProfile("p1", "Notes", "Make notes", false, 5L)), file.profiles)
        assertEquals(1_000L, file.exportedAt)
    }

    @Test
    fun `a file survives encoding and decoding`() {
        val file = buildSettingsFile(prefs, configs, now = 1_000L)

        val decoded = SettingsFileCodec.decode(SettingsFileCodec.encode(file))

        assertEquals(SettingsFileResult.Valid(file), decoded)
    }

    @Test
    fun `unknown keys of a later version are ignored`() {
        val text = """{"format":1,"app":"UTubeSummary","theme":2,"somethingNew":{"a":1}}"""

        val result = SettingsFileCodec.decode(text) as SettingsFileResult.Valid

        assertEquals(2, result.file.theme)
    }

    @Test
    fun `a file of a newer format is told apart from a bad file`() {
        assertEquals(
            SettingsFileResult.TooNew,
            SettingsFileCodec.decode("""{"format":${SETTINGS_FILE_FORMAT + 1},"app":"UTubeSummary"}"""),
        )
        assertEquals(SettingsFileResult.NotSettingsFile, SettingsFileCodec.decode("not json at all"))
        assertEquals(SettingsFileResult.NotSettingsFile, SettingsFileCodec.decode("""{"format":1,"app":"Other"}"""))
        assertEquals(SettingsFileResult.NotSettingsFile, SettingsFileCodec.decode("""{"format":0,"app":"UTubeSummary"}"""))
        assertEquals(SettingsFileResult.NotSettingsFile, SettingsFileCodec.decode("""[1,2,3]"""))
    }

    @Test
    fun `what the app cannot use is left out`() {
        val file = SettingsFile(
            activeProvider = "NO_SUCH_PROVIDER",
            providerOrder = listOf("OLLAMA", "NO_SUCH_PROVIDER", "OLLAMA"),
            providers = mapOf(
                "NO_SUCH_PROVIDER" to SettingsProvider(models = listOf("x")),
                "OLLAMA" to SettingsProvider(
                    baseUrl = "192.168.1.5:11434",
                    activeModel = "missing",
                    models = listOf(" llama ", "", "llama", "qwen"),
                ),
            ),
            modelContextTokens = mapOf(
                modelContextKey("OLLAMA", "llama") to 128_000,
                modelContextKey("OLLAMA", "tiny") to 10,
                modelContextKey("NO_SUCH_PROVIDER", "m") to 128_000,
                "no-separator" to 128_000,
            ),
            theme = 7,
            summaryLength = "HUGE",
            profiles = listOf(
                SettingsProfile(id = "default"),
                SettingsProfile(id = ""),
                SettingsProfile(id = "p1", name = "One"),
                SettingsProfile(id = "p1", name = "Twin"),
            ),
        )

        val clean = file.sanitized()

        assertNull(clean.activeProvider)
        assertEquals(listOf("OLLAMA"), clean.providerOrder)
        assertEquals(setOf("OLLAMA"), clean.providers!!.keys)
        val ollama = clean.providers!!.getValue("OLLAMA")
        assertEquals(listOf("llama", "qwen"), ollama.models)
        assertEquals("llama", ollama.activeModel, "an active model that is not in the list becomes the first one")
        assertEquals("http://192.168.1.5:11434", ollama.baseUrl)
        assertEquals(mapOf(modelContextKey("OLLAMA", "llama") to 128_000), clean.modelContextTokens)
        assertNull(clean.theme)
        assertNull(clean.summaryLength)
        assertEquals(listOf("p1"), clean.profiles!!.map { it.id })
    }

    @Test
    fun `the description counts what an import replaces`() {
        val file = SettingsFile(
            providers = mapOf(
                "OPENAI" to SettingsProvider(models = listOf("a", "b")),
                "OLLAMA" to SettingsProvider(models = listOf("c")),
            ),
            customBasePrompt = "x",
            profiles = listOf(SettingsProfile("p1")),
            theme = 1,
        )

        val description = file.describe()

        assertEquals(2, description.providers)
        assertEquals(3, description.models)
        assertTrue(description.hasPrompts)
        assertEquals(1, description.profiles)
        assertTrue(description.hasOptions)
        assertFalse(description.isEmpty)
    }

    @Test
    fun `a file without any setting is empty`() {
        assertTrue(SettingsFile().describe().isEmpty)
    }
}
