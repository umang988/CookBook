package com.homecookbook.app.ui.bin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.domain.BinnedRecipe
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecycleBinUiState(
    val loading: Boolean = true,
    /** Most recently deleted first. */
    val recipes: List<BinnedRecipe> = emptyList(),
)

/** The recycle bin: nothing leaves it on its own, only by [restore] or [deleteForever] (the screen asks first). */
class RecycleBinViewModel(private val recipes: RecipeRepository, private val photos: PhotoStore) : ViewModel() {
    val state: StateFlow<RecycleBinUiState> = recipes.observeBin()
        .map { RecycleBinUiState(loading = false, recipes = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecycleBinUiState())

    fun restore(id: Long) {
        viewModelScope.launch { recipes.restoreFromBin(id) }
    }

    fun deleteForever(id: Long) {
        viewModelScope.launch { photos.delete(recipes.delete(id)) }
    }
}
