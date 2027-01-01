package io.github.utubesummary

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import io.github.utubesummary.di.TestSetupEntryPoint
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.model.ProviderConfig
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Starts the real app on a device or emulator, uses it like a person would and saves screenshots. CI runs it on an
 * emulator (`.github/workflows/emulator.yml`). The model is [FakeModelServer] inside the test, and YouTube and
 * BiliBili are left out on purpose.
 *
 * It replaces the app's provider settings and adds to its History, so on a phone it uses the debug app's data.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    // "Empty": each test starts its activity itself.
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val setup = EntryPointAccessors.fromApplication(context, TestSetupEntryPoint::class.java)
    private val server = FakeModelServer()

    @Before
    fun useTheFakeModel(): Unit = runBlocking {
        val model = FakeModelServer.MODEL
        setup.providerConfigs().saveConfig(
            AIProvider.CUSTOM.name,
            ProviderConfig(baseUrl = server.url, activeModel = model, models = listOf(model)),
        )
        val preferences = setup.preferences()
        preferences.setActiveProvider(AIProvider.CUSTOM.name)
        preferences.setIsOnboarded(true)
        preferences.setTheme(THEME_FOLLOWS_PHONE)
        // Otherwise Android's permission dialog covers the app at the first summary.
        preferences.setNotificationPermissionAsked(true)
    }

    @After
    fun cleanUp() {
        setPhoneDarkMode(false)
        server.close()
    }

    @Test
    fun firstStartShowsOnboarding() {
        runBlocking { setup.preferences().setIsOnboarded(false) }

        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val skip = hasText(text(R.string.skip)) and hasClickAction()
            waitFor(skip)
            app.screenshot("01-onboarding")

            compose.onNode(skip).performClick()
            waitFor(hasSetTextAction())
            app.screenshot("02-home")
        }
    }

    /** Types a text, has it summarized by the fake model and opens the entry this adds to the History. */
    @Test
    fun summarizeTextAndFindItInHistory() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            waitFor(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput(INPUT)
            val summarize = hasContentDescription(text(R.string.summarize)) and hasClickAction()
            waitFor(summarize)
            compose.onNode(summarize).performClick()
            waitFor(hasText(FakeModelServer.TITLE))
            app.screenshot("03-summary")

            compose.onNode(hasContentDescription(text(R.string.history)) and hasClickAction()).performClick()
            // Only the History screen has its name as a text; on Home it is the label of a button.
            waitFor(hasText(text(R.string.history)))
            val entry = hasText(FakeModelServer.TITLE) and hasClickAction()
            waitFor(entry)
            app.screenshot("04-history")

            compose.onAllNodes(entry).onFirst().performClick()
            waitFor(hasText(text(R.string.history_pin)))
            app.screenshot("05-history-detail")
        }
    }

    /** Each theme choice on a light and on a dark phone: the system icons must stay readable. */
    @Test
    fun systemBarIconsFollowTheAppTheme() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            openSettings()

            listOf(false, true).forEach { phoneIsDark ->
                setPhoneDarkMode(phoneIsDark)
                // Android recreates the activity when the phone's theme changes.
                compose.waitUntil("the phone's theme reaches the app", TIMEOUT_MILLIS) {
                    var nightMode = !phoneIsDark
                    app.onActivity { nightMode = it.resources.configuration.isNightModeActive }
                    nightMode == phoneIsDark
                }
                waitFor(hasScrollToNodeAction())

                chooseTheme(R.string.darkTheme)
                app.waitForDarkSystemBarIcons(false)
                if (!phoneIsDark) app.screenshot("06-settings-dark")
                chooseTheme(R.string.lightTheme)
                app.waitForDarkSystemBarIcons(true)
                if (phoneIsDark) app.screenshot("07-settings-light-on-dark-phone")
                chooseTheme(R.string.systemTheme)
                app.waitForDarkSystemBarIcons(!phoneIsDark)
            }
        }
    }

    /** The popup that appears over another app when text is selected there and "Instant Summarize" is chosen. */
    @Test
    fun summarizeSelectedTextInThePopup() {
        val selection = Intent(context, InstantSummaryActivity::class.java)
            .setAction(Intent.ACTION_PROCESS_TEXT)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, INPUT)

        ActivityScenario.launch<InstantSummaryActivity>(selection).use { popup ->
            waitFor(hasText(FakeModelServer.BODY))
            popup.screenshot("08-instant-summary")
        }
    }

    private fun openSettings() {
        val settings = hasContentDescription(text(R.string.settings)) and hasClickAction()
        waitFor(settings)
        compose.onNode(settings).performClick()
        waitFor(hasScrollToNodeAction())
    }

    private fun chooseTheme(name: Int) {
        val row = hasText(text(R.string.theme)) and hasClickAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        compose.onNode(row).performClick()
        val option = hasText(text(name)) and isSelectable()
        waitFor(option)
        compose.onNode(option).performClick()
        compose.onNode(hasText(text(R.string.ok)) and hasClickAction()).performClick()
        compose.waitUntilDoesNotExist(option, TIMEOUT_MILLIS)
    }

    private fun setPhoneDarkMode(dark: Boolean) {
        val command = "cmd uimode night ${if (dark) "yes" else "no"}"
        // Reading the output to its end waits until the command has run.
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    /** Dark icons belong on a light theme, light icons on a dark one. Checks the status and navigation bar. */
    private fun ActivityScenario<out ComponentActivity>.waitForDarkSystemBarIcons(dark: Boolean) {
        val wanted = if (dark) "dark" else "light"
        compose.waitUntil("the system bar icons are $wanted", TIMEOUT_MILLIS) {
            var matches = false
            onActivity {
                val bars = WindowCompat.getInsetsController(it.window, it.window.decorView)
                matches = bars.isAppearanceLightStatusBars == dark && bars.isAppearanceLightNavigationBars == dark
            }
            matches
        }
    }

    private fun text(id: Int): String = context.getString(id)

    /** Settings and summaries are handled on background threads, so wait for the screen to show the result. */
    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntilAtLeastOneExists(matcher, TIMEOUT_MILLIS)
    }

    private fun ActivityScenario<out ComponentActivity>.screenshot(name: String) {
        // A screenshot of a covered app is useless, so wait until the app is in front again (or fail). The window
        // in front can be a dialog or a bottom sheet of the app, so it is compared by package.
        compose.waitUntil("the app is in front", TIMEOUT_MILLIS) {
            dismissNotRespondingDialog()
            instrumentation.uiAutomation.rootInActiveWindow?.packageName == context.packageName
        }
        compose.waitForIdle()
        // The system draws the status bar in its own process: give it a moment to stop changing.
        instrumentation.uiAutomation.waitForIdle(SYSTEM_IDLE_MILLIS, TIMEOUT_MILLIS)
        // Gradle copies this folder from the device to build/outputs/connected_android_test_additional_output/.
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
            ?: checkNotNull(context.getExternalFilesDir(null))
        folder.mkdirs()

        var statusBarHeight = 0
        onActivity {
            statusBarHeight = it.window.decorView.rootWindowInsets.getInsets(WindowInsets.Type.statusBars()).top
        }
        // The system can draw the status bar late, above all on a fresh emulator or after a theme change,
        // so retake until the clock can be read. If it never can, the app is styling the bar wrongly.
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        var screen = takeScreenshot()
        while (!isClockReadable(screen, statusBarHeight) && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(RETAKE_MILLIS)
            screen = takeScreenshot()
        }
        // Saved even when unreadable, so that a person can look at it.
        File(folder, "$name.png").outputStream().use { screen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("The status bar clock cannot be read in $name.png", isClockReadable(screen, statusBarHeight))
    }

    private fun takeScreenshot(): Bitmap =
        // A copy, because the pixels of the original cannot be read.
        instrumentation.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)

    /** Whether enough of the left third of the status bar, where the clock is, differs from its background. */
    private fun isClockReadable(screen: Bitmap, statusBarHeight: Int): Boolean {
        val width = screen.width / 3
        val pixels = IntArray(width * statusBarHeight)
        screen.getPixels(pixels, 0, width, 0, 0, width, statusBarHeight)
        val brightness = IntArray(pixels.size) {
            (Color.red(pixels[it]) * 299 + Color.green(pixels[it]) * 587 + Color.blue(pixels[it]) * 114) / 1000
        }
        val background = brightness.sorted()[brightness.size / 2]
        return brightness.count { abs(it - background) > MIN_CONTRAST } > MIN_CLOCK_PIXELS
    }

    /** A slow emulator can show "System UI isn't responding" over the app: press its "Wait" button. */
    private fun dismissNotRespondingDialog() {
        instrumentation.uiAutomation.rootInActiveWindow
            ?.findAccessibilityNodeInfosByViewId("android:id/aerr_wait")
            ?.forEach { it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
    }

    private companion object {
        const val INPUT = "Plants take in light and make sugar from water and carbon dioxide, and give off oxygen."

        /** The stored value of the "System" theme. */
        const val THEME_FOLLOWS_PHONE = 0
        const val TIMEOUT_MILLIS = 20_000L
        const val SYSTEM_IDLE_MILLIS = 500L
        const val RETAKE_MILLIS = 250L
        const val MIN_CONTRAST = 80
        const val MIN_CLOCK_PIXELS = 100
    }
}
