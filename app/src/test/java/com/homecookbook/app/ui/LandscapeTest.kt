package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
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
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The screens on a phone held sideways: 960 × 432 dp, the moto g35 in landscape. Each layout must use
 * the short, wide screen instead of stretching the portrait one across it. Portrait guards keep the
 * upright layouts as they were.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = LANDSCAPE)
class LandscapeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** A node's bounds on screen in dp, clipped to what shows: a node scrolled out of sight is 0 × 0. */
    private fun SemanticsNodeInteraction.bounds(): Rect {
        val px = fetchSemanticsNode().boundsInRoot
        val d = compose.density.density
        return Rect(px.left / d, px.top / d, px.right / d, px.bottom / d)
    }

    /** [bounds], failing when nothing of the node shows, so a position check can't pass on an empty box. */
    private fun SemanticsNodeInteraction.dp(): Rect =
        bounds().also { assertTrue("${fetchSemanticsNode().config} doesn't show on screen", !it.isEmpty) }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) =
        compose.setContent { CookbookTheme(darkTheme = false) { content() } }

    // --- Home ---

    private val names = listOf("Aloo jeera", "Bhindi", "Chole", "Dal tadka", "Egg curry", "Fish fry")

    private fun home(layout: RecipeLayout) = show {
        HomeScreen(
            state = HomeUiState(
                loading = false,
                recipes = names.mapIndexed { i, name -> RecipeSummary(i + 1L, name, "", null, 2, 3, emptyList(), 0) },
                totalCount = names.size,
                layout = layout,
            ),
            photoFile = { File("none") },
            onQueryChange = {},
            onFilterChange = {},
            onOpenRecipe = {},
            onNewRecipe = {},
            onOpenSettings = {},
        )
    }

    @Test fun `in landscape the recipes show as a grid, even with List chosen`() {
        home(RecipeLayout.LIST)
        val first = compose.onNodeWithText(names[0]).dp()
        // Four or more small tiles side by side, not one card the width of the screen.
        (1..3).forEach { i ->
            assertEquals("${names[i]} should share the first row", first.top, compose.onNodeWithText(names[i]).dp().top, 0.5f)
        }
        assertTrue("a tile is ${first.width} dp wide", first.width <= 240f)
    }

    @Test @Config(qualifiers = PORTRAIT)
    fun `in portrait List still shows one recipe per row`() {
        home(RecipeLayout.LIST)
        assertTrue(compose.onNodeWithText(names[1]).dp().top > compose.onNodeWithText(names[0]).dp().bottom)
    }

    @Test @Config(qualifiers = PORTRAIT)
    fun `in portrait Grid still shows two recipes per row`() {
        home(RecipeLayout.GRID)
        assertEquals(compose.onNodeWithText(names[0]).dp().top, compose.onNodeWithText(names[1]).dp().top, 0.5f)
        assertTrue(compose.onNodeWithText(names[2]).dp().top > compose.onNodeWithText(names[0]).dp().bottom)
    }

    // --- Recipe page ---

    private val chai = Recipe(
        id = 1,
        name = "Masala Chai",
        description = "Strong ginger and cardamom tea.",
        servings = 2,
        ingredients = listOf(
            IngredientLine(1, "Milk", planned = Amount(1.0, MeasureUnit.CUP)),
            IngredientLine(2, "Ginger", planned = Amount(1.0, MeasureUnit.TEASPOON)),
        ),
        steps = listOf("Boil the water with ginger.", "Add milk and tea."),
    )

    private fun detail() = show {
        DetailScreen(recipe = chai, photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> })
    }

    @Test fun `in landscape the photo sits beside the recipe, so the name and ingredients show at once`() {
        detail()
        val title = compose.onNodeWithText("Masala Chai").dp()
        assertTrue("the name starts at ${title.left} dp, not beside the photo", title.left >= 300f)
        assertTrue("the name is ${title.top} dp down", title.top < 120f)
        val milk = compose.onNodeWithText("Milk").dp()
        assertTrue("the first ingredient is ${milk.top} dp down, off a 432 dp screen", milk.bottom < 432f)
    }

    @Test fun `in landscape the recipe buttons stay on the photo, clear of the text`() {
        detail()
        val title = compose.onNodeWithText("Masala Chai").dp()
        listOf("Back", "Share recipe", "Delete recipe", "Edit recipe").forEach { button ->
            val at = compose.onNodeWithContentDescription(button).dp()
            assertTrue("$button ends at ${at.right} dp, over the text that starts at ${title.left} dp", at.right <= title.left)
        }
    }

    @Test @Config(qualifiers = PORTRAIT)
    fun `in portrait the photo stays above the recipe`() {
        detail()
        val title = compose.onNodeWithText("Masala Chai").dp()
        assertTrue(title.left < 40f && title.top >= 300f)
    }

    // --- Editor ---

    private val noActions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )
    private val noSheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    @androidx.compose.runtime.Composable
    private fun Editor(page: EditorPage) =
        EditorScreen(EditorUiState(loading = false, page = page), { File("none") }, noActions, noSheetActions)

    @Test fun `in landscape Back and Next sit in the top bar, off the page`() {
        show { Editor(EditorPage.METHOD) }
        listOf("Back", "Next: Notes").forEach { button ->
            val at = compose.onNodeWithContentDescription(button).dp()
            assertTrue("$button is ${at.top} dp down", at.bottom <= 64f)
        }
    }

    @Test fun `when the keyboard leaves little room the editor page gets all of it`() {
        // Sideways, the keyboard leaves about 110 dp above it.
        show { Box(Modifier.fillMaxWidth().height(110.dp)) { Editor(EditorPage.DETAILS) } }
        compose.onNodeWithContentDescription("Close").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next: Ingredients").assertDoesNotExist()
        assertTrue(compose.onNodeWithText("1 of 4 · Details").dp().top < 30f)
    }

    @Test fun `in landscape the editor page keeps a readable width`() {
        show { Editor(EditorPage.DETAILS) }
        val name = compose.onNode(hasSetTextAction() and hasContentDescription("Recipe name")).dp()
        assertTrue("the name field is ${name.width} dp wide", name.width <= 640f)
    }

    @Test fun `in landscape the ingredient sheet's Add button shows without scrolling`() {
        // Sideways the sheet is taller than the screen; its main button must not be the part that falls off.
        val states = listOf("peeled", "chopped", "finely chopped", "diced", "sliced", "grated", "boiled", "puréed", "mashed")
            .mapIndexed { i, name -> PrepStateRef(i + 1L, name) }
        show {
            EditorScreen(
                EditorUiState(
                    loading = false,
                    page = EditorPage.INGREDIENTS,
                    picker = PickerState(ingredientId = 1, ingredientName = "Potato", plannedQty = "2", plannedUnit = MeasureUnit.PIECE, showActual = true),
                    pickerOptionStates = states,
                ),
                { File("none") }, noActions, noSheetActions,
            )
        }
        // The sheet slides up after it opens; measure once its title shows.
        compose.waitUntil(5_000) { compose.onNodeWithText("Potato").bounds().height > 0f }
        compose.waitForIdle()
        val add = compose.onNodeWithText("Add potato").bounds()
        assertTrue("only ${add.height} dp of the Add button shows", add.height >= 40f)
        assertTrue("the Add button ends ${add.bottom} dp down a 432 dp screen", add.bottom <= 432f)
    }

    @Test @Config(qualifiers = PORTRAIT)
    fun `in portrait Back and Next stay at the bottom`() {
        show { Editor(EditorPage.METHOD) }
        assertTrue(compose.onNodeWithContentDescription("Next: Notes").dp().top > 600f)
    }

    // --- Settings ---

    @Test fun `in landscape settings keep a readable width`() {
        show { SettingsScreen(SettingsUiState(), {}, {}, {}, {}, {}, {}, {}) }
        val list = compose.onNodeWithText("List").dp()
        val grid = compose.onNodeWithText("Grid").dp()
        assertTrue("List to Grid spans ${grid.right - list.left} dp", grid.right - list.left <= 640f)
    }

    @Test fun `settings say that sideways the recipes always show as a grid`() {
        show { SettingsScreen(SettingsUiState(), {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText(SIDEWAYS_NOTE).assertExists()
    }
}

private const val LANDSCAPE = "w960dp-h432dp-land-xhdpi"
private const val PORTRAIT = "w400dp-h860dp-port-xhdpi"
private const val SIDEWAYS_NOTE = "Sideways, recipes always show as a grid."
