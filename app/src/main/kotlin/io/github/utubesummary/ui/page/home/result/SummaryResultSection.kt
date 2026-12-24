package io.github.utubesummary.ui.page.home.result

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.model.SummarizationPhase
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.ui.component.LoadedVideoPreviewCard
import io.github.utubesummary.model.Transcript
import io.github.utubesummary.ui.component.SummaryCard
import io.github.utubesummary.ui.component.TranscriptMenu
import io.github.utubesummary.ui.component.conversationShareText
import io.github.utubesummary.ui.component.summaryShareText
import io.github.utubesummary.ui.theme.UTubeSummaryTheme
import io.github.utubesummary.vm.ChatState
import io.github.utubesummary.vm.SummarizationState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SummaryResultSection(
    summarizationState: SummarizationState,
    isPlaying: Boolean,
    onCopySummary: (String) -> Unit,
    onShowSnackBar: (String) -> Unit,
    onPlaySummary: () -> Unit,
    modifier: Modifier = Modifier,
    chatState: ChatState = ChatState(),
    onAskQuestion: (String) -> Unit = {},
    onRetryQuestion: (turnIndex: Int) -> Unit = {},
    onCopyAnswer: (String) -> Unit = {},
    onDeleteQuestion: ((id: String) -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    /** Loads the transcript of the result (the Transcript chip below the summary); null hides the chip. */
    loadTranscript: (suspend () -> Result<Transcript>)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (summarizationState.isLoading) {
            LinearWavyProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
            summarizationState.phase?.let { phase ->
                Text(
                    text = stringResource(
                        if (phase == SummarizationPhase.EXTRACTING) R.string.phase_extracting else R.string.phase_summarizing
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            if (onCancel != null) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
        }

        summarizationState.summaryResult?.takeIf { it.summary.isNotEmpty() }?.let { summaryOutput ->
            // The video's title and thumbnail above the summary; its own title stays in the card below.
            if (summaryOutput.isYoutubeLink) {
                LoadedVideoPreviewCard(
                    link = summaryOutput.sourceLink,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            key(summaryOutput.length) {
                SummaryCard(
                    modifier = Modifier.padding(vertical = 8.dp),
                    isExpandedByDefault = true,
                    summary = summaryOutput,
                    onLongClick = { onCopySummary(summaryOutput.summary) },
                    onShowSnackbar = onShowSnackBar,
                    isPlaying = isPlaying,
                    onPlayRequest = onPlaySummary
                )
            }

            // The text is in memory as long as questions can be asked about it.
            if (loadTranscript != null && chatState.canAsk && !summarizationState.isLoading) {
                TranscriptMenu(
                    loader = loadTranscript,
                    fallbackTitle = summaryOutput.title,
                    onShowMessage = onShowSnackBar,
                )
            }

            if (chatState.canAsk && !summarizationState.isLoading) {
                QuestionSection(
                    chatState = chatState,
                    onAsk = onAskQuestion,
                    onRetry = onRetryQuestion,
                    onCopyAnswer = onCopyAnswer,
                    onDeleteQuestion = onDeleteQuestion,
                    exportText = { conversationShareText(summaryShareText(summaryOutput), chatState.turns) },
                    exportTitle = summaryOutput.title,
                    onShowMessage = onShowSnackBar,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Preview
@Composable
private fun SummaryResultSectionPreview() {
    UTubeSummaryTheme {
        SummaryResultSection(
            summarizationState = SummarizationState(
                summaryResult = SummaryOutput(
                    title = "Sample Summary",
                    summary = "This is a preview summary demonstrating the result container.",
                    author = "Author",
                    sourceLink = "https://example.com",
                    isYoutubeLink = false,
                    isBiliBiliLink = false,
                    length = SummaryLength.MEDIUM,
                    provider = AIProvider.OPENAI.name,
                    model = "gpt-4o"
                )
            ),
            isPlaying = false,
            onCopySummary = {},
            onShowSnackBar = {},
            onPlaySummary = {}
        )
    }
}
