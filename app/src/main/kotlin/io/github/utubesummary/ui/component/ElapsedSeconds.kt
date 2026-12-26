package io.github.utubesummary.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

private const val TICK_MILLIS = 1_000L

/** The whole seconds since [sinceMillis] (milliseconds since 1970), counted up every second; restarts when [sinceMillis] changes. */
@Composable
fun rememberElapsedSeconds(sinceMillis: Long): State<Int> = produceState(initialValue = 0, sinceMillis) {
    while (true) {
        value = ((System.currentTimeMillis() - sinceMillis) / TICK_MILLIS).toInt().coerceAtLeast(0)
        delay(TICK_MILLIS)
    }
}
