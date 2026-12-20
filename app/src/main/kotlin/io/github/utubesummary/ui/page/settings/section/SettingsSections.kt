package io.github.utubesummary.ui.page.settings.section

import androidx.compose.material.icons.rounded.FileDownload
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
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
import io.github.utubesummary.vm.SettingsUiState
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Group 1: Display & Interface Settings
 */
@Composable
fun DisplaySettingsGroup(
    state: SettingsUiState,
    actions: SettingsActions,
    onShowThemeDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val requestNotificationPermission = rememberNotificationPermissionRequest()
    val themeSubtitle = when (state.theme) {
        1 -> stringResource(id = R.string.darkTheme)
        2 -> stringResource(id = R.string.lightTheme)
        else -> stringResource(id = R.string.systemTheme)
    }

    SettingsGroup(modifier = modifier) {
        // Choose Language
        SettingItem(
            title = stringResource(id = R.string.chooseLanguage),
            subtitle = stringResource(id = R.string.chooseLanguageDescription),
            position = GroupPosition.TOP,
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
        )

        // Theme
        SettingItem(
            title = stringResource(id = R.string.theme),
            subtitle = themeSubtitle,
            position = GroupPosition.MIDDLE,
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
        )

        // Dynamic Color
        SettingItem(
            title = stringResource(id = R.string.useDynamicColor),
            subtitle = stringResource(id = R.string.useDynamicColorDescription),
            position = GroupPosition.MIDDLE,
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
        )

        // Video thumbnails in History
        SettingItem(
            title = stringResource(id = R.string.showThumbnails),
            subtitle = stringResource(id = R.string.showThumbnailsDescription),
            position = GroupPosition.MIDDLE,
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
        )

        // Notifications while a request runs in the background
        SettingItem(
            title = stringResource(id = R.string.backgroundNotifications),
            subtitle = stringResource(id = R.string.backgroundNotificationsDescription),
            position = GroupPosition.BOTTOM,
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
        )
    }
}

/**
 * Group 2: AI & Models Settings
 */
@Composable
fun AISettingsGroup(
    state: SettingsUiState,
    highlighted: Boolean,
    onShowAIProviderDialog: () -> Unit,
    onShowModelDialog: () -> Unit,
    onNav: (Nav) -> Unit,
    modifier: Modifier = Modifier,
) {
    val aiProviderSubtitle = state.activeProvider?.name
        ?: stringResource(id = R.string.setAIProviderDescription)

    val modelSubtitle = state.activeModel
        ?: stringResource(id = R.string.setModelDescription)

    SettingsGroup(modifier = modifier) {
        // AI Provider
        SettingItem(
            title = stringResource(id = R.string.setAIProvider),
            subtitle = aiProviderSubtitle,
            position = GroupPosition.TOP,
            highlighted = highlighted,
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
        )

        // LLM Model
        SettingItem(
            title = stringResource(id = R.string.setModel),
            subtitle = modelSubtitle,
            position = GroupPosition.MIDDLE,
            highlighted = highlighted,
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
        )

        // Advanced Summary Setup
        SettingItem(
            title = stringResource(id = R.string.advancedSummarySetup),
            subtitle = stringResource(id = R.string.advancedSummarySetupDescription),
            position = GroupPosition.BOTTOM,
            highlighted = highlighted,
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
        )
    }
}

/**
 * Group 3: Services & Tools Settings
 */
@Composable
fun ServicesSettingsGroup(
    state: SettingsUiState,
    actions: SettingsActions,
    highlighted: Boolean,
    onShowBiliBiliLoginSheet: () -> Unit,
    onShowClearBilibiliSessDataDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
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

    SettingsGroup(modifier = modifier) {
        // BiliBili Account
        SettingItem(
            title = stringResource(R.string.bilibili_account),
            subtitle = bilibiliSubtitle,
            position = GroupPosition.TOP,
            highlighted = highlighted,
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
            enabled = true,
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
        )

        // Auto Extract Link
        SettingItem(
            title = stringResource(id = R.string.useAutoExtractLink),
            subtitle = stringResource(id = R.string.useAutoExtractLinkDescription),
            position = GroupPosition.BOTTOM,
            highlighted = highlighted,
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
        )
    }
}

/**
 * History data: import summaries made with another app.
 */
@Composable
fun DataSettingsGroup(
    onImportSummaries: () -> Unit,
    modifier: Modifier = Modifier,
    onExportHistory: () -> Unit = {},
    onExportSettings: () -> Unit = {},
    onImportSettings: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSavedTexts: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    llmDebugLog: Boolean = false,
    onLlmDebugLogChange: (Boolean) -> Unit = {},
    onSaveDebugLog: () -> Unit = {},
    onClearDebugLog: () -> Unit = {},
) {
    SettingsGroup(modifier = modifier) {
        SettingItem(
            title = stringResource(id = R.string.importSummaries),
            subtitle = stringResource(id = R.string.importSummariesDescription),
            position = GroupPosition.TOP,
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
        )
        SettingItem(
            title = stringResource(id = R.string.exportHistory),
            subtitle = stringResource(id = R.string.exportHistoryDescription),
            position = GroupPosition.MIDDLE,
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
        )
        SettingItem(
            title = stringResource(id = R.string.export_settings),
            subtitle = stringResource(id = R.string.export_settings_description),
            position = GroupPosition.MIDDLE,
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
        )
        SettingItem(
            title = stringResource(id = R.string.import_settings),
            subtitle = stringResource(id = R.string.import_settings_description),
            position = GroupPosition.MIDDLE,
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
        )
        SettingItem(
            title = stringResource(id = R.string.sync_title),
            subtitle = stringResource(id = R.string.sync_description),
            position = GroupPosition.MIDDLE,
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
            onClick = onOpenSync
        )
        SettingItem(
            title = stringResource(id = R.string.saved_texts_title),
            subtitle = stringResource(id = R.string.saved_texts_description),
            position = GroupPosition.MIDDLE,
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
            onClick = onOpenSavedTexts
        )
        SettingItem(
            title = stringResource(id = R.string.debugLogTitle),
            subtitle = stringResource(id = R.string.debugLogDescription),
            position = GroupPosition.MIDDLE,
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
                Switch(checked = llmDebugLog, onCheckedChange = onLlmDebugLogChange)
            },
            onClick = { onLlmDebugLogChange(!llmDebugLog) }
        )
        SettingItem(
            title = stringResource(id = R.string.debugLogSave),
            subtitle = stringResource(id = R.string.debugLogSaveDescription),
            position = GroupPosition.MIDDLE,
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
        )
        SettingItem(
            title = stringResource(id = R.string.debugLogClear),
            subtitle = stringResource(id = R.string.debugLogClearDescription),
            position = GroupPosition.MIDDLE,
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
        )
        SettingItem(
            title = stringResource(id = R.string.storage_title),
            subtitle = stringResource(id = R.string.storage_description),
            position = GroupPosition.BOTTOM,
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
            onClick = onOpenStorage
        )
    }
}

/**
 * Group 4: Help & Community Settings
 */
@Composable
fun HelpSettingsGroup(
    onNav: (Nav) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    SettingsGroup(modifier = modifier) {
        // Tutorial
        SettingItem(
            title = stringResource(id = R.string.tutorial),
            subtitle = stringResource(id = R.string.tutorialDescription),
            position = GroupPosition.TOP,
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
        )

        // Open Source Code (GitHub)
        SettingItem(
            title = stringResource(id = R.string.repository),
            subtitle = stringResource(id = R.string.githubDescription),
            position = GroupPosition.BOTTOM,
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
    }
}
