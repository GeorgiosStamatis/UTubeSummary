package io.github.utubesummary.ui.page.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.ui.component.ContentMaxWidth
import io.github.utubesummary.vm.StorageViewModel

/** What the app keeps on the device: the History database, the saved texts and the image cache (with Clear). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StorageViewModel = hiltViewModel<StorageViewModel>(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Texts are read here, in the composable body, never inside a callback.
    val title = stringResource(R.string.storage_title)
    val backLabel = stringResource(R.string.go_back)
    val clearedMessage = stringResource(R.string.storage_images_cleared)
    val usage = state.usage
    val savedTexts = if (usage.savedTexts.count == 0) {
        stringResource(R.string.saved_texts_empty)
    } else {
        stringResource(
            R.string.saved_texts_usage,
            usage.savedTexts.count,
            Formatter.formatShortFileSize(context, usage.savedTexts.bytes),
        )
    }

    LaunchedEffect(state.imagesCleared) {
        if (state.imagesCleared) {
            snackbarHostState.showSnackbar(clearedMessage)
            viewModel.onImagesClearedShown()
        }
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
                Text(
                    text = stringResource(R.string.storage_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )

                StorageRow(
                    label = stringResource(R.string.storage_database),
                    value = Formatter.formatShortFileSize(context, usage.databaseBytes),
                )
                StorageRow(
                    label = stringResource(R.string.saved_texts_title),
                    value = savedTexts,
                )
                StorageRow(
                    label = stringResource(R.string.storage_images),
                    value = Formatter.formatShortFileSize(context, usage.imageCacheBytes),
                )

                OutlinedButton(
                    onClick = viewModel::onClearImages,
                    enabled = usage.imageCacheBytes > 0L,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.storage_clear_images)) }
            }
        }
    }
}

@Composable
private fun StorageRow(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(text = value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
