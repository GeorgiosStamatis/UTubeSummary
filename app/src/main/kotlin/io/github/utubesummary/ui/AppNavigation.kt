package io.github.utubesummary.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.utubesummary.ui.page.history.HistoryScreen
import io.github.utubesummary.ui.page.home.HomeScreen
import io.github.utubesummary.ui.page.onboarding.OnboardingScreen
import io.github.utubesummary.ui.page.settings.AdvancedSummarySetupScreen
import io.github.utubesummary.ui.page.settings.SummaryProfilesScreen
import io.github.utubesummary.ui.page.settings.SettingsScreen
import io.github.utubesummary.ui.page.settings.DevicesScreen
import io.github.utubesummary.ui.page.settings.SavedTextsScreen
import io.github.utubesummary.ui.page.settings.LogsScreen
import io.github.utubesummary.ui.page.settings.StorageScreen
import io.github.utubesummary.ui.page.settings.SnapshotsScreen
import io.github.utubesummary.ui.page.settings.SyncScreen
import io.github.utubesummary.vm.AppStartAction
import io.github.utubesummary.vm.AppViewModel
import io.github.utubesummary.vm.SettingsViewModel

private val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
private val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
private val EmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

@Composable
fun AppNavigation(
    backStack: NavBackStack<NavKey>,
    appViewModel: AppViewModel,
    settingsViewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val handleOnboardingDone: (Nav?) -> Unit = remember(backStack, appViewModel) {
        { targetRoute ->
            appViewModel.setIsOnboarded(true)
            if (backStack.contains(Nav.Home)) {
                backStack.removeLastOrNull()
                if (targetRoute != null && targetRoute != Nav.Home && backStack.lastOrNull() != targetRoute) {
                    backStack.add(targetRoute)
                }
            } else {
                backStack.clear()
                backStack.add(Nav.Home)
                if (targetRoute != null && targetRoute != Nav.Home) {
                    backStack.add(targetRoute)
                }
            }
        }
    }

    // A link or summary shared into the app must be shown on Home, wherever the user is: only the top
    // screen is composed, so Home would never read it while History or Settings is on top.
    val startAction by appViewModel.appStartAction.collectAsState()
    LaunchedEffect(startAction) {
        if (startAction.content != null || startAction.initialSummary != null) {
            val target = backStackForStartAction(backStack)
            while (backStack.size > target.size) backStack.removeLastOrNull()
        }
    }

    NavDisplay(
        modifier = modifier,
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        entryProvider = entryProvider {
            entry<Nav.Home> {
                HomeScreen(
                    modifier = Modifier,
                    onNav = { route -> backStack.add(route) },
                    appViewModel = appViewModel,
                    settingsViewModel = settingsViewModel
                )
            }

            entry<Nav.Onboarding> {
                OnboardingScreen(
                    onDone = {
                        handleOnboardingDone(null)
                    },
                    onDoneAndNavigate = { destination ->
                        handleOnboardingDone(destination)
                    }
                )
            }

            entry<Nav.Settings> { key ->
                SettingsScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onNav = { route -> backStack.add(route) },
                    highlightSection = key.highlight,
                    settingsViewModel = settingsViewModel
                )
            }

            entry<Nav.Sync> {
                SyncScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onOpenSnapshots = { backStack.add(Nav.Snapshots) },
                    onOpenDevices = { backStack.add(Nav.Devices) },
                )
            }

            entry<Nav.SavedTexts> {
                SavedTextsScreen(onBack = { backStack.removeLastOrNull() })
            }

            entry<Nav.Logs> {
                LogsScreen(onBack = { backStack.removeLastOrNull() })
            }

            entry<Nav.Storage> {
                StorageScreen(onBack = { backStack.removeLastOrNull() })
            }

            entry<Nav.Devices> {
                DevicesScreen(onBack = { backStack.removeLastOrNull() })
            }

            entry<Nav.Snapshots> {
                SnapshotsScreen(onBack = { backStack.removeLastOrNull() })
            }

            entry<Nav.History> {
                val settingsState by settingsViewModel.settingsUiState.collectAsState()
                HistoryScreen(
                    onBack = { backStack.removeLastOrNull() },
                    showThumbnails = settingsState.showThumbnails,
                    profiles = settingsState.profiles,
                    onSummarizeAgain = { source ->
                        appViewModel.onEvent(AppStartAction(content = source))
                        backStack.removeLastOrNull()
                    },
                )
            }

            entry<Nav.AdvancedSummarySetup> {
                AdvancedSummarySetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    settingsViewModel = settingsViewModel,
                    onOpenProfiles = { backStack.add(Nav.SummaryProfiles) }
                )
            }

            entry<Nav.SummaryProfiles> {
                SummaryProfilesScreen(
                    onBack = { backStack.removeLastOrNull() },
                    settingsViewModel = settingsViewModel
                )
            }
        },
        transitionSpec = {
            slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(400, easing = EmphasizedDecelerateEasing)
            ) togetherWith slideOutHorizontally(
                targetOffsetX = { -it / 3 },
                animationSpec = tween(300, easing = EmphasizedAccelerateEasing)
            )
        },
        popTransitionSpec = {
            slideInHorizontally(
                initialOffsetX = { -it / 3 },
                animationSpec = tween(400, easing = EmphasizedDecelerateEasing)
            ) togetherWith slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(300, easing = EmphasizedAccelerateEasing)
            )
        },
        predictivePopTransitionSpec = {
            slideInHorizontally(
                initialOffsetX = { -it / 3 },
                animationSpec = tween(400, easing = EmphasizedEasing)
            ) togetherWith slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(350, easing = EmphasizedEasing)
            )
        }
    )
}