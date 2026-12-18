package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.GetLinkPreviewUseCase
import io.github.utubesummary.model.LinkPreview
import javax.inject.Inject

/** Loads the title and thumbnail of the YouTube link of a summary (result screen, History detail). */
@HiltViewModel
class LinkPreviewViewModel @Inject constructor(
    private val getLinkPreview: GetLinkPreviewUseCase,
) : ViewModel() {
    suspend fun load(link: String): LinkPreview? = getLinkPreview(link)
}
