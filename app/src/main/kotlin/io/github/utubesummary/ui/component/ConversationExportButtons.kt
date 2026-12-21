package io.github.utubesummary.ui.component

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import kotlinx.coroutines.launch

/**
 * Copy, share and save for the summary together with the questions and answers of a video. [text] is built when a
 * button is tapped, so it holds the conversation as it is then.
 */
@Composable
fun ConversationExportButtons(
    text: () -> String,
    title: String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val copied = stringResource(R.string.conversation_copied)
    val tooLarge = stringResource(R.string.export_too_large_to_copy)
    val saved = stringResource(R.string.markdown_saved)
    val saveFailed = stringResource(R.string.markdown_save_failed)

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) {
            scope.launch { onShowMessage(if (writeTextToUri(context, uri, text())) saved else saveFailed) }
        }
    }

    Row(modifier = modifier) {
        IconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                val export = text()
                if (export.length > MAX_COPY_CHARS) {
                    onShowMessage(tooLarge)
                } else {
                    scope.launch {
                        clipboard.setClipEntry(ClipData.newPlainText("Summary and questions", export).toClipEntry())
                        onShowMessage(copied)
                    }
                }
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.conversation_copy),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = {
                scope.launch {
                    shareTextOrFile(context, text(), title, suggestedConversationFileName(title))
                }
            },
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.conversation_share),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = { saveLauncher.launch(suggestedConversationFileName(title)) }) {
            Icon(
                imageVector = Icons.Outlined.SaveAlt,
                contentDescription = stringResource(R.string.conversation_save),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
