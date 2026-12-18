package io.github.utubesummary.ui.component

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import io.github.utubesummary.R
import io.github.utubesummary.model.LinkPreview
import io.github.utubesummary.vm.LinkPreviewViewModel

private val PreviewThumbnailWidth = 120.dp
private val PreviewThumbnailHeight = 68.dp

/**
 * Compact card for a YouTube video: thumbnail on the left, the video's title (two lines) and channel on the right.
 * A tap opens the video in YouTube (or the browser). While the thumbnail loads, or when it cannot, the tonal YouTube
 * badge is shown instead.
 */
@Composable
fun VideoPreviewCard(
    preview: LinkPreview,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val request = ImageRequest.Builder(context)
        .data(preview.thumbnailUrl)
        .size(
            with(density) { PreviewThumbnailWidth.roundToPx() },
            with(density) { PreviewThumbnailHeight.roundToPx() },
        )
        .scale(Scale.FILL)
        .allowRgb565(true)
        .crossfade(150)
        .build()
    val openVideoLabel = stringResource(R.string.openVideo)

    Surface(
        onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, preview.link.toUri())) }
        },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val badge: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .size(PreviewThumbnailWidth, PreviewThumbnailHeight)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.youtube),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = openVideoLabel,
                modifier = Modifier
                    .size(PreviewThumbnailWidth, PreviewThumbnailHeight)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
                loading = { badge() },
                error = { badge() },
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = preview.title ?: stringResource(R.string.videoPreviewUntitled),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                preview.author?.let { author ->
                    Text(
                        text = author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The preview card of the YouTube link [link] (a summary's source): loads its title when needed and shows nothing for
 * any other kind of link, or when thumbnails are switched off.
 */
@Composable
fun LoadedVideoPreviewCard(
    link: String?,
    modifier: Modifier = Modifier,
    viewModel: LinkPreviewViewModel = hiltViewModel(),
) {
    if (link.isNullOrBlank()) return
    val preview by produceState<LinkPreview?>(initialValue = null, link) {
        value = viewModel.load(link)
    }
    preview?.let { VideoPreviewCard(preview = it, modifier = modifier) }
}
