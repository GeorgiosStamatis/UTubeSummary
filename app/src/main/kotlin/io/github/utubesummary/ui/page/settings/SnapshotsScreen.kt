package io.github.utubesummary.ui.page.settings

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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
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
import io.github.utubesummary.model.SnapshotInfo
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.ui.page.settings.section.GroupPosition
import io.github.utubesummary.ui.page.settings.section.SettingBadges
import io.github.utubesummary.ui.page.settings.section.SettingIconBadge
import io.github.utubesummary.ui.page.settings.section.SettingItem
import io.github.utubesummary.ui.page.settings.section.SettingsGroup
import io.github.utubesummary.vm.SnapshotsResultView
import io.github.utubesummary.vm.SnapshotsViewModel
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The dated copies of the History in the sync folder, and Restore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapshotsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SnapshotsViewModel = hiltViewModel<SnapshotsViewModel>(),
) {
    val state by viewModel.uiState.collectAsState()

    // Texts are read here, in the composable body, never inside a callback.
    val title = stringResource(R.string.snapshots_title)
    val backLabel = stringResource(R.string.go_back)
    val reloadLabel = stringResource(R.string.snapshots_reload)
    val beforeRestore = stringResource(R.string.snapshots_before_restore)
    val beforeRestoreHint = stringResource(R.string.snapshots_before_restore_hint)
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    val resultText = state.result?.let { snapshotsResultText(it) }

    state.pending?.let { pending ->
        val dateText = snapshotTitle(pending.info, dateFormat, beforeRestore)
        AlertDialog(
            onDismissRequest = viewModel::onRestoreCancelled,
            title = { Text(stringResource(R.string.snapshots_restore_title)) },
            text = {
                Text(stringResource(R.string.snapshots_restore_text, dateText, pending.entryCount, pending.deviceName))
            },
            confirmButton = {
                TextButton(onClick = viewModel::onRestoreConfirmed) { Text(stringResource(R.string.snapshots_restore)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onRestoreCancelled) { Text(stringResource(R.string.cancel)) }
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
                    text = stringResource(R.string.snapshots_explain),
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
                    state.loading -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }

                    else -> {
                        SnapshotSection(
                            title = if (state.backupEnabled) stringResource(R.string.snapshots_main_section) else null,
                            snapshots = state.snapshots,
                            error = state.error,
                            working = state.working,
                            dateFormat = dateFormat,
                            beforeRestore = beforeRestore,
                            beforeRestoreHint = beforeRestoreHint,
                            onChosen = viewModel::onSnapshotChosen,
                        )
                        if (state.backupEnabled) {
                            SnapshotSection(
                                title = stringResource(R.string.snapshots_backup_section),
                                snapshots = state.backupSnapshots,
                                error = state.backupError,
                                working = state.working,
                                dateFormat = dateFormat,
                                beforeRestore = beforeRestore,
                                beforeRestoreHint = beforeRestoreHint,
                                onChosen = viewModel::onSnapshotChosen,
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

/** One list of snapshots (the sync folder's or the backup folder's) with its own error and empty text. */
@Composable
private fun SnapshotSection(
    title: String?,
    snapshots: List<SnapshotInfo>,
    error: String?,
    working: Boolean,
    dateFormat: DateTimeFormatter,
    beforeRestore: String,
    beforeRestoreHint: String,
    onChosen: (SnapshotInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
        }
        when {
            error != null -> Text(
                text = stringResource(R.string.snapshots_error, error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )

            snapshots.isEmpty() -> Text(
                text = stringResource(R.string.snapshots_empty),
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> SettingsGroup {
                snapshots.forEachIndexed { index, snapshot ->
                    SettingItem(
                        title = snapshotTitle(snapshot, dateFormat, beforeRestore),
                        subtitle = if (snapshot.isBeforeRestore) beforeRestoreHint else null,
                        position = groupPositionOf(index, snapshots.size),
                        enabled = !working,
                        iconBadge = {
                            SnapshotBadge {
                                Icon(
                                    if (snapshot.isBeforeRestore) Icons.Rounded.Restore else Icons.Rounded.History,
                                    null,
                                    Modifier.size(20.dp),
                                )
                            }
                        },
                        trailingContent = if (working) null else ({ Text(stringResource(R.string.snapshots_restore)) }),
                        onClick = { onChosen(snapshot) },
                    )
                }
            }
        }
    }
}

/** The day of a daily snapshot, or "Before a restore" with the time of the restore (the old single copy has none). */
private fun snapshotTitle(snapshot: SnapshotInfo, format: DateTimeFormatter, beforeRestore: String): String {
    snapshot.date?.let { return it.format(format) }
    val restoredAt = snapshot.restoredAt ?: return beforeRestore
    val timeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    return beforeRestore + " · " + timeFormat.format(restoredAt.atZone(ZoneId.systemDefault()))
}

private fun groupPositionOf(index: Int, size: Int): GroupPosition = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@Composable
private fun SnapshotBadge(content: @Composable () -> Unit) {
    val (background, foreground) = SettingBadges.advancedColors()
    SettingIconBadge(background, foreground) { content() }
}

/** The message at the top for what the user just did. */
@Composable
private fun snapshotsResultText(result: SnapshotsResultView): String = when (result) {
    is SnapshotsResultView.Restored -> buildString {
        append(stringResource(R.string.snapshots_restored, result.entries))
        result.syncFailure?.let {
            append("\n")
            append(stringResource(R.string.sync_failed, it))
        }
    }

    is SnapshotsResultView.RestoreFailed -> stringResource(R.string.snapshots_restore_failed, result.message)
    SnapshotsResultView.SyncRunning -> stringResource(R.string.snapshots_busy)
    SnapshotsResultView.SyncOff -> stringResource(R.string.snapshots_sync_off)
    SnapshotsResultView.TooNew -> stringResource(R.string.snapshots_too_new)
    SnapshotsResultView.Invalid -> stringResource(R.string.snapshots_invalid)
    is SnapshotsResultView.ReadFailed -> stringResource(R.string.snapshots_error, result.message)
}
