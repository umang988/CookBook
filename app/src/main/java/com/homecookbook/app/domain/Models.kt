package com.homecookbook.app.domain

data class PrepStateRef(val id: Long, val name: String)

/** An ingredient you can pick, with the prep states that suit it. */
data class IngredientOption(
    val id: Long,
    val name: String,
    val aliases: List<String>,
    val category: String?,
    val states: List<PrepStateRef>,
    /** Makes a recipe non-veg (see NonVegIngredients). */
    val nonVeg: Boolean = false,
) {
    fun toSearchItem() = SearchItem(id, name, aliases)
}

/** One line of a recipe: "Potato · boiled, peeled — planned 2 pcs, actual 340 g". */
data class IngredientLine(
    val ingredientId: Long,
    val ingredientName: String,
    val states: List<PrepStateRef> = emptyList(),
    val planned: Amount = Amount.NONE,
    val actual: Amount = Amount.NONE,
    val note: String = "",
    /** The ingredient makes the recipe non-veg; filled in when the line is read or picked, never stored. */
    val nonVeg: Boolean = false,
    /** The part of the recipe this line belongs to ("Dough", "Sauce"); empty when the recipe has no parts. */
    val part: String = "",
    /** The recipe can be made without it. */
    val optional: Boolean = false,
) {
    val stateText: String get() = states.joinToString(", ") { it.name }
    /** The grey line under the name: "boiled, peeled · optional"; "" when there's nothing to say. */
    val detailText: String get() = listOfNotNull(stateText.ifEmpty { null }, "optional".takeIf { optional }).joinToString(" · ")
    val display: AmountDisplay get() = AmountDisplay.of(planned, actual)
}

/** A whole recipe. [id] 0 means not saved yet. Photos are file names in the app's photo folder; the first is the cover. */
data class Recipe(
    val id: Long = 0,
    val name: String = "",
    val description: String = "",
    val servings: Int? = null,
    val weight: Amount? = null,
    val photos: List<String> = emptyList(),
    val ingredients: List<IngredientLine> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    /** A video of the recipe (usually YouTube) as typed; see [VideoLink.of] for the address to open. */
    val videoUrl: String = "",
    val updatedAt: Long = 0,
    /** Read-only here: saving a recipe keeps the stored value; RecipeRepository.toggleFavourite changes it. */
    val favourite: Boolean = false,
    /** When it went to the recycle bin, null if it hasn't. Read-only here like [favourite]: moveToBin/restoreFromBin change it. */
    val deletedAt: Long? = null,
    /** Veg/non-veg as picked (null: not picked), meals, courses and main ingredients. */
    val labels: RecipeLabels = RecipeLabels(),
) {
    val displayName: String get() = displayNameOf(name)
    val inBin: Boolean get() = deletedAt != null
    /** Veg or non-veg as the ingredients say; null without ingredients. */
    val autoDiet: Diet? get() = Diet.fromIngredients(ingredients.map { it.nonVeg })
    /** What the recipe is shown as: the pick, or else what the ingredients say. */
    val shownDiet: Diet? get() = labels.diet ?: autoDiet
}

/** A recipe waiting in the recycle bin. */
data class BinnedRecipe(val id: Long, val name: String, val coverPhoto: String?, val deletedAt: Long) {
    val displayName: String get() = displayNameOf(name)
}

data class RecipeSummary(
    val id: Long,
    val name: String,
    val description: String,
    val coverPhoto: String?,
    val servings: Int?,
    val ingredientCount: Int,
    val ingredientNames: List<String>,
    val updatedAt: Long,
    val favourite: Boolean = false,
    /** Its labels, with [RecipeLabels.diet] already worked out from the ingredients when none was picked. */
    val labels: RecipeLabels = RecipeLabels(),
) {
    val displayName: String get() = displayNameOf(name)
}

/** Recipes save as soon as anything is typed, so a name may still be blank. */
fun displayNameOf(name: String): String = name.ifBlank { "Untitled recipe" }
