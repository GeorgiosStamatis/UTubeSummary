package io.github.utubesummary

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Keeps the decision that the app opts out of Android's backup and phone-to-phone transfer: a restored backup
 * would bring back the sync device id (two installs would overwrite each other's sync file), the sync folder
 * without its permission, and API keys that cannot be read (see docs/back_log.md items 6 to 9).
 */
class ManifestRulesTest {

    private val manifest: File? = listOf(
        File("src/main/AndroidManifest.xml"),
        File("app/src/main/AndroidManifest.xml"),
    ).firstOrNull { it.isFile }

    @Test
    fun `the app does not take part in Android's backup`() {
        assumeTrue(manifest != null, "manifest not found from ${File(".").absolutePath}")

        assertTrue(
            Regex("""android:allowBackup\s*=\s*"false"""").containsMatchIn(manifest!!.readText()),
            "AndroidManifest.xml must set android:allowBackup=\"false\" (see docs/back_log.md items 6 and 7)",
        )
    }
}
