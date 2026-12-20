package io.github.utubesummary.ui.page.settings.search

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpCenter
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.utubesummary.R
import io.github.utubesummary.ui.Nav
import io.github.utubesummary.ui.component.rememberNotificationPermissionRequest
import io.github.utubesummary.ui.page.settings.SettingsActions
import io.github.utubesummary.ui.page.settings.section.SettingBadges
import io.github.utubesummary.ui.page.settings.section.SettingIconBadge
import io.github.utubesummary.vm.SettingsUiState
import java.text.SimpleDateFormat
import java.util.Date

@Stable
class SettingsSearchState(
    initialQuery: String = "",
    val allItems: List<SearchableSetting>,
) {
    var query by mutableStateOf(initialQuery)
        private set

    val isSearching: Boolean
        get() = query.trim().isNotEmpty()

    val filteredItems: List<SearchableSetting>
        get() {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return emptyList()
            return allItems.filter { item ->
                item.title.contains(trimmed, ignoreCase = true) ||
                        (item.subtitle?.contains(trimmed, ignoreCase = true) == true) ||
                        item.group.contains(trimmed, ignoreCase = true)
            }
        }

    fun onQueryChange(newQuery: String) {
        query = newQuery
    }

    fun onClear() {
        query = ""
    }
}

@Composable
fun rememberSettingsSearchState(
    state: SettingsUiState,
    actions: SettingsActions,
    onNav: (Nav) -> Unit,
    onShowThemeDialog: () -> Unit,
    onShowAIProviderDialog: () -> Unit,
    onShowModelDialog: () -> Unit,
    onShowBiliBiliLoginSheet: () -> Unit,
    onShowClearBilibiliSessDataDialog: () -> Unit,
    onImportSummaries: () -> Unit,
    onExportHistory: () -> Unit = {},
    onExportSettings: () -> Unit = {},
    onImportSettings: () -> Unit = {},
    onSaveDebugLog: () -> Unit = {},
    onClearDebugLog: () -> Unit = {},
): SettingsSearchState {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }

    // Configuration-aware string resources
    val chooseLanguageTitle = stringResource(R.string.chooseLanguage)
    val chooseLanguageSubtitle = stringResource(R.string.chooseLanguageDescription)
    val themeTitle = stringResource(R.string.theme)
    val useDynamicColorTitle = stringResource(R.string.useDynamicColor)
    val useDynamicColorSubtitle = stringResource(R.string.useDynamicColorDescription)
    val showThumbnailsTitle = stringResource(R.string.showThumbnails)
    val showThumbnailsSubtitle = stringResource(R.string.showThumbnailsDescription)
    val backgroundNotificationsTitle = stringResource(R.string.backgroundNotifications)
    val backgroundNotificationsSubtitle = stringResource(R.string.backgroundNotificationsDescription)
    val requestNotificationPermission = rememberNotificationPermissionRequest()
    val setAIProviderTitle = stringResource(R.string.setAIProvider)
    val setModelTitle = stringResource(R.string.setModel)
    val advancedSummaryTitle = stringResource(R.string.advancedSummarySetup)
    val advancedSummarySubtitle = stringResource(R.string.advancedSummarySetupDescription)
    val importSummariesTitle = stringResource(R.string.importSummaries)
    val importSummariesSubtitle = stringResource(R.string.importSummariesDescription)
    val exportHistoryTitle = stringResource(R.string.exportHistory)
    val exportHistorySubtitle = stringResource(R.string.exportHistoryDescription)
    val exportSettingsTitle = stringResource(R.string.export_settings)
    val exportSettingsSubtitle = stringResource(R.string.export_settings_description)
    val debugLogTitle = stringResource(R.string.debugLogTitle)
    val debugLogSubtitle = stringResource(R.string.debugLogDescription)
    val debugLogSaveTitle = stringResource(R.string.debugLogSave)
    val debugLogSaveSubtitle = stringResource(R.string.debugLogSaveDescription)
    val debugLogClearTitle = stringResource(R.string.debugLogClear)
    val debugLogClearSubtitle = stringResource(R.string.debugLogClearDescription)
    val importSettingsTitle = stringResource(R.string.import_settings)
    val importSettingsSubtitle = stringResource(R.string.import_settings_description)
    val snapshotsTitle = stringResource(R.string.snapshots_title)
    val snapshotsSubtitle = stringResource(R.string.sync_snapshots_hint)
    val devicesTitle = stringResource(R.string.devices_title)
    val backupFolderTitle = stringResource(R.string.sync_backup)
    val syncTitle = stringResource(R.string.sync_title)
    val syncSubtitle = stringResource(R.string.sync_description)
    val savedTextsTitle = stringResource(R.string.saved_texts_title)
    val savedTextsSubtitle = stringResource(R.string.saved_texts_description)
    val storageTitle = stringResource(R.string.storage_title)
    val storageSubtitle = stringResource(R.string.storage_description)
    val useAutoExtractLinkTitle = stringResource(R.string.useAutoExtractLink)
    val useAutoExtractLinkSubtitle = stringResource(R.string.useAutoExtractLinkDescription)
    val tutorialTitle = stringResource(R.string.tutorial)
    val tutorialSubtitle = stringResource(R.string.tutorialDescription)
    val repoTitle = stringResource(R.string.repository)
    val repoSubtitle = stringResource(R.string.githubDescription)

    val bilibiliAccountTitle = stringResource(R.string.bilibili_account)

    // BiliBili login details
    val bilibiliSessDataValid =
        (state.bilibiliSessData.isNotBlank() && state.bilibiliSessDataExpires > System.currentTimeMillis())
    val bilibiliSubtitle = if (bilibiliSessDataValid) {
        val expiryDate = SimpleDateFormat(
            "yyyy-MM-dd",
            LocalLocale.current.platformLocale
        ).format(Date(state.bilibiliSessDataExpires))
        "Logged in, expires on $expiryDate. Long press to clear."
    } else {
        "BiliBili required login to get transcripts which used for video summary"
    }

    val themeSubtitle = when (state.theme) {
        1 -> stringResource(id = R.string.darkTheme)
        2 -> stringResource(id = R.string.lightTheme)
        else -> stringResource(id = R.string.systemTheme)
    }

    val aiProviderSubtitle = state.activeProvider?.name
        ?: stringResource(id = R.string.setAIProviderDescription)

    val modelSubtitle = state.activeModel
        ?: stringResource(id = R.string.setModelDescription)

    val allItems = remember(
        state,
        bilibiliSessDataValid,
        bilibiliSubtitle,
        bilibiliAccountTitle,
        themeSubtitle,
        aiProviderSubtitle,
        modelSubtitle,
        chooseLanguageTitle,
        chooseLanguageSubtitle,
        themeTitle,
        useDynamicColorTitle,
        useDynamicColorSubtitle,
        setAIProviderTitle,
        setModelTitle,
        advancedSummaryTitle,
        advancedSummarySubtitle,
        useAutoExtractLinkTitle,
        useAutoExtractLinkSubtitle,
        tutorialTitle,
        tutorialSubtitle,
        repoTitle,
        repoSubtitle,
        exportHistoryTitle,
        exportHistorySubtitle,
        exportSettingsTitle,
        exportSettingsSubtitle,
        importSettingsTitle,
        importSettingsSubtitle,
        snapshotsTitle,
        snapshotsSubtitle,
        devicesTitle,
        backupFolderTitle,
        debugLogTitle,
        debugLogSubtitle,
        debugLogSaveTitle,
        debugLogSaveSubtitle,
        debugLogClearTitle,
        debugLogClearSubtitle,
    ) {
        listOf(
            SearchableSetting(
                id = "language",
                title = chooseLanguageTitle,
                subtitle = chooseLanguageSubtitle,
                group = "Display & Interface",
                iconBadge = {
                    val (bg, fg) = SettingBadges.languageColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
                    val uri = Uri.fromParts("package", context.packageName, null)
                    intent.data = uri
                    context.startActivity(intent)
                }
            ),
            SearchableSetting(
                id = "theme",
                title = themeTitle,
                subtitle = themeSubtitle,
                group = "Display & Interface",
                iconBadge = {
                    val (bg, fg) = SettingBadges.themeColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.DarkMode,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onShowThemeDialog
            ),
            SearchableSetting(
                id = "dynamic_color",
                title = useDynamicColorTitle,
                subtitle = useDynamicColorSubtitle,
                group = "Display & Interface",
                iconBadge = {
                    val (bg, fg) = SettingBadges.dynamicColorColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                trailingContent = {
                    Switch(
                        checked = state.dynamicColor,
                        onCheckedChange = { actions.onDynamicColorChange(it) }
                    )
                },
                onClick = { actions.onDynamicColorChange(!state.dynamicColor) }
            ),
            SearchableSetting(
                id = "ai_provider",
                title = setAIProviderTitle,
                subtitle = aiProviderSubtitle,
                group = "AI & Models",
                iconBadge = {
                    val (bg, fg) = SettingBadges.aiColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Default.Cloud,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onShowAIProviderDialog
            ),
            SearchableSetting(
                id = "model",
                title = setModelTitle,
                subtitle = modelSubtitle,
                group = "AI & Models",
                iconBadge = {
                    val (bg, fg) = SettingBadges.modelColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onShowModelDialog
            ),
            SearchableSetting(
                id = "advanced_summary",
                title = advancedSummaryTitle,
                subtitle = advancedSummarySubtitle,
                group = "AI & Models",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ShortText,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.AdvancedSummarySetup) }
            ),
            SearchableSetting(
                id = "bilibili",
                title = bilibiliAccountTitle,
                subtitle = bilibiliSubtitle,
                group = "Services & Tools",
                iconBadge = {
                    val (bg, fg) = SettingBadges.bilibiliColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            painterResource(id = R.drawable.bilibili),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = {
                    if (!bilibiliSessDataValid) {
                        onShowBiliBiliLoginSheet()
                    }
                },
                onLongClick = {
                    if (bilibiliSessDataValid) {
                        onShowClearBilibiliSessDataDialog()
                    }
                }
            ),
            SearchableSetting(
                id = "show_thumbnails",
                title = showThumbnailsTitle,
                subtitle = showThumbnailsSubtitle,
                group = "Display",
                iconBadge = {
                    val (bg, fg) = SettingBadges.dynamicColorColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                trailingContent = {
                    Switch(
                        checked = state.showThumbnails,
                        onCheckedChange = { actions.onShowThumbnailsChange(it) }
                    )
                },
                onClick = { actions.onShowThumbnailsChange(!state.showThumbnails) }
            ),
            SearchableSetting(
                id = "background_notifications",
                title = backgroundNotificationsTitle,
                subtitle = backgroundNotificationsSubtitle,
                group = "Display",
                iconBadge = {
                    val (bg, fg) = SettingBadges.dynamicColorColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                trailingContent = {
                    Switch(
                        checked = state.backgroundNotifications,
                        onCheckedChange = {
                            actions.onBackgroundNotificationsChange(it)
                            if (it) requestNotificationPermission()
                        }
                    )
                },
                onClick = {
                    val turnOn = !state.backgroundNotifications
                    actions.onBackgroundNotificationsChange(turnOn)
                    if (turnOn) requestNotificationPermission()
                }
            ),
            SearchableSetting(
                id = "import_summaries",
                title = importSummariesTitle,
                subtitle = importSummariesSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onImportSummaries
            ),
            SearchableSetting(
                id = "export_history",
                title = exportHistoryTitle,
                subtitle = exportHistorySubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onExportHistory
            ),
            SearchableSetting(
                id = "sync_history",
                title = syncTitle,
                subtitle = syncSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Sync) }
            ),
            SearchableSetting(
                id = "export_settings",
                title = exportSettingsTitle,
                subtitle = exportSettingsSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onExportSettings
            ),
            SearchableSetting(
                id = "debug_log",
                title = debugLogTitle,
                subtitle = debugLogSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                trailingContent = {
                    Switch(checked = state.llmDebugLog, onCheckedChange = { actions.onLlmDebugLogChange(it) })
                },
                onClick = { actions.onLlmDebugLogChange(!state.llmDebugLog) }
            ),
            SearchableSetting(
                id = "debug_log_save",
                title = debugLogSaveTitle,
                subtitle = debugLogSaveSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onSaveDebugLog
            ),
            SearchableSetting(
                id = "debug_log_clear",
                title = debugLogClearTitle,
                subtitle = debugLogClearSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onClearDebugLog
            ),
            SearchableSetting(
                id = "import_settings",
                title = importSettingsTitle,
                subtitle = importSettingsSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = onImportSettings
            ),
            SearchableSetting(
                id = "snapshots",
                title = snapshotsTitle,
                subtitle = snapshotsSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Snapshots) }
            ),
            SearchableSetting(
                id = "devices",
                title = devicesTitle,
                subtitle = null,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Devices,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Devices) }
            ),
            SearchableSetting(
                id = "backup_folder",
                title = backupFolderTitle,
                subtitle = null,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Backup,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Sync) }
            ),
            SearchableSetting(
                id = "saved_texts",
                title = savedTextsTitle,
                subtitle = savedTextsSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.SavedTexts) }
            ),
            SearchableSetting(
                id = "storage",
                title = storageTitle,
                subtitle = storageSubtitle,
                group = "History data",
                iconBadge = {
                    val (bg, fg) = SettingBadges.advancedColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Storage) }
            ),
            SearchableSetting(
                id = "auto_extract_url",
                title = useAutoExtractLinkTitle,
                subtitle = useAutoExtractLinkSubtitle,
                group = "Services & Tools",
                iconBadge = {
                    val (bg, fg) = SettingBadges.linkColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                trailingContent = {
                    Switch(
                        checked = state.autoExtractUrl,
                        onCheckedChange = { actions.onAutoExtractUrlChange(it) }
                    )
                },
                onClick = { actions.onAutoExtractUrlChange(!state.autoExtractUrl) }
            ),
            SearchableSetting(
                id = "tutorial",
                title = tutorialTitle,
                subtitle = tutorialSubtitle,
                group = "Help & Community",
                iconBadge = {
                    val (bg, fg) = SettingBadges.tutorialColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            Icons.AutoMirrored.Rounded.HelpCenter,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNav(Nav.Onboarding) }
            ),
            SearchableSetting(
                id = "github",
                title = repoTitle,
                subtitle = repoSubtitle,
                group = "Help & Community",
                iconBadge = {
                    val (bg, fg) = SettingBadges.githubColors()
                    SettingIconBadge(bg, fg) {
                        Icon(
                            ImageVector.vectorResource(id = R.drawable.github),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = {
                    val url = "https://github.com/GeorgiosStamatis/UTubeSummary"
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                }
            )
        )
    }

    val searchState = remember(allItems) {
        SettingsSearchState(initialQuery = query, allItems = allItems)
    }

    return searchState
}
