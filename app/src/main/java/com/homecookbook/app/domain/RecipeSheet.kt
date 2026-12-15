package com.homecookbook.app.domain

/** One ingredient row of a shared recipe: "Potato, boiled, peeled" and "340 g" (or "" with no amount), under the part named [part] ("" for none). */
data class SheetRow(val name: String, val amount: String, val part: String = "")

/**
 * What a shared recipe says, decided before anything is drawn. Amounts follow the owner's rule: the
 * actual amount when it is recorded, otherwise the planned one, both shown plainly.
 */
data class RecipeSheet(
    val title: String,
    val description: String?,
    val stats: String?,
    val ingredients: List<SheetRow>,
    val steps: List<String>,
    val notes: String?,
    val fileName: String,
) {
    companion object {
        private const val MAX_NAME = 60
        private val notAllowed = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
        private val spaces = Regex("""\s+""")

        fun of(recipe: Recipe): RecipeSheet =
            RecipeSheet(
                title = recipe.displayName,
                description = recipe.description.trim().ifEmpty { null },
                stats = listOfNotNull(
                    recipe.servings?.let { "Serves $it" },
                    recipe.weight?.takeIf { !it.isEmpty }?.let { "Makes ${it.format()}" },
                ).joinToString(" · ").ifEmpty { null },
                ingredients = recipe.ingredients.map { line ->
                    val name = if (line.states.isEmpty()) line.ingredientName else "${line.ingredientName}, ${line.stateText}"
                    SheetRow(if (line.optional) "$name (optional)" else name, line.display.primary, line.part)
                },
                steps = recipe.steps.map { it.trim() }.filter { it.isNotEmpty() },
                notes = recipe.notes.trim().ifEmpty { null },
                fileName = fileName(recipe.name),
            )

        /** A file name WhatsApp and every file system accept: "Dal / tadka: v2?" → "Dal tadka v2.pdf". */
        fun fileName(name: String): String {
            val cleaned = name.replace(notAllowed, " ").replace(spaces, " ").trim().take(MAX_NAME).trim()
            return cleaned.ifEmpty { "Recipe" } + ".pdf"
        }
    }
}
