package com.homecookbook.app.data

import android.content.Context
import androidx.core.content.edit
import com.homecookbook.app.domain.Accent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the recipe list is shown: one big photo per row, or two columns. */
enum class RecipeLayout { LIST, GRID }

/** Light or dark look: [AUTO] follows the phone's dark mode, the others stay put. */
enum class ThemeChoice {
    AUTO, LIGHT, DARK;

    fun isDark(phoneIsDark: Boolean): Boolean = when (this) {
        AUTO -> phoneIsDark
        LIGHT -> false
        DARK -> true
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _lastBackupAt = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP, 0L).takeIf { it > 0 })
    val lastBackupAt: StateFlow<Long?> = _lastBackupAt.asStateFlow()

    private val _recipeLayout = MutableStateFlow(
        RecipeLayout.entries.firstOrNull { it.name == prefs.getString(KEY_RECIPE_LAYOUT, null) } ?: RecipeLayout.LIST,
    )
    val recipeLayout: StateFlow<RecipeLayout> = _recipeLayout.asStateFlow()

    private val _theme = MutableStateFlow(
        ThemeChoice.entries.firstOrNull { it.name == prefs.getString(KEY_THEME, null) } ?: ThemeChoice.AUTO,
    )
    val theme: StateFlow<ThemeChoice> = _theme.asStateFlow()

    private val _accent = MutableStateFlow(
        Accent.entries.firstOrNull { it.name == prefs.getString(KEY_ACCENT, null) } ?: Accent.GREEN,
    )
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    fun markBackedUp(at: Long) {
        prefs.edit { putLong(KEY_LAST_BACKUP, at) }
        _lastBackupAt.value = at
    }

    fun setRecipeLayout(layout: RecipeLayout) {
        prefs.edit { putString(KEY_RECIPE_LAYOUT, layout.name) }
        _recipeLayout.value = layout
    }

    fun setTheme(choice: ThemeChoice) {
        prefs.edit { putString(KEY_THEME, choice.name) }
        _theme.value = choice
    }

    fun setAccent(accent: Accent) {
        prefs.edit { putString(KEY_ACCENT, accent.name) }
        _accent.value = accent
    }

    private companion object {
        const val KEY_LAST_BACKUP = "last_backup_at"
        const val KEY_RECIPE_LAYOUT = "recipe_layout"
        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
    }
}
