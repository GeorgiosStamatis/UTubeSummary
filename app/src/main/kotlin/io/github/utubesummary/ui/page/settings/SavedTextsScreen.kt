package io.github.utubesummary.ui.page.settings

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.ui.page.settings.section.GroupPosition
import io.github.utubesummary.ui.page.settings.section.SettingBadges
import io.github.utubesummary.ui.page.settings.section.SettingIconBadge
import io.github.utubesummary.ui.page.settings.section.SettingItem
import io.github.utubesummary.ui.page.settings.section.SettingsGroup
import io.github.utubesummary.vm.SavedTextsViewModel

/** Whether the text of summaries is saved for questions about History entries, how much it takes, and Clear. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedTextsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavedTextsViewModel = hiltViewModel<SavedTextsViewModel>(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearDialog by remember { mutableStateOf(false) }

    // Texts are read here, in the composable body, never inside a callback.
    val title = stringResource(R.string.saved_texts_title)
    val backLabel = stringResource(R.string.go_back)
    val clearedMessage = stringResource(R.string.saved_texts_cleared)
    val exportFailedMessage = stringResource(R.string.saved_texts_export_failed)
    val exportEmptyMessage = stringResource(R.string.saved_texts_export_empty)
    val exportDoneMessage = state.exportedCount?.let { stringResource(R.string.saved_texts_exported, it) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.onExport(uri.toString())
    }
    val usageText = if (state.usage.count == 0) {
        stringResource(R.string.saved_texts_empty)
    } else {
        stringResource(
            R.string.saved_texts_usage,
            state.usage.count,
            Formatter.formatShortFileSize(context, state.usage.bytes),
        )
    }

    LaunchedEffect(state.cleared) {
        if (state.cleared) {
            snackbarHostState.showSnackbar(clearedMessage)
            viewModel.onClearedShown()
        }
    }

    LaunchedEffect(state.exportedCount, state.exportFailed) {
        val count = state.exportedCount
        when {
            state.exportFailed -> snackbarHostState.showSnackbar(exportFailedMessage)
            count == 0 -> snackbarHostState.showSnackbar(exportEmptyMessage)
            count != null -> snackbarHostState.showSnackbar(exportDoneMessage.orEmpty())
            else -> return@LaunchedEffect
        }
        viewModel.onExportShown()
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.saved_texts_clear_title)) },
            text = { Text(stringResource(R.string.saved_texts_clear_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onClear()
                        showClearDialog = false
                    }
                ) { Text(stringResource(R.string.saved_texts_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                SettingsGroup {
                    SettingItem(
                        title = stringResource(R.string.saved_texts_keep),
                        subtitle = stringResource(R.string.saved_texts_keep_hint),
                        position = GroupPosition.SINGLE,
                        iconBadge = {
                            val (background, foreground) = SettingBadges.advancedColors()
                            SettingIconBadge(background, foreground) {
                                Icon(Icons.Rounded.Description, null, Modifier.size(20.dp))
                            }
                        },
                        trailingContent = {
                            Switch(checked = state.keep, onCheckedChange = viewModel::onKeepChanged)
                        },
                        onClick = { viewModel.onKeepChanged(!state.keep) },
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = usageText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                OutlinedButton(
                    onClick = { exportLauncher.launch("utubesummary-saved-texts.zip") },
                    enabled = state.usage.count > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.saved_texts_export)) }

                OutlinedButton(
                    onClick = { showClearDialog = true },
                    enabled = state.usage.count > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.saved_texts_clear)) }
            }
        }
    }
}
