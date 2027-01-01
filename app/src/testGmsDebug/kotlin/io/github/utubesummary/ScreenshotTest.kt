package io.github.utubesummary

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.utubesummary.domain.usecase.resolveProfiles
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.ui.component.SummaryCard
import io.github.utubesummary.ui.page.home.HomeActions
import io.github.utubesummary.ui.page.home.HomeContent
import io.github.utubesummary.ui.page.onboarding.OnboardingScreen
import io.github.utubesummary.ui.theme.UTubeSummaryTheme
import io.github.utubesummary.vm.SettingsUiState
import io.github.utubesummary.vm.SummarizationState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws screens on the computer, without a phone or emulator, and saves them as PNG files in
 * `app/build/outputs/roborazzi/`. It is for looking at a screen, not for comparing it with a stored
 * image. It is in the gms debug source set, so each image is drawn once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ScreenshotTest {

    private val settings = SettingsUiState(
        activeProvider = AIProvider.OPENAI,
        activeModel = "gpt-5-nano",
        apiKey = "not-a-key",
        profiles = resolveProfiles(UserPreferences()),
    )

    private val summary = SummaryOutput(
        title = "How plants make food",
        author = "Jane Doe",
        overview = "Leaves turn sunlight into food for the whole plant.",
        keyPoints = listOf("Light is the energy source", "Water and carbon dioxide go in", "Oxygen comes out"),
        summary = "Plants use light to turn water and carbon dioxide into sugar, and they give off oxygen.",
        tags = listOf("Biology", "Plants"),
        provider = AIProvider.OPENAI.name,
        model = "gpt-5-nano",
        length = SummaryLength.MEDIUM,
        isYoutubeLink = false,
        isBiliBiliLink = false,
    )

    /** Some screens animate forever, and a screenshot waits for the screen to stand still. */
    @Before
    fun stopAnimations() {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    @Test
    fun homeEmpty() = capture("home_empty") { Home() }

    @Test
    fun homeEmptyDark() = capture("home_empty_dark", darkTheme = true) { Home() }

    // Taller than a phone, so the whole result is in one image.
    @Test
    @Config(qualifiers = "+h1400dp")
    fun homeSummary() = capture("home_summary") {
        Home("https://example.com/plants", SummarizationState(summaryResult = summary))
    }

    @Test
    fun summaryCard() = capture("summary_card") { Card() }

    @Test
    fun summaryCardDark() = capture("summary_card_dark", darkTheme = true) { Card() }

    @Test
    fun onboarding() = capture("onboarding") {
        OnboardingScreen(onDone = {}, onDoneAndNavigate = {})
    }

    @Composable
    private fun Home(input: String = "", state: SummarizationState = SummarizationState()) {
        HomeContent(
            innerPadding = PaddingValues(0.dp),
            listState = rememberLazyListState(),
            urlOrText = input,
            documentFilename = null,
            focusRequester = remember { FocusRequester() },
            settings = settings,
            summarizationState = state,
            isPlaying = false,
            actions = noActions,
        )
    }

    @Composable
    private fun Card() {
        SummaryCard(modifier = Modifier.padding(16.dp), summary = summary, isExpandedByDefault = true, onShowSnackbar = {})
    }

    private val noActions = HomeActions(
        onSummarize = {},
        onClearInput = {},
        onUrlChange = {},
        onLengthSelect = {},
        onPasteFromClipboard = {},
        onPlaySummary = {},
        onCopySummary = {},
        onShowSnackBar = {},
        onLaunchFilePicker = {},
        onLaunchImagePicker = {},
        onLaunchCamera = {},
        onSelectProvider = {},
        onSelectModel = {},
        onShowProviderModelSheet = {},
        onDismissProviderModelSheet = {},
    )

    /** Dynamic color is off: there is no wallpaper here, and the images should look the same each run. */
    private fun capture(name: String, darkTheme: Boolean = false, content: @Composable () -> Unit) {
        captureRoboImage("build/outputs/roborazzi/testGmsDebugUnitTest/$name.png") {
            UTubeSummaryTheme(darkTheme = darkTheme, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.surface, content = content)
            }
        }
    }
}
