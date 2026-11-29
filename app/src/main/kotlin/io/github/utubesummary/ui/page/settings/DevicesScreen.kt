package io.github.utubesummary.ui.page.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.model.SyncDeviceInfo
import io.github.utubesummary.model.SyncDeviceProblem
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.ui.page.settings.section.GroupPosition
import io.github.utubesummary.ui.page.settings.section.SettingBadges
import io.github.utubesummary.ui.page.settings.section.SettingIconBadge
import io.github.utubesummary.ui.page.settings.section.SettingItem
import io.github.utubesummary.ui.page.settings.section.SettingsGroup
import io.github.utubesummary.vm.DevicesResultView
import io.github.utubesummary.vm.DevicesViewModel

/** The other devices that use the sync folder, and Forget. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DevicesViewModel = hiltViewModel<DevicesViewModel>(),
) {
    val state by viewModel.uiState.collectAsState()

    // Texts are read here, in the composable body, never inside a callback.
    val title = stringResource(R.string.devices_title)
    val backLabel = stringResource(R.string.go_back)
    val reloadLabel = stringResource(R.string.snapshots_reload)
    val forgetLabel = stringResource(R.string.devices_forget)
    val resultText = state.result?.let { devicesResultText(it) }

    state.pending?.let { pending ->
        val name = pending.deviceName ?: pending.fileName
        AlertDialog(
            onDismissRequest = viewModel::onForgetCancelled,
            title = { Text(stringResource(R.string.devices_forget_title, name)) },
            text = { Text(stringResource(R.string.devices_forget_text, pending.fileName)) },
            confirmButton = {
                TextButton(onClick = viewModel::onForgetConfirmed) { Text(forgetLabel) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onForgetCancelled) { Text(stringResource(R.string.cancel)) }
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
                actions = {
                    IconButton(onClick = viewModel::reload, enabled = !state.loading && !state.working) {
                        Icon(Icons.Rounded.Refresh, contentDescription = reloadLabel)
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
                Text(
                    text = stringResource(R.string.devices_explain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (resultText != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = resultText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                when {
                    state.loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))

                    state.error != null -> Text(
                        text = stringResource(R.string.snapshots_error, state.error.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )

                    state.devices.isEmpty() -> Text(
                        text = stringResource(R.string.devices_empty),
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    else -> SettingsGroup {
                        state.devices.forEachIndexed { index, device ->
                            SettingItem(
                                title = device.deviceName ?: device.fileName,
                                subtitle = deviceSubtitle(device),
                                position = deviceGroupPosition(index, state.devices.size),
                                enabled = !state.working,
                                iconBadge = { DeviceBadge { Icon(Icons.Rounded.Devices, null, Modifier.size(20.dp)) } },
                                trailingContent = if (state.working) null else ({ Text(forgetLabel) }),
                                onClick = { viewModel.onForgetRequested(device) },
                            )
                        }
                    }
                }

                if (state.working) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun deviceSubtitle(device: SyncDeviceInfo): String = when (device.problem) {
    SyncDeviceProblem.NewerVersion -> stringResource(R.string.devices_problem_newer)
    SyncDeviceProblem.Unreadable -> stringResource(R.string.devices_problem_unreadable)
    null -> {
        val whenText = DateUtils.getRelativeTimeSpanString(
            device.writtenAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
        ).toString()
        stringResource(R.string.devices_last, whenText, device.entryCount)
    }
}

private fun deviceGroupPosition(index: Int, size: Int): GroupPosition = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@Composable
private fun DeviceBadge(content: @Composable () -> Unit) {
    val (background, foreground) = SettingBadges.advancedColors()
    SettingIconBadge(background, foreground) { content() }
}

/** The message at the top for what the user just did. */
@Composable
private fun devicesResultText(result: DevicesResultView): String = when (result) {
    is DevicesResultView.Forgotten -> buildString {
        append(stringResource(R.string.devices_forgotten))
        result.syncFailure?.let {
            append("\n")
            append(stringResource(R.string.sync_failed, it))
        }
    }

    DevicesResultView.SyncRunning -> stringResource(R.string.snapshots_busy)
    DevicesResultView.SyncOff -> stringResource(R.string.snapshots_sync_off)
    is DevicesResultView.Failed -> stringResource(R.string.devices_forget_failed, result.message)
}
