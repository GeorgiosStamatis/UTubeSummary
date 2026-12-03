package io.github.utubesummary.ui.page.settings

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.model.SyncNotice
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.ui.page.settings.section.GroupPosition
import io.github.utubesummary.ui.page.settings.section.SettingBadges
import io.github.utubesummary.ui.page.settings.section.SettingIconBadge
import io.github.utubesummary.ui.page.settings.section.SettingItem
import io.github.utubesummary.ui.page.settings.section.SettingsGroup
import io.github.utubesummary.vm.SyncResultView
import io.github.utubesummary.vm.SyncViewModel

/** Turn History sync on or off, choose the folder, name the device, and sync by hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(
    onBack: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onOpenDevices: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SyncViewModel = hiltViewModel<SyncViewModel>(),
) {
    val state by viewModel.uiState.collectAsState()
    val settings = state.settings

    var showNameDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showTurnOffDialog by remember { mutableStateOf(false) }
    // The name typed before the folder picker opens, used when the folder comes back.
    var nameForFolder by remember { mutableStateOf("") }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderChosen(uri.toString(), nameForFolder)
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onBackupFolderChosen(uri.toString())
    }

    // Texts are read here, in the composable body, never inside a callback.
    val title = stringResource(R.string.sync_title)
    val backLabel = stringResource(R.string.go_back)
    val folderUnreadable = stringResource(R.string.sync_folder_unreadable)
    val folderAccessLost = stringResource(R.string.sync_folder_access_lost)
    val backupAccessLost = stringResource(R.string.sync_backup_access_lost)
    val neverSynced = stringResource(R.string.sync_never)
    val workingText = stringResource(R.string.sync_working_check)
    val resultText = state.result?.let { syncResultText(it) }
    val backupText = if (!settings.backupEnabled) {
        stringResource(R.string.sync_backup_not_set)
    } else {
        val folderText = settings.backupFolderName ?: folderUnreadable
        when {
            settings.backupFolderAccessLost -> backupAccessLost
            settings.backupLastError.isNotBlank() ->
                stringResource(R.string.sync_backup_failed, folderText, settings.backupLastError)

            settings.backupLastTime == 0L -> stringResource(R.string.sync_backup_never, folderText)
            else -> stringResource(
                R.string.sync_backup_last,
                folderText,
                DateUtils.getRelativeTimeSpanString(
                    settings.backupLastTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                ).toString(),
            )
        }
    }
    val lastText = if (settings.lastTime == 0L) {
        neverSynced
    } else {
        val whenText = DateUtils.getRelativeTimeSpanString(
            settings.lastTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
        ).toString()
        if (settings.lastError.isBlank()) {
            whenText + " · " + syncCountsText(settings.lastAdded, settings.lastRemoved)
        } else {
            whenText + " · " + stringResource(R.string.sync_failed, settings.lastError)
        }
    }

    if (showNameDialog) {
        DeviceNameDialog(
            titleRes = R.string.sync_name_title,
            confirmRes = R.string.sync_choose_folder,
            initialName = nameForFolder,
            onDismiss = { showNameDialog = false },
            onConfirm = { name ->
                nameForFolder = name
                showNameDialog = false
                folderLauncher.launch(null)
            },
        )
    }
    if (showRenameDialog) {
        DeviceNameDialog(
            titleRes = R.string.sync_device,
            confirmRes = R.string.ok,
            initialName = settings.deviceName,
            onDismiss = { showRenameDialog = false },
            onConfirm = { name ->
                viewModel.onRename(name)
                showRenameDialog = false
            },
        )
    }
    if (showTurnOffDialog) {
        AlertDialog(
            onDismissRequest = { showTurnOffDialog = false },
            title = { Text(stringResource(R.string.sync_turn_off_title)) },
            text = { Text(stringResource(R.string.sync_turn_off_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onTurnOff()
                        showTurnOffDialog = false
                    }
                ) { Text(stringResource(R.string.sync_turn_off)) }
            },
            dismissButton = {
                TextButton(onClick = { showTurnOffDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backLabel)
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!settings.enabled) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.sync_explain),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    Button(
                        onClick = { showNameDialog = true },
                        enabled = !state.working,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.sync_turn_on)) }
                } else {
                    SettingsGroup {
                        SettingItem(
                            title = stringResource(R.string.sync_folder),
                            subtitle = if (settings.folderAccessLost) folderAccessLost else settings.folderName ?: folderUnreadable,
                            position = GroupPosition.TOP,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp)) } },
                            onClick = {
                                nameForFolder = settings.deviceName
                                folderLauncher.launch(null)
                            },
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_device),
                            subtitle = settings.deviceName,
                            position = GroupPosition.MIDDLE,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.Edit, null, Modifier.size(20.dp)) } },
                            onClick = { showRenameDialog = true },
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_wifi_only),
                            subtitle = stringResource(R.string.sync_wifi_only_hint),
                            position = GroupPosition.MIDDLE,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.Wifi, null, Modifier.size(20.dp)) } },
                            trailingContent = {
                                Switch(checked = settings.wifiOnly, onCheckedChange = viewModel::onWifiOnlyChanged)
                            },
                            onClick = { viewModel.onWifiOnlyChanged(!settings.wifiOnly) },
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_now),
                            subtitle = if (state.working) stringResource(R.string.sync_running) else lastText,
                            position = GroupPosition.MIDDLE,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.Sync, null, Modifier.size(20.dp)) } },
                            trailingContent = if (state.working) {
                                { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                            } else {
                                null
                            },
                            onClick = viewModel::onSyncNow,
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_snapshots),
                            subtitle = stringResource(R.string.sync_snapshots_hint),
                            position = GroupPosition.MIDDLE,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.History, null, Modifier.size(20.dp)) } },
                            onClick = onOpenSnapshots,
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_backup),
                            subtitle = backupText,
                            position = GroupPosition.MIDDLE,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.CloudUpload, null, Modifier.size(20.dp)) } },
                            onClick = { backupLauncher.launch(null) },
                        )
                        SettingItem(
                            title = stringResource(R.string.sync_devices),
                            subtitle = stringResource(R.string.sync_devices_hint),
                            position = GroupPosition.BOTTOM,
                            enabled = !state.working,
                            iconBadge = { SyncBadge { Icon(Icons.Rounded.Devices, null, Modifier.size(20.dp)) } },
                            onClick = onOpenDevices,
                        )
                    }
                    Text(
                        text = stringResource(R.string.sync_automatic_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (settings.backupEnabled) {
                        TextButton(
                            onClick = viewModel::onBackupRemoved,
                            enabled = !state.working,
                        ) { Text(stringResource(R.string.sync_backup_stop)) }
                    }
                    TextButton(
                        onClick = { showTurnOffDialog = true },
                        enabled = !state.working,
                    ) { Text(stringResource(R.string.sync_turn_off)) }
                }

                if (state.working && !settings.enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(workingText, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (resultText != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(text = resultText, style = MaterialTheme.typography.bodyMedium)
                            if (state.result is SyncResultView.FolderRejected) {
                                TextButton(
                                    onClick = {
                                        nameForFolder = settings.deviceName
                                        folderLauncher.launch(null)
                                    }
                                ) { Text(stringResource(R.string.sync_choose_again)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncBadge(content: @Composable () -> Unit) {
    val (background, foreground) = SettingBadges.advancedColors()
    SettingIconBadge(background, foreground) { content() }
}

@Composable
private fun DeviceNameDialog(
    @StringRes titleRes: Int,
    @StringRes confirmRes: Int,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.sync_name_label)) },
                supportingText = { Text(stringResource(R.string.sync_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(stringResource(confirmRes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun syncCountsText(added: Int, removed: Int): String =
    if (added == 0 && removed == 0) {
        stringResource(R.string.sync_result_uptodate)
    } else {
        stringResource(R.string.sync_result_changes, added, removed)
    }

/** The message under the buttons for what the user just did. */
@Composable
private fun syncResultText(result: SyncResultView): String = when (result) {
    is SyncResultView.Synced -> buildString {
        append(syncCountsText(result.added, result.removed))
        result.notices.forEach { notice ->
            append("\n")
            append(
                when (notice) {
                    is SyncNotice.NewerVersion ->
                        notice.deviceName?.let { stringResource(R.string.sync_notice_newer, it) }
                            ?: stringResource(R.string.sync_notice_newer_unknown)

                    is SyncNotice.UnreadableFile -> stringResource(R.string.sync_notice_unreadable, notice.fileName)
                    is SyncNotice.DuplicateFile -> stringResource(R.string.sync_notice_duplicate, notice.fileName)
                    is SyncNotice.ClockAhead ->
                        stringResource(R.string.sync_notice_clock_ahead, notice.deviceName, notice.minutes)
                }
            )
        }
    }

    is SyncResultView.Failed -> stringResource(R.string.sync_failed, result.message)

    is SyncResultView.FolderRejected -> folderCheckText(result.check)
    is SyncResultView.BackupFolderRejected -> folderCheckText(result.check)
    SyncResultView.BackupSameFolder -> stringResource(R.string.sync_backup_same_folder)
}

@Composable
private fun folderCheckText(check: SyncFolderCheck): String = when (check) {
    SyncFolderCheck.Ok -> ""
    SyncFolderCheck.CannotWrite -> stringResource(R.string.sync_rejected_write)
    SyncFolderCheck.CannotList -> stringResource(R.string.sync_rejected_list)
    SyncFolderCheck.CannotReadBack -> stringResource(R.string.sync_rejected_read)
    is SyncFolderCheck.Unreachable -> stringResource(R.string.sync_rejected_unreachable) +
            check.message.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
}
