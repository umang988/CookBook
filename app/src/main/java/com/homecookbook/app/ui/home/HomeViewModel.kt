package com.homecookbook.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.domain.BackupReminder
import com.homecookbook.app.domain.IngredientSearch
import com.homecookbook.app.domain.LabelChoice
import com.homecookbook.app.domain.LabelFilter
import com.homecookbook.app.domain.LabelGroup
import com.homecookbook.app.domain.RecipeSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Home's tabs: every recipe or the hearted ones. */
enum class HomeFilter { ALL, FAVOURITES }

/** One drop-down chip in Home's label row: what's chosen in [group] (null: nothing) and what its menu offers. */
data class LabelChip(val group: LabelGroup, val chosenLabel: String?, val choices: List<LabelChoice>)

data class HomeUiState(
    val loading: Boolean = true,
    val recipes: List<RecipeSummary> = emptyList(),
    val query: String = "",
    val filter: HomeFilter = HomeFilter.ALL,
    val labels: LabelFilter = LabelFilter(),
    /** Veg / Non-veg, Meal, Course, Main ingredient, in that order. */
    val labelChips: List<LabelChip> = emptyList(),
    val totalCount: Int = 0,
    val backupDue: Boolean = false,
    val lastBackupAt: Long? = null,
    val layout: RecipeLayout = RecipeLayout.LIST,
)

/** What the person has asked Home to show. */
private data class Choice(val query: String = "", val tab: HomeFilter = HomeFilter.ALL, val labels: LabelFilter = LabelFilter())

class HomeViewModel(
    recipes: RecipeRepository,
    settings: SettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val choice = MutableStateFlow(Choice())

    val state: StateFlow<HomeUiState> =
        combine(recipes.observeSummaries(), choice, settings.lastBackupAt, settings.recipeLayout) { all, c, lastBackup, layout ->
            val needle = IngredientSearch.normalize(c.query)
            // The tab and search first; the label menus count within those, so every choice they offer shows recipes.
            val searched = all
                .filter { c.tab == HomeFilter.ALL || it.favourite }
                .filter { needle.isEmpty() || matches(it, needle) }
            val allLabels = all.map { it.labels }
            val choices = c.labels.choices(searched.map { it.labels }, known = allLabels)
            HomeUiState(
                loading = false,
                recipes = searched.filter { c.labels.matches(it.labels) },
                query = c.query,
                filter = c.tab,
                labels = c.labels,
                labelChips = LabelGroup.entries.map { group ->
                    LabelChip(group, c.labels.chosenLabel(group, allLabels), choices.getValue(group))
                },
                totalCount = all.size,
                backupDue = BackupReminder.isDue(lastBackup, clock(), all.size),
                lastBackupAt = lastBackup,
                layout = layout,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun onQueryChange(text: String) = choice.update { it.copy(query = text) }
    fun onFilterChange(tab: HomeFilter) = choice.update { it.copy(tab = tab) }

    /** [key] null clears the group. */
    fun onLabelChange(group: LabelGroup, key: String?) = choice.update { it.copy(labels = it.labels.with(group, key)) }
    fun clearLabels() = choice.update { it.copy(labels = LabelFilter()) }

    private fun matches(recipe: RecipeSummary, needle: String): Boolean =
        (listOf(recipe.name, recipe.description) + recipe.ingredientNames + recipe.labels.searchWords)
            .any { needle in IngredientSearch.normalize(it) }
}
