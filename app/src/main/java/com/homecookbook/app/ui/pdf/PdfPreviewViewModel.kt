package com.homecookbook.app.ui.pdf

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.PdfOpener
import com.homecookbook.app.data.PdfPages
import com.homecookbook.app.data.RecipeExporter
import com.homecookbook.app.data.RecipeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PdfPreviewUiState(
    val title: String = "",
    /** The PDF is still being made. */
    val making: Boolean = true,
    /** Height ÷ width of each page, one entry per page. */
    val aspects: List<Float> = emptyList(),
    /** The PDF couldn't be made; the screen says so and goes back. */
    val failed: Boolean = false,
    /** The made PDF waiting for the share menu to open; cleared by [PdfPreviewViewModel.shareHandled]. */
    val shareUri: Uri? = null,
)

/** Makes the recipe's PDF (the same file Share sends) and serves its pages to the preview screen. */
class PdfPreviewViewModel(
    private val recipeId: Long,
    private val recipes: RecipeRepository,
    private val exporter: RecipeExporter,
    private val opener: PdfOpener,
) : ViewModel() {
    private val _state = MutableStateFlow(PdfPreviewUiState())
    val state: StateFlow<PdfPreviewUiState> = _state.asStateFlow()

    private var uri: Uri? = null
    private val lock = Any()
    @Volatile private var pages: PdfPages? = null
    private var cleared = false

    init {
        viewModelScope.launch {
            _state.value = try {
                val recipe = recipes.observeRecipe(recipeId).first()
                if (recipe == null) {
                    PdfPreviewUiState(making = false, failed = true)
                } else {
                    val made = exporter.export(recipe)
                    val opened = withContext(Dispatchers.IO) {
                        // Kept (or closed, if the screen has already gone) before leaving IO, so it can't leak.
                        opener.open(made).also { p -> synchronized(lock) { if (cleared) p.close() else pages = p } }
                    }
                    uri = made
                    PdfPreviewUiState(
                        title = recipe.displayName,
                        making = false,
                        aspects = List(opened.pageCount, opened::aspect),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                PdfPreviewUiState(making = false, failed = true)
            }
        }
    }

    /**
     * Page [index] drawn [widthPx] pixels wide; null before the PDF is ready, after the screen has gone, or if the
     * page can't be drawn (e.g. no memory left for the picture), so the page stays blank instead of the app crashing.
     */
    suspend fun page(index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            pages?.render(index, widthPx)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** Opens the share menu with the PDF already made; ignored until it is ready. */
    fun share() {
        val made = uri ?: return
        _state.update { it.copy(shareUri = made) }
    }

    fun shareHandled() = _state.update { it.copy(shareUri = null) }

    override fun onCleared() {
        synchronized(lock) {
            cleared = true
            pages?.close()
        }
    }
}
