package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.EmptyPart
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.IngredientRow
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorDraft
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.PartSheet
import com.homecookbook.app.ui.editor.PartSheetActions
import com.homecookbook.app.ui.editor.SheetActions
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

/** Ingredient parts on the editor's Ingredients page and in the part sheet. Saves parts-*.png to app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-port-xhdpi")
class IngredientPartsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val tapped = mutableListOf<String>()

    private val actions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {},
        onEditLine = { tapped += "line $it" },
        onMoveLine = { from, to ->
            tapped += "move $from to $to"
            // As the view model does it: positions are rows, and a title never moves.
            val rows = IngredientParts.rows(state.draft.ingredients, state.draft.emptyParts).toMutableList()
            if (rows[from] is IngredientRow.Line) rows.add(to, rows.removeAt(from))
            val (lines, empty) = IngredientParts.fromRows(rows)
            state = state.copy(draft = state.draft.copy(ingredients = lines, emptyParts = empty))
        },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
        onNewPart = { tapped += "new part" },
        onEditPart = { tapped += "edit part $it" },
    )
    private val noSheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    private val partActions = PartSheetActions(
        onSave = { tapped += "save $it" },
        onRemove = { tapped += "remove" },
        onDismiss = { tapped += "dismiss" },
    )

    private var state by mutableStateOf(EditorUiState())

    private fun show(draft: EditorDraft, sheet: PartSheet? = null, dark: Boolean = false) {
        state = EditorUiState(loading = false, isNew = false, page = EditorPage.INGREDIENTS, draft = draft, partSheet = sheet)
        compose.setContent {
            CookbookTheme(darkTheme = dark) { EditorScreen(state, { File("none") }, actions, noSheetActions, partActions) }
        }
    }

    private fun openSheet(sheet: PartSheet) {
        state = state.copy(partSheet = sheet)
        compose.waitUntil(5_000) { compose.onAllNodes(inSheet(hasText(if (sheet.row == null) "New part" else "Save"))).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun inSheet(matcher: SemanticsMatcher) = matcher and hasAnyAncestor(isDialog())

    /** A row you can tap to edit a part: the title, not the lines. */
    private val editPartRow = SemanticsMatcher("taps to edit a part") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit part" }

    private fun line(id: Long, name: String, part: String, amount: Amount = Amount.NONE, state: String? = null) =
        IngredientLine(id, name, states = listOfNotNull(state).map { PrepStateRef(id, it) }, planned = amount, part = part)

    // Rows: 0 Pizza sauce, 1 Tomato, 2 Garlic, 3 Dough, 4 Maida.
    private val pizza = EditorDraft(
        name = "Pizza",
        ingredients = listOf(
            line(1, "Tomato", "Pizza sauce", Amount(4.0, MeasureUnit.PIECE), "chopped"),
            line(2, "Garlic", "Pizza sauce"),
            line(3, "Maida", "Dough", Amount(250.0, MeasureUnit.GRAM)),
        ),
    )

    @Test fun `part titles show without a drag handle`() {
        show(pizza)
        compose.onNodeWithText("Pizza sauce").assertExists()
        compose.onNodeWithText("Dough").assertExists()
        compose.onAllNodesWithContentDescription("Drag to reorder").assertCountEquals(3)
        compose.onAllNodes(editPartRow).assertCountEquals(2)
    }

    @Test fun `part titles are headings that still open the part`() {
        show(pizza)
        compose.onAllNodes(isHeading() and editPartRow).assertCountEquals(2)
        compose.onNode(hasText("Dough") and isHeading()).assertExists()
    }

    @Test fun `the dots of a line in a part are 44 dp wide`() {
        show(pizza.copy(ingredients = listOf(line(9, "Olive oil", "")) + pizza.ingredients))
        val d = compose.density.density
        val widths = compose.onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot.width / d }
        // Olive oil has no part and keeps its 42 dp dots; the three lines in parts reach 44 dp.
        assertEquals(42f, widths[0], 0.5f)
        assertTrue(widths.toString(), widths.drop(1).all { it >= 43.5f })
    }

    @Test fun `tapping a part title asks to edit it`() {
        show(pizza)
        compose.onNodeWithText("Dough").performScrollTo().performClick()
        assertEquals(listOf("edit part 3"), tapped)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `a line in a part still opens its own sheet and moves by row`() {
        show(pizza)
        compose.onNodeWithText("Maida").performScrollTo().performClick()
        // Maida is the third line but the fifth row: moving it up puts it above the Dough title, into Pizza sauce.
        compose.onNodeWithText("Maida").performCustomAccessibilityActionWithLabel("Move up")
        assertEquals(listOf("line 2", "move 4 to 3"), tapped)
    }

    /** Drags a line's dots ([handle] counts lines only) by [dy] dp without lifting, one move a frame as a phone delivers them. */
    private fun dragDots(handle: Int, dy: Float) {
        val dots = compose.onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)[handle]
        dots.performTouchInput { down(center) }
        repeat(50) {
            dots.performTouchInput { moveBy(Offset(0f, (dy / 50).dp.toPx())) }
            compose.waitForIdle()
        }
        dots.performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun order() = state.draft.ingredients.map { it.ingredientName to it.part }

    @Test fun `one drag carries a line past a title and on through the next part`() {
        show(pizza)
        // Tomato (row 1) down past Garlic, the Dough title and Maida.
        dragDots(handle = 0, dy = 200f)
        assertEquals(listOf("move 1 to 2", "move 2 to 3", "move 3 to 4"), tapped) // no flipping back and forth
        assertEquals(listOf("Garlic" to "Pizza sauce", "Maida" to "Dough", "Tomato" to "Dough"), order())
    }

    @Test fun `a part's last line dragged down goes past the next title and on`() {
        show(pizza)
        // Garlic (row 2) sits right above the Dough title: the first row it passes is the title.
        dragDots(handle = 1, dy = 200f)
        assertEquals(listOf("move 2 to 3", "move 3 to 4"), tapped)
        assertEquals(listOf("Tomato" to "Pizza sauce", "Maida" to "Dough", "Garlic" to "Dough"), order())
    }

    @Test fun `a part's first line dragged up goes past its own title and on`() {
        show(pizza)
        // Maida (row 4) sits right below the Dough title: up past it, Garlic, Tomato and the Pizza sauce title.
        dragDots(handle = 2, dy = -200f)
        assertEquals(listOf("move 4 to 3", "move 3 to 2", "move 2 to 1", "move 1 to 0"), tapped)
        assertEquals(listOf("Maida" to "", "Tomato" to "Pizza sauce", "Garlic" to "Pizza sauce"), order())
        assertEquals(listOf(EmptyPart("Dough", 3)), state.draft.emptyParts) // its title stays, empty, until the editor closes
    }

    @Test fun `without parts a drag past a taller line goes on and never flips back`() {
        // Salt's long list of prep states wraps over several lines, so its row is much taller than the others.
        val tall = IngredientLine(2, "Salt", states = List(14) { PrepStateRef(it.toLong(), "dry roasted and finely ground") })
        show(EditorDraft(name = "Salad", ingredients = listOf(line(1, "Tomato", ""), tall, line(3, "Onion", ""))))
        val height = { name: String -> compose.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.height }
        assertTrue("Salt's row should be over twice Tomato's", height("Salt") > 2 * height("Tomato"))
        dragDots(handle = 0, dy = 260f)
        assertEquals(listOf("move 0 to 1", "move 1 to 2"), tapped)
        assertEquals(listOf("Salt", "Onion", "Tomato"), state.draft.ingredients.map { it.ingredientName })
    }

    @Test fun `Add part opens the new-part sheet and a quick pick fills the name`() {
        show(pizza)
        compose.onNodeWithText("Add part").performScrollTo().performClick()
        assertEquals(listOf("new part"), tapped)

        openSheet(PartSheet(null, "", 0, null))
        compose.onNode(inSheet(hasText("New part"))).assertExists()
        compose.onNode(inSheet(hasText("Ingredients you add next go under it."))).assertExists()
        compose.onNode(inSheet(hasText("Or tap one"))).assertExists()
        compose.onNode(inSheet(hasText("Toppings"))).performClick()
        compose.onNode(hasSetTextAction() and hasContentDescription("Part name")).assert(hasText("Toppings"))
        compose.onNode(inSheet(hasText("Add part"))).performClick()
        assertEquals(listOf("new part", "save Toppings"), tapped)
    }

    @Test fun `the edit sheet says where the ingredients go`() {
        show(pizza)
        openSheet(PartSheet(3, "Dough", 4, "Pizza sauce"))
        compose.onNode(inSheet(hasText("Remove part takes away only the name. Its 4 ingredients stay and join Pizza sauce, the part above."))).assertExists()
        compose.onNode(hasSetTextAction() and hasContentDescription("Part name")).assert(hasText("Dough"))
        compose.onNode(inSheet(hasText("Save"))).performClick()
        compose.onNode(inSheet(hasText("Remove part"))).performClick()
        assertEquals(listOf("save Dough", "remove"), tapped)

        openSheet(PartSheet(3, "Dough", 1, "Pizza sauce"))
        compose.onNode(inSheet(hasText("Remove part takes away only the name. Its 1 ingredient stays and joins Pizza sauce, the part above."))).assertExists()

        openSheet(PartSheet(0, "Pizza sauce", 1, null))
        compose.onNode(inSheet(hasText("Remove part takes away only the name. Its 1 ingredient stays, without a part."))).assertExists()

        openSheet(PartSheet(0, "Pizza sauce", 2, null))
        compose.onNode(inSheet(hasText("Remove part takes away only the name. Its 2 ingredients stay, without a part."))).assertExists()

        openSheet(PartSheet(5, "Toppings", 0, "Dough"))
        compose.onNode(inSheet(hasText("Remove part takes it away."))).assertExists()
    }

    @Test fun `an empty part shows its hint`() {
        show(pizza.copy(emptyParts = listOf(EmptyPart("Toppings", 3))))
        compose.onNodeWithText("Search below to add ingredients to Toppings.").assertExists()
        compose.onNodeWithText("Search below to add an ingredient.").assertDoesNotExist()
        compose.onNodeWithText("Toppings").performScrollTo().performClick()
        assertEquals(listOf("edit part 5"), tapped)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `an empty part in the middle shows its title without the hint`() {
        // Rows: 0 Pizza sauce, 1 Tomato, 2 Dough, 3 Maida, 4 Toppings, 5 Cheese, 6 Garnish (empty, last).
        show(
            EditorDraft(
                name = "Pizza",
                ingredients = listOf(line(1, "Tomato", "Pizza sauce"), line(2, "Maida", "Dough"), line(3, "Cheese", "Toppings")),
                emptyParts = listOf(EmptyPart("Garnish", 3)),
            ),
        )
        // Maida, Dough's only line, moves up into Pizza sauce: Dough stays, empty, between two parts.
        compose.onNodeWithText("Maida").performCustomAccessibilityActionWithLabel("Move up")
        assertEquals(listOf(EmptyPart("Dough", 2), EmptyPart("Garnish", 3)), state.draft.emptyParts)
        compose.onNodeWithText("Dough").assertExists()
        // New ingredients go to the last part, so only that one asks for them.
        compose.onNodeWithText("Search below to add ingredients to Dough.").assertDoesNotExist()
        compose.onNodeWithText("Search below to add ingredients to Garnish.").assertExists()
    }

    @Test fun `a recipe without parts shows no titles`() {
        show(EditorDraft(name = "Salad", ingredients = listOf(line(1, "Tomato", ""), line(2, "Salt", ""))))
        compose.onAllNodesWithContentDescription("Drag to reorder").assertCountEquals(2)
        compose.onNodeWithText("Add part").assertExists()
        compose.onAllNodes(editPartRow).assertCountEquals(0)
    }

    @Test fun `the green line runs beside a part's lines only`() {
        show(pizza.copy(ingredients = listOf(line(9, "Olive oil", "")) + pizza.ingredients))
        compose.waitForIdle()
        val window = compose.activity.window.decorView
        val page = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888).also { window.draw(Canvas(it)) }
        val d = compose.density.density
        // Just inside the page margin, near the top of the row (clear of the drag dots).
        fun leftEdgeOf(text: String): Int {
            val row = compose.onNodeWithText(text).fetchSemanticsNode().boundsInWindow
            return page.getPixel((21 * d).toInt(), (row.top + 3 * d).toInt())
        }
        assertEquals(android.graphics.Color.WHITE, leftEdgeOf("Olive oil"))
        assertEquals(Accent.GREEN.lightSaved.toInt(), leftEdgeOf("Tomato"))
        assertEquals(Accent.GREEN.lightSaved.toInt(), leftEdgeOf("Maida"))
    }

    // --- the recipe page

    private val shown = mutableListOf<String>()

    private fun showRecipe(recipe: Recipe, dark: Boolean = false) = compose.setContent {
        CookbookTheme(darkTheme = dark) {
            DetailScreen(recipe, photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { i, _ -> shown += "set $i" })
        }
    }

    private val pizzaRecipe = Recipe(
        id = 1, name = "Pizza",
        ingredients = listOf(
            line(1, "Tomato", "Sauce", Amount(4.0, MeasureUnit.PIECE), "chopped"),
            line(2, "Maida", "Dough", Amount(250.0, MeasureUnit.GRAM)),
            line(3, "Salt", "Dough", Amount(0.5, MeasureUnit.TEASPOON)),
        ),
    )

    @Test fun `the recipe page shows parts and opens the tapped line`() {
        showRecipe(pizzaRecipe)
        compose.onNodeWithText("Sauce").performScrollTo().assertExists()
        compose.onNodeWithText("Dough").assertExists()
        compose.onNode(hasText("Sauce") and isHeading()).assertExists()
        compose.onNodeWithText("Salt").performScrollTo().performClick()
        compose.onNode(inSheet(hasText("Salt"))).assertExists()
        compose.onNode(inSheet(hasText("Tomato"))).assertDoesNotExist()
    }

    @Test fun `separate parts with the same name each get a title`() {
        val sauce = { id: Long, name: String -> line(id, name, "Sauce") }
        showRecipe(pizzaRecipe.copy(ingredients = listOf(sauce(1, "Tomato"), line(2, "Maida", "Dough"), sauce(3, "Garlic"))))
        compose.onAllNodesWithText("Sauce").assertCountEquals(2)
        compose.onAllNodesWithText("Dough").assertCountEquals(1)
    }

    @Test fun `recipe page screenshots`() {
        showRecipe(pizzaRecipe)
        compose.onNodeWithText("Salt").performScrollTo()
        shot("parts-recipe")
    }

    @Test fun `recipe page screenshots, dark`() {
        showRecipe(pizzaRecipe, dark = true)
        compose.onNodeWithText("Salt").performScrollTo()
        shot("parts-recipe-dark")
    }

    // --- screenshots

    // Like the mockup: two parts, then the empty Toppings part just added.
    private val pizzaFull = EditorDraft(
        name = "Pizza",
        ingredients = listOf(
            line(1, "Tomato", "Pizza sauce", Amount(4.0, MeasureUnit.PIECE), "chopped"),
            line(2, "Garlic", "Pizza sauce", Amount(4.0, MeasureUnit.CLOVE), "finely chopped"),
            line(3, "Oregano", "Pizza sauce", Amount(1.0, MeasureUnit.TEASPOON), "dried"),
            line(4, "Maida", "Dough", Amount(250.0, MeasureUnit.GRAM)),
            line(5, "Instant yeast", "Dough", Amount(1.0, MeasureUnit.TEASPOON)),
            line(6, "Salt", "Dough", Amount(0.5, MeasureUnit.TEASPOON)),
            line(7, "Warm water", "Dough", Amount(160.0, MeasureUnit.MILLILITRE)),
        ),
        emptyParts = listOf(EmptyPart("Toppings", 7)),
    )

    @Test fun `parts editor screenshot`() {
        show(pizzaFull)
        shot("parts-editor")
    }

    @Test fun `parts editor screenshot, dark`() {
        // A line with no part above the first title: no green line beside it.
        show(pizzaFull.copy(ingredients = listOf(line(9, "Olive oil", "", Amount(2.0, MeasureUnit.TABLESPOON))) + pizzaFull.ingredients, emptyParts = listOf(EmptyPart("Toppings", 8))), dark = true)
        shot("parts-editor-dark")
    }

    @Test fun `new part sheet screenshot`() {
        show(pizzaFull)
        openSheet(PartSheet(null, "", 0, null))
        compose.onNode(inSheet(hasText("Toppings"))).performClick()
        shot("parts-new-sheet")
    }

    @Test fun `edit part sheet screenshot`() {
        show(pizzaFull)
        openSheet(PartSheet(4, "Dough", 4, "Pizza sauce"))
        shot("parts-edit-sheet")
    }

    @Config(qualifiers = "w914dp-h411dp-land-xhdpi")
    @Test fun `parts editor screenshot, sideways`() {
        show(pizzaFull)
        compose.onNodeWithText("Dough").performScrollTo()
        shot("parts-editor-sideways")
    }

    /** Draws every open window (the screen, then a sheet over a scrim) into one PNG. */
    private fun shot(name: String) {
        compose.waitForIdle()
        val views = rootViews().filter { it.isShown && it.width > 0 }
        val main = views.first()
        val bitmap = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        main.draw(canvas)
        views.drop(1).forEach { view ->
            canvas.drawColor(0x73000000)
            val at = IntArray(2).also(view::getLocationOnScreen)
            canvas.save()
            canvas.translate(at[0].toFloat(), at[1].toFloat())
            view.draw(canvas)
            canvas.restore()
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun rootViews(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(instance) as List<View>).toList()
    }
}
