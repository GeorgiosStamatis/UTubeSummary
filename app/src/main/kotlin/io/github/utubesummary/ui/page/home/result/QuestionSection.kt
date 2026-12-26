package io.github.utubesummary.ui.page.home.result

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.model.HistoryAskPhase
import io.github.utubesummary.ui.component.ConversationExportButtons
import io.github.utubesummary.ui.component.ErrorMessage
import io.github.utubesummary.ui.component.rememberElapsedSeconds
import io.github.utubesummary.ui.component.withSeconds
import io.github.utubesummary.vm.ChatState
import io.github.utubesummary.vm.ChatTurn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

private const val KEYBOARD_ANIMATION_MS = 300L

/** Follow-up questions about the content that was just summarized. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun QuestionSection(
    chatState: ChatState,
    onAsk: (String) -> Unit,
    onCopyAnswer: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** For a question whose text could not be read again: answers it from the summaries (History only). */
    onAnswerFromSummary: ((turnIndex: Int) -> Unit)? = null,
    /** For a question that failed: asks it again. */
    onRetry: ((turnIndex: Int) -> Unit)? = null,
    /** The summary with the questions and answers as one Markdown text; the buttons below the answers export it. */
    exportText: (() -> String)? = null,
    /** The title of the video, for the name of the exported file and the share subject. */
    exportTitle: String = "",
    onShowMessage: (String) -> Unit = {},
    /** Deletes a kept question by its id (the screen offers Undo); null hides the delete button. */
    onDeleteQuestion: ((id: String) -> Unit)? = null,
) {
    var question by rememberSaveable { mutableStateOf("") }
    // Scroll the field into view once the keyboard has opened, so it is never hidden behind it.
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val send = {
        if (question.isNotBlank() && !chatState.isAsking) {
            onAsk(question)
            question = ""
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.askTitle),
            style = MaterialTheme.typography.titleMedium,
        )

        chatState.turns.forEachIndexed { turnIndex, turn ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = turn.question,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            turn.answer?.let { answer ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 4.dp, bottom = 4.dp)) {
                        SelectionContainer {
                            Text(text = answer, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (turn.summaryOnly) {
                            Text(
                                text = stringResource(R.string.askSummaryOnly),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (turn.textShortened) {
                            Text(
                                text = stringResource(R.string.askTextShortened),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (turn.textCut) {
                            Text(
                                text = stringResource(R.string.askTextCut),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = answeredOn(turn),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onCopyAnswer(answer) }) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.askCopyAnswer)
                                )
                            }
                            val keptId = turn.id
                            if (onDeleteQuestion != null && keptId != null) {
                                IconButton(onClick = { onDeleteQuestion(keptId) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.askDeleteQuestion)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            turn.error?.let { ErrorMessage(error = it) }
            if (turn.error != null && !chatState.isAsking) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onRetry != null) {
                        TextButton(onClick = { onRetry(turnIndex) }) {
                            Text(stringResource(R.string.askTryAgain))
                        }
                    }
                    if (turn.sourceUnavailable && onAnswerFromSummary != null) {
                        TextButton(onClick = { onAnswerFromSummary(turnIndex) }) {
                            Text(stringResource(R.string.askUseSummary))
                        }
                    }
                }
            }
        }

        // Copy, share and save the summary with all questions and answers of this video.
        if (exportText != null && !chatState.isAsking && chatState.turns.any { !it.answer.isNullOrBlank() }) {
            ConversationExportButtons(
                text = exportText,
                title = exportTitle,
                onShowMessage = onShowMessage,
                modifier = Modifier.align(Alignment.End),
            )
        }

        if (chatState.isAsking) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            val seconds by rememberElapsedSeconds(chatState.askingSince)
            // On Home a question has no loading step: it only waits for the answer.
            val label = when (chatState.phase) {
                HistoryAskPhase.LoadingText -> stringResource(R.string.askLoadingText)
                HistoryAskPhase.Answering, null -> stringResource(R.string.askWaitingAnswer)
            }
            Text(
                text = withSeconds(label, if (chatState.askingSince > 0L) seconds else 0),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (chatState.largeTextTokens > 0) {
            Text(
                text = stringResource(R.string.askLargeTextHint, NumberFormat.getInstance().format(chatState.largeTextTokens)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoView)
                .onFocusChanged { focus ->
                    if (focus.isFocused) {
                        scope.launch {
                            delay(KEYBOARD_ANIMATION_MS)
                            bringIntoView.bringIntoView()
                        }
                    }
                },
            shape = MaterialTheme.shapes.extraLarge,
            placeholder = { Text(stringResource(R.string.askHint)) },
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            trailingIcon = {
                IconButton(
                    onClick = send,
                    enabled = question.isNotBlank() && !chatState.isAsking
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.askSend),
                        modifier = Modifier.padding(0.dp)
                    )
                }
            }
        )
    }
}

/** The date of a kept answer and who made it, like "Dec 23, 2026 · OpenAI gpt-5"; empty for an answer that is not kept. */
@Composable
private fun answeredOn(turn: ChatTurn): String {
    if (turn.askedAt <= 0L) return ""
    val context = LocalContext.current
    val date = DateUtils.formatDateTime(context, turn.askedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_YEAR)
    val who = listOfNotNull(turn.provider, turn.model).joinToString(" ")
    return if (who.isBlank()) date else "$date · $who"
}
