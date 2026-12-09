package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.PickerState
import com.homecookbook.app.ui.editor.SheetActions
import com.homecookbook.app.ui.home.HomeScreen
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Owner: no "guesses" / "perfect" marks anywhere; both amounts still show (actual, with planned under it). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class NoGuessMarksTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun assertNoText(vararg words: String) {
        for (word in words) {
            val found = compose.onAllNodes(hasText(word, substring = true, ignoreCase = true), useUnmergedTree = true)
                .fetchSemanticsNodes()
            if (found.isNotEmpty()) throw AssertionError("“$word” is on screen: ${found.map { it.config }}")
        }
    }

    // --- Home ---

    /** A recipe card on Home (no actual amounts recorded, like most on the owner's phone). */
    private fun summary(id: Long, name: String, servings: Int?, ingredients: Int) =
        RecipeSummary(id, name, "", null, servings, ingredients, emptyList(), 0)

    private fun showHome(recipes: List<RecipeSummary>, layout: RecipeLayout) = compose.setContent {
        CookbookTheme {
            HomeScreen(
                state = HomeUiState(loading = false, recipes = recipes, totalCount = recipes.size, layout = layout),
                photoFile = { File("none") },
                onQueryChange = {},
                onFilterChange = {},
                onOpenRecipe = {},
                onNewRecipe = {},
                onOpenSettings = {},
            )
        }
    }

    @Test fun `home shows only All and Favourites tabs and a plain count`() {
        showHome(listOf(summary(1, "Rajma", 4, 6), summary(2, "Chai", null, 3)), RecipeLayout.LIST)
        compose.onNodeWithText("All").assertExists()
        compose.onNodeWithText("Favourites").assertExists()
        compose.onNodeWithText("2 recipes").assertExists()
        assertNoText("Still perfecting", "perfect")
    }

    @Test fun `list cards show servings and ingredients, never guesses`() {
        showHome(listOf(summary(1, "Rajma", 4, 6)), RecipeLayout.LIST)
        compose.onNodeWithText("SERVES 4 · 6 INGREDIENTS").assertExists()
        assertNoText("guess")
    }

    @Test fun `grid cards show servings, or the ingredient count without servings, never guesses`() {
        showHome(listOf(summary(1, "Rajma", 2, 6), summary(2, "Chai", null, 3)), RecipeLayout.GRID)
        compose.onNodeWithText("SERVES 2").assertExists()
        compose.onNodeWithText("3 INGREDIENTS").assertExists()
        assertNoText("guess")
    }

    @Test fun `a grid card with one ingredient says INGREDIENT, not INGREDIENTS`() {
        showHome(listOf(summary(1, "Paneer butter masala", null, 1)), RecipeLayout.GRID)
        compose.onNodeWithText("1 INGREDIENT").assertExists()
    }

    // --- Recipe page ---

    private fun showRecipe(recipe: Recipe) = compose.setContent {
        CookbookTheme {
            DetailScreen(recipe = recipe, photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> })
        }
    }

    @Test fun `with no servings or weight the stats row leaves no empty band`() {
        // The guess stat used to fill this row; with nothing to show, its 12 dp top gap must go too.
        val potato = listOf(IngredientLine(1, "Potato", planned = Amount(2.0, MeasureUnit.PIECE)))
        var recipe by mutableStateOf(Recipe(id = 1, name = "Aloo", servings = 2, ingredients = potato))
        compose.setContent {
            CookbookTheme {
                DetailScreen(recipe = recipe, photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> })
            }
        }
        fun gap() = compose.onNodeWithText("INGREDIENTS", useUnmergedTree = true).getUnclippedBoundsInRoot().top -
            compose.onNodeWithText("Aloo", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom
        val withServings = gap()
        val statHeight = compose.onNodeWithText("Serves 2", useUnmergedTree = true).getUnclippedBoundsInRoot().height
        recipe = recipe.copy(servings = null)
        compose.waitForIdle()
        assertEquals((withServings - statHeight - 12.dp).value, gap().value, 1.5f)
    }

    @Test fun `recipe page shows both amounts plainly and no guess or final stat`() {
        showRecipe(
            Recipe(
                id = 1, name = "Aloo", servings = 2,
                ingredients = listOf(
                    IngredientLine(1, "Potato", planned = Amount(2.0, MeasureUnit.PIECE)),
                    IngredientLine(2, "Cumin", planned = Amount(1.0, MeasureUnit.TEASPOON), actual = Amount(5.0, MeasureUnit.GRAM)),
                ),
            ),
        )
        compose.onNodeWithText("2 pcs", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("5 g", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("planned 1 tsp", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Serves 2", useUnmergedTree = true).assertExists()
        assertNoText("~", "guess", "All amounts final")
    }

    @Test fun `recipe page with no ingredients shows only its servings stat`() {
        showRecipe(Recipe(id = 1, name = "Aloo", servings = 2))
        compose.onNodeWithText("Serves 2", useUnmergedTree = true).assertExists()
        assertNoText("guess", "final")
    }

    // --- Ingredient sheet ---

    @Test fun `ingredient sheet asks How much without mentioning guesses`() {
        val noActions = EditorActions(
            onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
            onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
            onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
            onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
            onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
        )
        compose.setContent {
            CookbookTheme {
                EditorScreen(
                    EditorUiState(
                        loading = false,
                        page = EditorPage.INGREDIENTS,
                        picker = PickerState(ingredientId = 1, ingredientName = "Potato", plannedQty = "2", plannedUnit = MeasureUnit.PIECE),
                    ),
                    { File("none") }, noActions, SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
                )
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("How much", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("How much?").assertExists()
        assertNoText("guess")
    }
}
