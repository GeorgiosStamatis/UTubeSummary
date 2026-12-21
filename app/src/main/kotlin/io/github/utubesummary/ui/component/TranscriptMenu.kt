package io.github.utubesummary.ui.component

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.exception.resolveUserErrorMessage
import io.github.utubesummary.model.Transcript
import io.github.utubesummary.model.toMarkdown
import kotlinx.coroutines.launch

/**
 * The "Transcript" chip below a summary: a menu to copy, share or save the text the summary was made from, as a
 * Markdown document. The text is loaded only when an action is chosen ([loader]); a failure is shown as a message.
 */
@Composable
fun TranscriptMenu(
    loader: suspend () -> Result<Transcript>,
    fallbackTitle: String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val copied = stringResource(R.string.transcript_copied)
    val tooLarge = stringResource(R.string.export_too_large_to_copy)
    val saved = stringResource(R.string.markdown_saved)
    val saveFailed = stringResource(R.string.markdown_save_failed)

    /** Loads the transcript, then runs [action] with its Markdown text; a failure becomes a message. */
    fun withTranscript(action: suspend (Transcript, String) -> Unit) {
        scope.launch {
            loading = true
            loader()
                .onSuccess { transcript -> action(transcript, transcript.toMarkdown()) }
                .onFailure { error ->
                    onShowMessage(error.resolveUserErrorMessage(stringResolver = { context.getString(it) }))
                }
            loading = false
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) {
            withTranscript { _, markdown ->
                onShowMessage(if (writeTextToUri(context, uri, markdown)) saved else saveFailed)
            }
        }
    }

    Box(modifier = modifier) {
        AssistChip(
            onClick = { expanded = true },
            enabled = !loading,
            label = {
                Text(stringResource(if (loading) R.string.transcript_loading else R.string.transcript))
            },
            leadingIcon = {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transcript_copy)) },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    withTranscript { _, markdown ->
                        if (markdown.length > MAX_COPY_CHARS) {
                            onShowMessage(tooLarge)
                        } else {
                            clipboard.setClipEntry(ClipData.newPlainText("Transcript", markdown).toClipEntry())
                            onShowMessage(copied)
                        }
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transcript_share)) },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    withTranscript { transcript, markdown ->
                        shareTextOrFile(
                            context = context,
                            text = markdown,
                            subject = transcript.title,
                            fileName = suggestedTranscriptFileName(transcript.title),
                        )
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transcript_save)) },
                leadingIcon = { Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    saveLauncher.launch(suggestedTranscriptFileName(fallbackTitle))
                },
            )
        }
    }
}
