package io.github.utubesummary.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.model.SummarizationPhase
import io.github.utubesummary.model.SummarizationStep
import java.text.NumberFormat

/** The seconds are shown from here on, so a quick step does not flicker with "1 s". */
private const val SHOW_SECONDS_FROM = 3

/** After this many seconds in a step that waits for the model the screen says that a busy model can take long. */
private const val SLOW_HINT_FROM_SECONDS = 45

/**
 * What the running summarization does right now ("Getting the transcript…", "Sent 9,307 characters to … waiting for the
 * answer…") with the seconds the step has run, and a hint when the model takes long.
 */
@Composable
fun SummarizationStatus(
    step: SummarizationStep,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val seconds by rememberElapsedSeconds(step.startedAt)
    val label = when (step.phase) {
        SummarizationPhase.STARTING -> stringResource(R.string.phase_starting)
        SummarizationPhase.FETCHING_TRANSCRIPT -> stringResource(R.string.phase_fetching_transcript)
        SummarizationPhase.FETCHING_PAGE -> stringResource(R.string.phase_fetching_page)
        SummarizationPhase.READING_DOCUMENT -> stringResource(R.string.phase_reading_document)
        SummarizationPhase.PREPARING_TEXT -> stringResource(R.string.phase_preparing_text)
        SummarizationPhase.WAITING_FOR_MODEL ->
            stringResource(R.string.phase_waiting_model, NumberFormat.getInstance().format(step.characters), step.model)

        SummarizationPhase.ASKING_AGAIN -> stringResource(R.string.phase_asking_again)
        SummarizationPhase.RETRYING -> stringResource(R.string.phase_retrying, step.previousSeconds)
    }
    val waitsForModel = step.phase == SummarizationPhase.WAITING_FOR_MODEL ||
        step.phase == SummarizationPhase.ASKING_AGAIN || step.phase == SummarizationPhase.RETRYING

    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = withSeconds(label, seconds),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (waitsForModel && seconds >= SLOW_HINT_FROM_SECONDS) {
            Text(
                text = stringResource(R.string.phase_slow_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** [label] followed by the [seconds] once there are enough of them to be worth showing. */
@Composable
fun withSeconds(label: String, seconds: Int): String =
    if (seconds >= SHOW_SECONDS_FROM) stringResource(R.string.phase_with_seconds, label, seconds) else label
