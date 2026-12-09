package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.homecookbook.app.domain.HintIngredient
import com.homecookbook.app.domain.PhraseBook
import com.homecookbook.app.domain.StepText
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

/** The hint strip above the keyboard on the Method page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class MethodHintsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(EditorUiState())

    private val actions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {},
        onMoveLine = { _, _ -> }, onAddNewIngredient = {},
        onStep = { i, text -> state = state.copy(draft = state.draft.copy(steps = StepText.apply(state.draft.steps, i, text).steps)) },
        onRemoveStep = {}, onMoveStep = { _, _ -> }, onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )

    private fun show(steps: List<String> = listOf(""), dark: Boolean = false) {
        state = EditorUiState(
            loading = false,
            page = EditorPage.METHOD,
            draft = EditorDraft(steps = steps),
            phraseBook = PhraseBook(listOf("Heat the ghee, add the cumin."), listOf("Serve hot with")),
            hintIngredients = listOf(HintIngredient("Cumin seeds")),
        )
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                EditorScreen(state, { File("none") }, actions, SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}))
            }
        }
    }

    private fun step(n: Int): SemanticsMatcher = hasSetTextAction() and hasContentDescription("Step $n")

    private fun typeInStep1(text: String) {
        compose.onNode(step(1)).performClick()
        compose.onNode(step(1)).performTextInput(text)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = rootViews().first { it.isShown && it.width > 0 }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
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

    @Test fun `no strip until a step is typed in`() {
        show()
        compose.onNodeWithContentDescription("Hide keyboard").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next: Notes").assertExists()
    }

    @Test fun `typing shows hints and hides Back and Next`() {
        show()
        typeInStep1("Heat the g")
        compose.onNodeWithText("Heat the ghee").assertExists()
        compose.onNodeWithContentDescription("Next: Notes").assertDoesNotExist()
        assertEquals("Heat the g", state.draft.steps[0]) // nothing is added without a tap
        shot("hints-light")
    }

    @Test fun `tapping a hint puts it in the step`() {
        show()
        typeInStep1("Heat the g")
        compose.onNodeWithText("Heat the ghee").performClick()
        compose.waitForIdle()
        assertEquals("Heat the ghee ", state.draft.steps[0])
        compose.onNode(step(1)).assertIsFocused()
    }

    @Test fun `a hint goes in at the cursor, keeping the rest`() {
        show(steps = listOf("add the cu and stir"))
        compose.onNode(step(1)).performClick()
        compose.onNode(step(1)).performTextInputSelection(TextRange(10))
        compose.onNodeWithText("cumin seeds").performClick()
        compose.waitForIdle()
        assertEquals("add the cumin seeds and stir", state.draft.steps[0])
    }

    @Test fun `a hint tapped inside a word replaces the whole word`() {
        show(steps = listOf("Heat the gh"))
        compose.onNode(step(1)).performClick()
        compose.onNode(step(1)).performTextInputSelection(TextRange(10))
        compose.onNodeWithText("Heat the ghee").performClick()
        compose.waitForIdle()
        assertEquals("Heat the ghee ", state.draft.steps[0])
    }

    @Test fun `Enter in the middle puts the cursor at the start of the moved text`() {
        show(steps = listOf("Boil the water add salt"))
        compose.onNode(step(1)).performClick()
        compose.onNode(step(1)).performTextInputSelection(TextRange(14))
        compose.onNode(step(1)).performTextInput("\n")
        compose.waitForIdle()
        assertEquals(listOf("Boil the water", "add salt"), state.draft.steps)
        compose.onNode(step(2)).performTextInput("X")
        compose.waitForIdle()
        assertEquals("Xadd salt", state.draft.steps[1])
    }

    @Test fun `Enter still starts the next step`() {
        show()
        typeInStep1("Boil\n")
        compose.waitForIdle()
        assertEquals(listOf("Boil", ""), state.draft.steps)
    }

    @Test fun `hide keyboard brings back Back and Next`() {
        show()
        typeInStep1("Heat the g")
        compose.onNodeWithContentDescription("Hide keyboard").performClick()
        compose.onNodeWithContentDescription("Hide keyboard").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next: Notes").assertExists()
    }

    @Test fun `dark mode`() {
        show(dark = true)
        typeInStep1("Heat the g")
        compose.onNodeWithText("Heat the ghee").assertExists()
        shot("hints-dark")
    }

    @Config(qualifiers = "w800dp-h230dp-xhdpi")
    @Test fun `sideways with the keyboard up the strip still fits`() {
        show()
        typeInStep1("Heat the g")
        compose.onNodeWithText("Heat the ghee").assertIsDisplayed()
        shot("hints-sideways")
    }
}
