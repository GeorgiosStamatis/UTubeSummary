package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.FileTooLargeException
import io.github.utubesummary.domain.provider.TextFileReader
import io.github.utubesummary.domain.provider.TextFileWriter
import io.github.utubesummary.domain.settings.SettingsFileCodec
import io.github.utubesummary.domain.settings.SettingsFileResult
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsProfile
import io.github.utubesummary.model.SettingsProvider
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.modelContextKey
import io.github.utubesummary.testutil.FakeProviderConfigRepository
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class SettingsFileUseCasesTest {

    private val prefs = FakeUserPreferencesRepository()
    private val configs = FakeProviderConfigRepository()
    private val clock = object : Clock {
        override fun nowMillis(): Long = 50_000L
    }

    private class MemoryFile(var text: String = "", var fail: Boolean = false, var tooLarge: Boolean = false) :
        TextFileReader, TextFileWriter {
        override suspend fun readText(uriString: String, maxBytes: Long): String {
            if (tooLarge) throw FileTooLargeException(maxBytes)
            if (fail) throw IOException("unreadable")
            return text
        }

        override suspend fun writeText(uriString: String, text: String) {
            if (fail) throw IOException("cannot write")
            this.text = text
        }
    }

    private fun export(file: MemoryFile) = ExportSettingsUseCaseImpl(prefs, configs, file, clock)
    private fun read(file: MemoryFile) = ReadSettingsFileUseCaseImpl(file)
    private fun apply() = ApplySettingsImportUseCaseImpl(prefs, configs, clock)

    @Test
    fun `export writes a file without keys that can be read again`() = runTest {
        prefs.prefs.value = UserPreferences(activeProvider = "OPENAI", theme = 2)
        configs.configs.value = mapOf(
            "OPENAI" to ProviderConfig(apiKey = "sk-secret", activeModel = "gpt", models = listOf("gpt")),
        )
        val file = MemoryFile()

        export(file)("content://out").getOrThrow()

        assertFalse(file.text.contains("sk-secret"))
        val result = read(file)("content://out") as SettingsReadResult.Ready
        assertEquals(2, result.file.theme)
        assertEquals(1, result.description.providers)
    }

    @Test
    fun `a failing write is reported`() = runTest {
        val file = MemoryFile(fail = true)

        assertTrue(export(file)("content://out").isFailure)
    }

    @Test
    fun `reading tells why a file cannot be used`() = runTest {
        assertEquals(
            SettingsReadResult.Failed(SettingsReadFailure.TOO_LARGE),
            read(MemoryFile(tooLarge = true))("u"),
        )
        assertEquals(
            SettingsReadResult.Failed(SettingsReadFailure.UNREADABLE),
            read(MemoryFile(fail = true))("u"),
        )
        assertEquals(
            SettingsReadResult.Failed(SettingsReadFailure.NOT_A_SETTINGS_FILE),
            read(MemoryFile("hello"))("u"),
        )
        assertEquals(
            SettingsReadResult.Failed(SettingsReadFailure.TOO_NEW),
            read(MemoryFile("""{"format":99,"app":"UTubeSummary"}"""))("u"),
        )
        assertEquals(
            SettingsReadResult.Failed(SettingsReadFailure.EMPTY),
            read(MemoryFile("""{"format":1,"app":"UTubeSummary"}"""))("u"),
        )
    }

    @Test
    fun `reading changes nothing`() = runTest {
        prefs.prefs.value = UserPreferences(theme = 0)
        val text = SettingsFileCodec.encode(SettingsFile(theme = 2))

        read(MemoryFile(text))("u")

        assertEquals(0, prefs.prefs.value.theme)
    }

    @Test
    fun `an import replaces what the file holds and keeps the rest`() = runTest {
        prefs.prefs.value = UserPreferences(theme = 0, dynamicColor = true, summaryLanguage = "fr")

        apply()(SettingsFile(theme = 2, customBasePrompt = "New prompt", keepSourceText = false)).getOrThrow()

        val now = prefs.prefs.value
        assertEquals(2, now.theme)
        assertEquals("New prompt", now.customBasePrompt)
        assertFalse(now.keepSourceText)
        assertTrue(now.dynamicColor, "a setting that is not in the file stays")
        assertEquals("fr", now.summaryLanguage)
    }

    @Test
    fun `an import never touches the API key of this phone`() = runTest {
        configs.configs.value = mapOf(
            "OPENAI" to ProviderConfig(apiKey = "sk-mine", baseUrl = "", activeModel = "old", models = listOf("old")),
        )
        val file = SettingsFile(
            providers = mapOf(
                "OPENAI" to SettingsProvider(activeModel = "gpt-new", models = listOf("gpt-new", "gpt-2")),
                "OLLAMA" to SettingsProvider(baseUrl = "192.168.1.5:11434", activeModel = "llama", models = listOf("llama")),
            ),
        )

        val outcome = apply()(file).getOrThrow()

        val openai = configs.configs.value.getValue("OPENAI")
        assertEquals("sk-mine", openai.apiKey)
        assertEquals(listOf("gpt-new", "gpt-2"), openai.models)
        assertEquals("gpt-new", openai.activeModel)
        val ollama = configs.configs.value.getValue("OLLAMA")
        assertEquals("", ollama.apiKey, "a provider that is new here has no key")
        assertEquals("http://192.168.1.5:11434", ollama.baseUrl)
        assertEquals(1, outcome.providersWithoutKey)
    }

    @Test
    fun `context windows and the active provider are set`() = runTest {
        apply()(
            SettingsFile(
                activeProvider = "OLLAMA",
                providerOrder = listOf("OLLAMA", "OPENAI"),
                providers = mapOf("OLLAMA" to SettingsProvider(models = listOf("llama"))),
                modelContextTokens = mapOf(modelContextKey("OLLAMA", "llama") to 256_000),
            ),
        ).getOrThrow()

        val now = prefs.prefs.value
        assertEquals("OLLAMA", now.activeProvider)
        assertEquals(listOf("OLLAMA", "OPENAI"), now.providerOrder)
        assertEquals(mapOf(modelContextKey("OLLAMA", "llama") to 256_000), now.modelContextTokens)
    }

    @Test
    fun `profiles are merged and the newer edit wins`() = runTest {
        prefs.prefs.value = UserPreferences(
            profileEntries = listOf(
                ProfileEntry("newer-here", "Here", "local text", updatedAt = 40_000L),
                ProfileEntry("older-here", "Old", "old local", updatedAt = 10_000L),
            ),
        )
        val file = SettingsFile(
            profiles = listOf(
                SettingsProfile("newer-here", "File", "file text", updatedAt = 20_000L),
                SettingsProfile("older-here", "File", "file text", updatedAt = 30_000L),
                SettingsProfile("only-in-file", "New", "x", updatedAt = 5_000L),
            ),
        )

        apply()(file).getOrThrow()

        val profiles = prefs.prefs.value.profileEntries.associateBy { it.id }
        assertEquals("local text", profiles.getValue("newer-here").basePrompt)
        assertEquals("file text", profiles.getValue("older-here").basePrompt)
        assertEquals("x", profiles.getValue("only-in-file").basePrompt)
    }

    @Test
    fun `a profile deleted here after the edit in the file stays deleted`() = runTest {
        prefs.prefs.value = UserPreferences(
            profileDeletions = listOf(ProfileDeletion("gone", deletedAt = 45_000L)),
        )

        apply()(SettingsFile(profiles = listOf(SettingsProfile("gone", "Gone", "x", updatedAt = 20_000L)))).getOrThrow()

        assertTrue(prefs.prefs.value.profileEntries.none { it.id == "gone" })
    }

    @Test
    fun `a selected profile is set only when it exists here`() = runTest {
        apply()(
            SettingsFile(
                profiles = listOf(SettingsProfile("p1", "One", "x", updatedAt = 5_000L)),
                selectedProfileId = "p1",
            ),
        ).getOrThrow()
        assertEquals("p1", prefs.prefs.value.selectedProfileId)

        apply()(SettingsFile(selectedProfileId = "nobody-has-this")).getOrThrow()
        assertEquals("p1", prefs.prefs.value.selectedProfileId)
    }

    @Test
    fun `a failing store is reported`() = runTest {
        configs.failSave = true

        val result = apply()(SettingsFile(providers = mapOf("OPENAI" to SettingsProvider(models = listOf("gpt")))))

        assertTrue(result.isFailure)
    }

    @Test
    fun `an exported file can be imported on an empty phone`() = runTest {
        prefs.prefs.value = UserPreferences(
            activeProvider = "OPENAI",
            theme = 1,
            profileEntries = listOf(ProfileEntry("p1", "One", "text", updatedAt = 7L)),
            modelContextTokens = mapOf(modelContextKey("OPENAI", "gpt") to 500_000),
        )
        configs.configs.value = mapOf(
            "OPENAI" to ProviderConfig(apiKey = "sk-secret", activeModel = "gpt", models = listOf("gpt", "gpt-2")),
        )
        val file = MemoryFile()
        export(file)("u").getOrThrow()

        prefs.prefs.value = UserPreferences()
        configs.configs.value = emptyMap()
        val ready = read(file)("u") as SettingsReadResult.Ready
        apply()(ready.file).getOrThrow()

        val now = prefs.prefs.value
        assertEquals("OPENAI", now.activeProvider)
        assertEquals(1, now.theme)
        assertEquals(listOf("p1"), now.profileEntries.map { it.id })
        assertEquals(500_000, now.modelContextTokens.getValue(modelContextKey("OPENAI", "gpt")))
        assertEquals(listOf("gpt", "gpt-2"), configs.configs.value.getValue("OPENAI").models)
        assertEquals("", configs.configs.value.getValue("OPENAI").apiKey)
        assertTrue(SettingsFileCodec.decode(file.text) is SettingsFileResult.Valid)
    }
}
