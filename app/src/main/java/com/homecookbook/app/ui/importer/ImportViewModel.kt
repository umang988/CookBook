package com.homecookbook.app.ui.importer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.data.importer.ImportResult
import com.homecookbook.app.data.importer.ImportResultStore
import com.homecookbook.app.data.importer.RecipeImporter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ImportUiState {
    data object Reading : ImportUiState
    data class Failed(val failure: ImportFailure) : ImportUiState
    /** [handled] is true once the page has moved on to the editor, so a recreation doesn't move on again. */
    data class Done(val recipeId: Long, val message: String, val handled: Boolean = false) : ImportUiState
}

/**
 * Reads one picked file into a new recipe. Starts as soon as it is created, unless this import (its id lives in
 * [handle], which survives Android ending the app) already saved a recipe: then it is Done at once.
 */
class ImportViewModel(
    private val handle: SavedStateHandle,
    uri: Uri,
    private val importer: RecipeImporter,
    private val results: ImportResultStore,
) : ViewModel() {
    /** Names this import across process death. */
    val importId: String = handle.get<String>(ID) ?: UUID.randomUUID().toString().also { handle[ID] = it }

    private val _uri = MutableStateFlow(handle.get<String>(URI)?.let(Uri::parse) ?: uri)
    /** The file being read; changes when the owner picks another one after a failure. */
    val uri: StateFlow<Uri> = _uri.asStateFlow()

    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Reading)
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        val saved = results.get(importId)
        if (saved != null) _state.value = ImportUiState.Done(saved.recipeId, saved.message) else start()
    }

    private fun start() {
        job?.cancel()
        _state.value = ImportUiState.Reading
        val file = _uri.value
        job = viewModelScope.launch {
            _state.value = when (val result = importer.import(file)) {
                is ImportResult.Saved -> {
                    results.put(importId, result)
                    ImportUiState.Done(result.recipeId, result.message)
                }
                is ImportResult.Failed -> ImportUiState.Failed(result.failure)
            }
        }
    }

    fun retry() = start()

    fun retryWith(uri: Uri) {
        _uri.value = uri
        handle[URI] = uri.toString()
        start()
    }

    /** Stops reading; nothing is saved once this has been called. */
    fun cancel() {
        job?.cancel()
    }

    /** The page has moved on to the editor; a recreation must not do it again. */
    fun doneHandled() {
        _state.update { if (it is ImportUiState.Done) it.copy(handled = true) else it }
    }

    /** The page is gone (handed off or left): the saved-result note is no longer needed. */
    override fun onCleared() {
        results.remove(importId)
    }

    private companion object {
        const val ID = "importId"
        const val URI = "importUri"
    }
}
