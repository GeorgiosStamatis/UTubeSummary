package io.github.utubesummary.ui.component

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.utubesummary.R
import io.github.utubesummary.domain.sync.SyncProblem

/** Tells on the Home screen that sync is not working, why, and when it last worked. */
@Composable
fun SyncProblemCard(
    problem: SyncProblem,
    onOpenSync: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reason = when {
        problem.folderAccessLost -> stringResource(R.string.sync_folder_access_lost)
        problem.error.isNotBlank() -> stringResource(R.string.sync_failed, problem.error)
        else -> null
    }
    val lastSuccess = if (problem.lastSuccessTime == 0L) {
        stringResource(R.string.sync_never)
    } else {
        stringResource(
            R.string.sync_problem_last_success,
            DateUtils.getRelativeTimeSpanString(
                problem.lastSuccessTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            ).toString(),
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.sync_problem_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (reason != null) Text(text = reason, style = MaterialTheme.typography.bodyMedium)
            Text(text = lastSuccess, style = MaterialTheme.typography.bodySmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.sync_problem_dismiss)) }
                TextButton(onClick = onOpenSync) { Text(stringResource(R.string.sync_problem_open)) }
            }
        }
    }
}
