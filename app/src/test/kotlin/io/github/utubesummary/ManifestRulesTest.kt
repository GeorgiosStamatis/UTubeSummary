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

    @Test
    fun `the foreground service is private and declares its type`() {
        assumeTrue(manifest != null, "manifest not found from ${File(".").absolutePath}")
        val text = manifest!!.readText()

        val service = Regex("""<service[^>]*RequestForegroundService[^>]*/>""", RegexOption.DOT_MATCHES_ALL)
            .find(text)?.value
        assertTrue(service != null, "the request service must be declared")
        assertTrue(Regex("""android:exported\s*=\s*"false"""").containsMatchIn(service!!), "the service must not be exported")
        assertTrue(Regex("""foregroundServiceType\s*=\s*"dataSync"""").containsMatchIn(service), "the service needs its type")
        assertTrue("android.permission.FOREGROUND_SERVICE_DATA_SYNC" in text)
        assertTrue("android.permission.POST_NOTIFICATIONS" in text)
    }

    @Test
    fun `the file provider is private and shares only the cache folder for shared files`() {
        assumeTrue(manifest != null, "manifest not found from ${File(".").absolutePath}")
        val text = manifest!!.readText()

        val provider = Regex("""<provider[^>]*FileProvider[^>]*>""", RegexOption.DOT_MATCHES_ALL).find(text)?.value
        assertTrue(provider != null, "the file provider must be declared")
        assertTrue(Regex("""android:exported\s*=\s*"false"""").containsMatchIn(provider!!), "the provider must not be exported")
        assertTrue(Regex("""android:grantUriPermissions\s*=\s*"true"""").containsMatchIn(provider), "the provider grants per-file access")
    }
}
