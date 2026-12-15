package com.homecookbook.app.domain

/** Where an imported line's ingredient comes from: one already on the list, or a name the list lacks. */
sealed interface IngredientTarget {
    data class Existing(val option: IngredientOption) : IngredientTarget
    data class New(val name: String) : IngredientTarget
}

data class ImportLine(
    val target: IngredientTarget,
    val states: List<PrepStateRef>,
    val planned: Amount,
    val part: String = "",
    val optional: Boolean = false,
)

/** A recipe read from a file, ready to save. */
data class ImportDraft(
    val name: String,
    val description: String,
    val servings: Int?,
    val steps: List<String>,
    val notes: String,
    val lines: List<ImportLine>,
)

/** What saving an import made: the recipe and the ingredient names added to the list (in line order). */
data class SavedImport(val recipeId: Long, val newIngredients: List<String>)
