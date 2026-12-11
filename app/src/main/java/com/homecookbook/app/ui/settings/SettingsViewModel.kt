package com.homecookbook.app.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.BackupException
import com.homecookbook.app.data.BackupManager
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.data.ThemeChoice
import com.homecookbook.app.domain.Accent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val lastBackupAt: Long? = null,
    val recipeLayout: RecipeLayout = RecipeLayout.LIST,
    val theme: ThemeChoice = ThemeChoice.AUTO,
    val accent: Accent = Accent.GREEN,
    val busy: Boolean = false,
    val message: String? = null,
    /** How many recipes wait in the recycle bin. */
    val binCount: Int = 0,
    /** Whether a Gemini key is stored for importing recipes. */
    val aiKeySaved: Boolean = false,
)

class SettingsViewModel(
    private val backup: BackupManager,
    private val settings: SettingsStore,
    private val resolver: ContentResolver,
    /** Runs after a successful restore: puts back built-in ingredients an older backup doesn't have. */
    private val afterRestore: suspend () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    binCount: Flow<Int> = flowOf(0),
    aiKeySaved: Flow<Boolean> = flowOf(false),
    private val clearAiKey: () -> Unit = {},
) : ViewModel() {
    private val work = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> =
        combine(work, settings.lastBackupAt, settings.recipeLayout, settings.theme, settings.accent) { w, last, layout, theme, accent ->
            w.copy(lastBackupAt = last, recipeLayout = layout, theme = theme, accent = accent)
        }
        .combine(binCount) { s, count -> s.copy(binCount = count) }
        .combine(aiKeySaved) { s, saved -> s.copy(aiKeySaved = saved) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun backUpTo(uri: Uri) = run("Couldn't save the backup.") {
        val summary = resolver.openOutputStream(uri, "wt")?.use { backup.export(it) } ?: error("No output")
        settings.markBackedUp(clock())
        "Backed up ${summary.recipes} recipe${plural(summary.recipes)} and ${summary.photos} photo${plural(summary.photos)}."
    }

    fun restoreFrom(uri: Uri) = run("Couldn't read that file.") {
        val summary = resolver.openInputStream(uri)?.use { backup.restore(it) } ?: error("No input")
        afterRestore()
        "Restored ${summary.recipes} recipe${plural(summary.recipes)} and ${summary.photos} photo${plural(summary.photos)}."
    }

    fun setRecipeLayout(layout: RecipeLayout) = settings.setRecipeLayout(layout)

    fun setTheme(choice: ThemeChoice) = settings.setTheme(choice)

    fun setAccent(accent: Accent) = settings.setAccent(accent)

    fun removeAiKey() = clearAiKey()

    fun messageShown() = work.update { it.copy(message = null) }

    private fun run(fallbackError: String, block: suspend () -> String) {
        if (work.value.busy) return
        work.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                block()
            } catch (e: BackupException) {
                e.message ?: fallbackError
            } catch (e: Exception) {
                fallbackError
            }
            work.update { it.copy(busy = false, message = message) }
        }
    }

    private fun plural(n: Int) = if (n == 1) "" else "s"
}
