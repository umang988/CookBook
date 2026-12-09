package com.homecookbook.app.ui.detail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeExporter
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val loading: Boolean = true,
    val recipe: Recipe? = null,
    /** The recipe went to the bin, came back from it, or was deleted forever: the page closes. */
    val left: Boolean = false,
    /** A PDF is being made for Share. */
    val sharing: Boolean = false,
    /** A made PDF waiting for the share menu to open; cleared by [DetailViewModel.shareHandled]. */
    val shareUri: Uri? = null,
    /** A short message to show once, then [DetailViewModel.messageShown]. */
    val message: String? = null,
)

class DetailViewModel(
    private val recipeId: Long,
    private val recipes: RecipeRepository,
    private val photos: PhotoStore,
    private val exporter: RecipeExporter,
) : ViewModel() {
    private val left = MutableStateFlow(false)
    private val share = MutableStateFlow(Share())

    private data class Share(val running: Boolean = false, val uri: Uri? = null, val message: String? = null)

    val state: StateFlow<DetailUiState> = combine(recipes.observeRecipe(recipeId), left, share) { recipe, gone, s ->
        DetailUiState(loading = false, recipe = recipe, left = gone, sharing = s.running, shareUri = s.uri, message = s.message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    /** Records what actually went in for one ingredient line (or clears it with [Amount.NONE]). */
    fun setActual(lineIndex: Int, actual: Amount) {
        val recipe = state.value.recipe ?: return
        val lines = recipe.ingredients.toMutableList()
        if (lineIndex !in lines.indices) return
        lines[lineIndex] = lines[lineIndex].copy(actual = actual)
        viewModelScope.launch { recipes.save(recipe.copy(ingredients = lines)) }
    }

    fun toggleFavourite() {
        viewModelScope.launch { recipes.toggleFavourite(recipeId) }
    }

    /** Delete on the recipe page: the recipe goes to the recycle bin, photos and all. */
    fun moveToBin() = leaveAfter { recipes.moveToBin(recipeId) }

    /** Restore on a binned recipe's page. */
    fun restore() = leaveAfter { recipes.restoreFromBin(recipeId) }

    /** Delete forever on a binned recipe's page: the recipe and its photo files are gone for good. */
    fun deleteForever() = leaveAfter { photos.delete(recipes.delete(recipeId)) }

    private fun leaveAfter(action: suspend () -> Unit) {
        viewModelScope.launch {
            action()
            left.value = true
        }
    }

    /** Makes the PDF of the saved recipe; a tap while one is being made is ignored. */
    fun share() {
        if (share.value.running) return
        share.update { it.copy(running = true) }
        viewModelScope.launch {
            share.value = try {
                val recipe = recipes.observeRecipe(recipeId).first()
                Share(uri = recipe?.let { exporter.export(it) })
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Share(message = SHARE_FAILED)
            }
        }
    }

    fun shareHandled() = share.update { it.copy(uri = null) }

    fun messageShown() = share.update { it.copy(message = null) }

    companion object {
        const val SHARE_FAILED = "Couldn't make the PDF"
    }
}
