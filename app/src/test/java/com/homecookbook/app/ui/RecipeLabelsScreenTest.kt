package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.Meal
import com.homecookbook.app.domain.RecipeLabels
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorDraft
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.SheetActions
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Labels in the editor, on Home and on the recipe page. Also saves screenshots to app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class RecipeLabelsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // --- editor

    private val tapped = mutableListOf<Any>()

    private val actions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
        onPickDiet = { tapped += it }, onToggleMeal = { tapped += it }, onToggleCourse = { tapped += it },
        onToggleMainIngredient = { tapped += "main:$it" }, onAddMainIngredient = { tapped += "new:$it" },
    )
    private val noSheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private fun showEditor(draft: EditorDraft, choices: List<String> = com.homecookbook.app.domain.MainIngredients.builtIn, dark: Boolean = false) =
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                EditorScreen(
                    EditorUiState(loading = false, isNew = false, page = EditorPage.DETAILS, draft = draft, mainIngredientChoices = choices),
                    { File("none") },
                    actions,
                    noSheetActions,
                )
            }
        }

    @Test fun `tapping chips in the editor sends the label`() {
        showEditor(EditorDraft(name = "Poha"))
        compose.onNodeWithText("Non-veg").performScrollTo().performClick()
        compose.onNodeWithText("Breakfast").performScrollTo().performClick()
        compose.onNodeWithText("Main course").performScrollTo().performClick()
        compose.onNodeWithText("Rice").performScrollTo().performClick()
        assertEquals(listOf(Diet.NON_VEG, Meal.BREAKFAST, Course.MAIN_COURSE, "main:Rice"), tapped)
    }

    @Test fun `picked labels show as chosen`() {
        showEditor(EditorDraft(name = "Poha", labels = RecipeLabels(diet = Diet.VEG, meals = listOf(Meal.BREAKFAST), mainIngredients = listOf("Rice"))))
        compose.onNodeWithText("Veg").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Breakfast").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Lunch").performScrollTo().assertIsNotSelected()
        compose.onNodeWithText("Rice").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Picked from the ingredients", substring = true).assertDoesNotExist()
    }

    @Test fun `with nothing picked, veg or non-veg comes from the ingredients and says so`() {
        val lines = listOf(IngredientLine(1, "Egg", nonVeg = true), IngredientLine(2, "Onion"))
        showEditor(EditorDraft(name = "Egg curry", ingredients = lines))
        compose.onNodeWithText("Non-veg").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Veg").assertIsNotSelected()
        compose.onNodeWithText("Picked from the ingredients", substring = true).assertExists()
    }

    @Test fun `a main ingredient picked in another letter case shows once, as chosen`() {
        showEditor(EditorDraft(name = "Mushroom masala", labels = RecipeLabels(mainIngredients = listOf("mushroom"))), choices = com.homecookbook.app.domain.MainIngredients.builtIn + "Mushroom")
        compose.onAllNodesWithText("mushroom", ignoreCase = true).assertCountEquals(1)
        compose.onNodeWithText("mushroom", ignoreCase = true).performScrollTo().assertIsSelected()
    }

    @Test fun `a new main ingredient can be typed and added`() {
        showEditor(EditorDraft(name = "Soya pulao"), choices = com.homecookbook.app.domain.MainIngredients.builtIn + "Soya chunks")
        compose.onNodeWithText("Soya chunks").performScrollTo().assertExists()
        compose.onNodeWithText("+ new").performScrollTo().performClick()
        val field = compose.onNode(hasSetTextAction() and hasContentDescription("New main ingredient, e.g. mushroom"))
        field.assertIsFocused() // the keyboard opens straight away
        field.performTextInput("Mushroom")
        field.performImeAction() // the keyboard's Done key adds it
        assertEquals(listOf("new:Mushroom"), tapped)
        field.assertDoesNotExist()
    }

    private val tikkaDraft = EditorDraft(
        name = "Paneer tikka",
        servings = 4,
        ingredients = listOf(IngredientLine(1, "Paneer")),
        labels = RecipeLabels(meals = listOf(Meal.DINNER), courses = listOf(Course.STARTER), mainIngredients = listOf("Paneer")),
    )

    @Test fun `editor labels screenshot`() {
        showEditor(tikkaDraft)
        compose.onNodeWithText("Main ingredient").performScrollTo()
        shot("labels-editor")
    }

    @Test fun `editor labels screenshot, dark`() {
        showEditor(tikkaDraft, dark = true)
        compose.onNodeWithText("Main ingredient").performScrollTo()
        shot("labels-editor-dark")
    }

    // --- home

    private val dinnerChoices = listOf(
        com.homecookbook.app.domain.LabelChoice("lunch", "Lunch", 2),
        com.homecookbook.app.domain.LabelChoice("dinner", "Dinner", 3),
    )

    private fun homeState(
        chosenMeal: String? = null,
        recipes: List<com.homecookbook.app.domain.RecipeSummary> = listOf(
            com.homecookbook.app.domain.RecipeSummary(1, "Dal tadka", "", null, 4, 6, emptyList(), 0, labels = RecipeLabels(diet = Diet.VEG)),
            com.homecookbook.app.domain.RecipeSummary(2, "Egg curry", "", null, 2, 5, emptyList(), 0, labels = RecipeLabels(diet = Diet.NON_VEG)),
        ),
    ) = com.homecookbook.app.ui.home.HomeUiState(
        loading = false,
        recipes = recipes,
        totalCount = 2,
        labels = if (chosenMeal == null) com.homecookbook.app.domain.LabelFilter()
        else com.homecookbook.app.domain.LabelFilter().with(com.homecookbook.app.domain.LabelGroup.MEAL, chosenMeal.lowercase()),
        labelChips = com.homecookbook.app.domain.LabelGroup.entries.map { group ->
            com.homecookbook.app.ui.home.LabelChip(
                group,
                chosenLabel = if (group == com.homecookbook.app.domain.LabelGroup.MEAL) chosenMeal else null,
                choices = if (group == com.homecookbook.app.domain.LabelGroup.MEAL) dinnerChoices else emptyList(),
            )
        },
    )

    private fun showHome(state: com.homecookbook.app.ui.home.HomeUiState, dark: Boolean = false) = compose.setContent {
        CookbookTheme(darkTheme = dark) {
            com.homecookbook.app.ui.home.HomeScreen(
                state = state,
                photoFile = { File("none") }, onQueryChange = {}, onFilterChange = {}, onOpenRecipe = {}, onNewRecipe = {},
                onOpenSettings = {},
                onLabelChange = { group, key -> tapped += "$group=$key" },
                onClearLabels = { tapped += "clear" },
            )
        }
    }

    @Test fun `home has the four label chips in the order asked for`() {
        showHome(homeState())
        val lefts = listOf("Veg / Non-veg", "Meal", "Course", "Main ingredient").map {
            compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.left
        }
        assertEquals(lefts.sorted(), lefts)
        compose.onNodeWithContentDescription("Clear filters").assertDoesNotExist()
    }

    @Test fun `a chip's menu lists choices with counts, and picking one filters`() {
        showHome(homeState())
        compose.onNodeWithText("Meal").performClick()
        compose.onNodeWithText("Dinner").assertExists()
        compose.onNodeWithText("3").assertExists()
        compose.onNodeWithText("Dinner").performClick()
        assertEquals(listOf("MEAL=dinner"), tapped)
    }

    @Test fun `a chosen chip names its choice, its menu clears it, and the round x clears all`() {
        showHome(homeState(chosenMeal = "Dinner"))
        compose.onNodeWithText("Meal").assertDoesNotExist()
        compose.onNodeWithText("Dinner").performClick()
        compose.onNodeWithText("Any meal").performClick()
        compose.onNodeWithContentDescription("Clear filters").performClick()
        assertEquals(listOf("MEAL=null", "clear"), tapped)
    }

    @Test fun `a group with nothing labelled yet says how to label`() {
        showHome(homeState())
        compose.onNodeWithText("Course").performClick()
        compose.onNodeWithText("have a course yet", substring = true).assertExists()
    }

    @Test fun `cards show the veg or non-veg mark`() {
        showHome(homeState())
        compose.onNodeWithContentDescription("Veg").assertExists()
        compose.onNodeWithContentDescription("Non-veg").assertExists()
    }

    @Test fun `filters that hide everything say so and offer clearing`() {
        showHome(homeState(chosenMeal = "Dinner", recipes = emptyList()))
        compose.onNodeWithText("No recipes match these filters.").assertExists()
        compose.onNodeWithText("Clear filters").performClick()
        assertEquals(listOf("clear"), tapped)
    }

    @Test fun `home labels screenshot`() {
        showHome(homeState(chosenMeal = "Dinner"))
        shot("labels-home")
    }

    /** Draws the newest extra window (an open menu) on top of the screen, where it sits on the phone. */
    private fun shotWithPopup(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val names = global.getMethod("getViewRootNames").invoke(instance) as Array<String>
        val popup = names.map { global.getMethod("getRootView", String::class.java).invoke(instance, it) as android.view.View }
            .lastOrNull { it !== root }
        if (popup != null) {
            val at = IntArray(2).also { popup.getLocationOnScreen(it) }
            canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); popup.draw(canvas); canvas.restore()
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `home labels menu screenshot, dark`() {
        showHome(homeState(), dark = true)
        compose.onNodeWithText("Meal").performClick()
        shotWithPopup("labels-home-menu-dark")
    }

    // --- recipe page

    private fun showRecipe(recipe: com.homecookbook.app.domain.Recipe) = compose.setContent {
        CookbookTheme {
            com.homecookbook.app.ui.detail.DetailScreen(
                recipe = recipe,
                photoFile = { File("none") },
                onBack = {},
                onEdit = {},
                onDelete = {},
                onSetActual = { _, _ -> },
            )
        }
    }

    @Test fun `the recipe page shows the mark and the labels`() {
        showRecipe(
            com.homecookbook.app.domain.Recipe(
                name = "Kanda poha",
                ingredients = listOf(IngredientLine(1, "Poha")),
                labels = RecipeLabels(meals = listOf(Meal.BREAKFAST), courses = listOf(Course.MAIN_COURSE), mainIngredients = listOf("Rice")),
            ),
        )
        compose.onNodeWithContentDescription("Veg").assertExists()
        compose.onNodeWithText("Breakfast · Main course · Rice").assertExists()
        shot("labels-recipe")
    }

    @Test fun `a recipe with nothing to go on shows no mark`() {
        showRecipe(com.homecookbook.app.domain.Recipe(name = "Untitled"))
        compose.onNodeWithContentDescription("Veg").assertDoesNotExist()
        compose.onNodeWithContentDescription("Non-veg").assertDoesNotExist()
    }
}
