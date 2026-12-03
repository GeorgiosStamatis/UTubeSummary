package io.github.utubesummary.ui.page.settings.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.model.SettingsImportDescription
import io.github.utubesummary.vm.SettingsFileFailure
import io.github.utubesummary.vm.SettingsFileState

/** The steps of importing a settings file: reading, the confirmation of what is replaced, and the outcome. */
@Composable
fun ImportSettingsDialog(
    state: SettingsFileState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (state is SettingsFileState.Idle) return
    val busy = state is SettingsFileState.Reading || state is SettingsFileState.Applying

    AlertDialog(
        // Can't be dismissed while the file is read or applied.
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.import_settings)) },
        text = {
            when (state) {
                SettingsFileState.Idle -> Unit
                SettingsFileState.Reading, SettingsFileState.Applying -> Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.import_settings_reading))
                }

                is SettingsFileState.Confirm -> ConfirmText(state.description)

                is SettingsFileState.Done -> Text(
                    text = if (state.providersWithoutKey > 0) {
                        stringResource(R.string.import_settings_done_keys, state.providersWithoutKey)
                    } else {
                        stringResource(R.string.import_settings_done)
                    },
                    modifier = Modifier.padding(top = 4.dp)
                )

                is SettingsFileState.Failed -> Text(
                    text = stringResource(state.reason.messageRes()),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        confirmButton = {
            when (state) {
                is SettingsFileState.Confirm ->
                    TextButton(onClick = onConfirm) { Text(stringResource(R.string.import_settings_do)) }

                is SettingsFileState.Done, is SettingsFileState.Failed ->
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }

                else -> Unit
            }
        },
        dismissButton = {
            if (state is SettingsFileState.Confirm) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun ConfirmText(description: SettingsImportDescription) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.import_settings_confirm_intro))
        if (description.providers > 0) {
            Text(stringResource(R.string.import_settings_item_providers, description.providers, description.models))
        }
        if (description.hasPrompts) Text(stringResource(R.string.import_settings_item_prompts))
        if (description.profiles > 0) Text(stringResource(R.string.import_settings_item_profiles, description.profiles))
        if (description.hasOptions) Text(stringResource(R.string.import_settings_item_options))
        Text(stringResource(R.string.import_settings_confirm_outro))
    }
}

private fun SettingsFileFailure.messageRes(): Int = when (this) {
    SettingsFileFailure.NOT_A_SETTINGS_FILE -> R.string.import_settings_not_file
    SettingsFileFailure.TOO_NEW -> R.string.import_settings_too_new
    SettingsFileFailure.TOO_LARGE -> R.string.import_settings_too_large
    SettingsFileFailure.EMPTY -> R.string.import_settings_empty
    SettingsFileFailure.UNREADABLE -> R.string.import_settings_unreadable
    SettingsFileFailure.APPLY_FAILED -> R.string.import_settings_apply_failed
}
