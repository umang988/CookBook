package com.homecookbook.app.ui.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.data.importer.ImportKeyStore
import com.homecookbook.app.data.importer.RecipeReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiImportUiState(
    val savedKey: Boolean = false,
    val editing: Boolean = true,
    val draft: String = "",
    val checking: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

class AiImportViewModel(
    private val store: ImportKeyStore,
    /** Settings' Change opens the page ready for a new key, even though one is saved. */
    startEditing: Boolean = false,
    private val reader: () -> RecipeReader,
) : ViewModel() {
    private val _state = MutableStateFlow(
        store.key.value.let { AiImportUiState(savedKey = it != null, editing = it == null || startEditing) },
    )
    val state: StateFlow<AiImportUiState> = _state.asStateFlow()

    fun onDraft(text: String) = _state.update { it.copy(draft = text, error = null) }

    fun save() {
        val current = _state.value
        val key = ImportKeyStore.clean(current.draft)
        if (key.isEmpty() || current.checking) return
        _state.update { it.copy(checking = true, error = null) }
        viewModelScope.launch {
            val failure = try {
                reader().checkKey(key)
            } catch (e: Exception) {
                ImportFailure.OTHER
            }
            if (failure == null) {
                store.save(key)
                _state.value = AiImportUiState(savedKey = true, editing = false, done = true)
            } else {
                val message = when (failure) {
                    ImportFailure.KEY_REFUSED -> REFUSED
                    // The file message ("Something went wrong reading the file") makes no sense on this page.
                    ImportFailure.OTHER -> COULD_NOT_CHECK
                    else -> failure.message
                }
                _state.update { it.copy(checking = false, error = message) }
            }
        }
    }

    /** Back to the empty field, to paste a different key. */
    fun change() = _state.update { it.copy(editing = true, draft = "", error = null, done = false) }

    /** The route has reacted to a saved key; rotating the phone must not react again. */
    fun doneHandled() = _state.update { it.copy(done = false) }

    fun remove() {
        store.clear()
        _state.value = AiImportUiState()
    }

    companion object {
        const val COULD_NOT_CHECK = "Couldn't check the key. Try again."
        const val REFUSED = "Google didn't accept this key. Check it was copied fully."
    }
}
