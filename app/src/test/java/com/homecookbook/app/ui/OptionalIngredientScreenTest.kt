package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorDraft
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.PickerState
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

/** The Optional checkbox in the ingredient sheet and where "optional" then shows. Saves optional-*.png to app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-port-xhdpi")
class OptionalIngredientScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var toggles = 0

    private val actions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )
    private val sheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, onToggleOptional = { toggles++ })

    private val roasted = PrepStateRef(1, "roasted")
    private val cashews = IngredientLine(1, "Cashews", listOf(roasted), Amount(50.0, MeasureUnit.GRAM), optional = true)
    private val salt = IngredientLine(2, "Salt", planned = Amount(1.0, MeasureUnit.TEASPOON))

    private fun editor(draft: EditorDraft = EditorDraft(), picker: PickerState? = null, dark: Boolean = false) {
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                EditorScreen(
                    EditorUiState(loading = false, page = EditorPage.INGREDIENTS, draft = draft, picker = picker),
                    { File("none") }, actions, sheetActions,
                )
            }
        }
        compose.waitForIdle()
    }

    private fun picker(optional: Boolean) = PickerState(
        ingredientId = 1, ingredientName = "Cashews", plannedQty = "2", plannedUnit = MeasureUnit.PIECE, optional = optional,
    )

    @Test fun `the sheet has an Optional checkbox that toggles`() {
        editor(picker = picker(optional = false))
        compose.onNodeWithText("Optional").assertIsDisplayed().assertIsOff()
        compose.onNodeWithText("2 pcs").assertIsDisplayed()
        compose.onNodeWithText("Optional").performClick()
        assertEquals(1, toggles)
    }

    @Test fun `a ticked sheet says optional in its summary`() {
        editor(picker = picker(optional = true))
        compose.onNodeWithText("Optional").assertIsOn()
        compose.onNodeWithText("2 pcs · optional").assertIsDisplayed()
        shot("optional-sheet")
    }

    @Test fun `a ticked sheet, dark`() {
        editor(picker = picker(optional = true), dark = true)
        compose.onNodeWithText("Optional").assertIsOn()
        shot("optional-sheet-dark")
    }

    @Test fun `the editor list shows optional under the name`() {
        editor(EditorDraft(ingredients = listOf(cashews, salt)))
        compose.onNodeWithText("roasted · optional").assertIsDisplayed()
        compose.onAllNodesWithText("optional", substring = true).assertCountEquals(1)
        shot("optional-editor")
    }

    private fun recipePage(dark: Boolean = false) {
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                DetailScreen(
                    Recipe(id = 1, name = "Kheer", ingredients = listOf(cashews, salt)),
                    photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> },
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun `the recipe page shows optional under the name`() {
        recipePage()
        compose.onNodeWithText("roasted · optional").assertIsDisplayed()
        compose.onAllNodesWithText("optional", substring = true).assertCountEquals(1)
        shot("optional-recipe")
        compose.onNodeWithText("Cashews").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("roasted · optional").assertCountEquals(2) // the row and the actual-amount sheet
    }

    @Test fun `the recipe page, dark`() {
        recipePage(dark = true)
        compose.onNodeWithText("roasted · optional").assertIsDisplayed()
        shot("optional-recipe-dark")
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
