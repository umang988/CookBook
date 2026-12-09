package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.homecookbook.app.domain.IngredientOption
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.IngredientChip
import com.homecookbook.app.ui.editor.SheetActions
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Ingredients are found by searching: nothing is listed until a name is typed, and a long search asks for more letters. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class IngredientChipsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val actions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {},
        onMoveLine = { _, _ -> }, onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )

    private fun chips(vararg names: String) =
        names.mapIndexed { i, name -> IngredientChip(IngredientOption(i.toLong(), name, emptyList(), "vegetable", emptyList()), added = false) }

    private fun show(search: String, chips: List<IngredientChip>, moreChips: Int = 0) = compose.setContent {
        CookbookTheme {
            EditorScreen(
                EditorUiState(loading = false, page = EditorPage.INGREDIENTS, search = search, chips = chips, moreChips = moreChips),
                { File("none") },
                actions,
                SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
            )
        }
    }

    @Test fun `before typing there is only a hint, no list to browse`() {
        show(search = "", chips = emptyList())
        compose.onNodeWithText("Type a name, e.g. tomato, jeera, paneer").assertExists()
        compose.onNodeWithText("Vegetables").assertDoesNotExist()
        compose.onNodeWithText("Show more", substring = true).assertDoesNotExist()
    }

    @Test fun `typing shows the matches and hides the hint`() {
        show(search = "veg", chips = chips("Veg 001", "Veg 002"))
        compose.onNodeWithText("Veg 001").assertExists()
        compose.onNodeWithText("Veg 002").assertExists()
        compose.onNodeWithText("Type a name", substring = true).assertDoesNotExist()
    }

    @Test fun `a long search asks to keep typing`() {
        show(search = "v", chips = chips("Veg 001", "Veg 002"), moreChips = 140)
        compose.onNodeWithText("140 more — keep typing to narrow down").assertExists()
    }

    @Test fun `nothing extra when every match is shown`() {
        show(search = "veg", chips = chips("Veg 001", "Veg 002"))
        compose.onNodeWithText("keep typing", substring = true).assertDoesNotExist()
    }
}
