package io.github.utubesummary.ui.page.settings

import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.model.LOG_KEEP_DAYS_OPTIONS
import io.github.utubesummary.model.LOG_KEEP_MB_OPTIONS
import io.github.utubesummary.model.LogLevel
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.vm.LogsViewModel
import io.github.utubesummary.vm.SettingsViewModel

/**
 * Settings → Data → Logs: writes the log of the app to files in a folder the user chooses (for example a folder in
 * Downloads), for the chosen level, and keeps only the chosen number of days and megabytes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = hiltViewModel<SettingsViewModel>(),
    viewModel: LogsViewModel = hiltViewModel<LogsViewModel>(),
) {
    val settings by settingsViewModel.settingsUiState.collectAsState()
    val folder by viewModel.folder.collectAsState()
    val problem by viewModel.problem.collectAsState()
    val context = LocalContext.current

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderChosen(uri.toString())
    }

    LaunchedEffect(settings.logFolderUri) { viewModel.loadFolder(settings.logFolderUri) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val folderMissing = settings.logFolderUri.isBlank()
    val accessLost = !folderMissing && !folder.hasAccess
    val folderText = when {
        folderMissing -> stringResource(R.string.logs_folder_none)
        accessLost -> stringResource(R.string.logs_folder_access_lost)
        problem -> stringResource(R.string.logs_folder_problem)
        else -> folder.name ?: stringResource(R.string.logs_folder_unknown)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.logs_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.go_back))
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = stringResource(R.string.logs_hint), style = MaterialTheme.typography.bodyMedium)

                Card(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.logs_enable)) },
                        supportingContent = { Text(stringResource(R.string.logs_enable_description)) },
                        trailingContent = {
                            Switch(
                                checked = settings.logEnabled,
                                onCheckedChange = { on ->
                                    if (on && (folderMissing || accessLost)) {
                                        viewModel.onNeedFolder()
                                    } else {
                                        settingsViewModel.setLogEnabledValue(on)
                                    }
                                },
                            )
                        },
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.logs_folder)) },
                        supportingContent = {
                            Text(
                                text = folderText,
                                color = if (accessLost || problem) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        trailingContent = {
                            OutlinedButton(onClick = { folderLauncher.launch(null) }) {
                                Text(stringResource(R.string.logs_choose_folder))
                            }
                        },
                    )
                    Text(
                        text = stringResource(R.string.logs_folder_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.logs_level)) },
                        trailingContent = {
                            ChoiceChip(
                                selected = settings.logLevel,
                                options = LogLevel.entries,
                                label = { levelLabel(it) },
                                onSelect = settingsViewModel::setLogLevelValue,
                            )
                        },
                    )
                    if (settings.logLevel == LogLevel.DEBUG) {
                        Text(
                            text = stringResource(R.string.logs_debug_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.logs_keep_days)) },
                        trailingContent = {
                            ChoiceChip(
                                selected = settings.logKeepDays,
                                options = LOG_KEEP_DAYS_OPTIONS,
                                label = { it.toString() },
                                onSelect = settingsViewModel::setLogKeepDaysValue,
                            )
                        },
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.logs_keep_mb)) },
                        trailingContent = {
                            ChoiceChip(
                                selected = settings.logKeepMb,
                                options = LOG_KEEP_MB_OPTIONS,
                                label = { "$it MB" },
                                onSelect = settingsViewModel::setLogKeepMbValue,
                            )
                        },
                    )
                }

                OutlinedButton(
                    onClick = viewModel::onDeleteFiles,
                    enabled = !folderMissing && !accessLost,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.logs_delete)) }
            }
        }
    }
}

@Composable
private fun levelLabel(level: LogLevel): String = stringResource(
    when (level) {
        LogLevel.ERROR -> R.string.logs_level_error
        LogLevel.WARNING -> R.string.logs_level_warning
        LogLevel.INFO -> R.string.logs_level_info
        LogLevel.DEBUG -> R.string.logs_level_debug
    }
)

/** A chip that opens a menu with [options]; the selected one is marked. */
@Composable
private fun <T> ChoiceChip(
    selected: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(label(selected)) },
            trailingIcon = {
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    leadingIcon = {
                        if (option == selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
