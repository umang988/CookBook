package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.ui.editor.EditorActions
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorScreen
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.PickerState
import com.homecookbook.app.ui.editor.SheetActions
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The ingredient sheet's heading on an upright phone (the moto g35 is about 411 dp wide). Many built-in
 * ingredients carry a long list of other names; the ingredient's own name must still read on one line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-port-xhdpi")
class IngredientSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun SemanticsNodeInteraction.dp(): Rect {
        val px = fetchSemanticsNode().boundsInRoot
        val d = compose.density.density
        return Rect(px.left / d, px.top / d, px.right / d, px.bottom / d)
    }

    private val noActions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )
    private val noSheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private fun sheet(name: String, aliases: List<String>) {
        compose.setContent {
            CookbookTheme(darkTheme = true) {
                EditorScreen(
                    EditorUiState(
                        loading = false,
                        page = EditorPage.INGREDIENTS,
                        picker = PickerState(ingredientId = 1, ingredientName = name, aliases = aliases, plannedUnit = MeasureUnit.PIECE),
                    ),
                    { File("none") }, noActions, noSheetActions,
                )
            }
        }
        // The sheet slides up after it opens; measure once its hint line shows (not the name, which is what's checked).
        compose.waitUntil(5_000) { compose.onNodeWithText(HINT).dp().height > 0f }
        compose.waitForIdle()
    }

    private fun assertNameOnOneLine(name: String, aliases: List<String>) {
        sheet(name, aliases)
        val title = compose.onNodeWithText(name).dp()
        val others = compose.onNodeWithText(aliases.joinToString(" · ")).dp()
        assertTrue("\"$name\" is ${title.width} dp wide and ${title.height} dp tall: squeezed", title.height < 48f && title.width > 120f)
        assertTrue("the other names (${others.width} × ${others.height} dp) don't show", others.width > 0f && others.height > 0f)
        assertTrue("the other names start at ${others.top} dp, over the name that ends at ${title.bottom} dp", others.top >= title.bottom - 1f)
    }

    @Test fun `coriander's name reads on one line beside its six other names`() =
        assertNameOnOneLine("Coriander leaves", listOf("hara dhania", "dhania", "dhaniya", "cilantro", "chinese parsley", "kothmir"))

    @Test fun `the longest list of other names still leaves the name on one line`() =
        assertNameOnOneLine(
            "Dried red chilli",
            listOf("sukhi lal mirch", "sabut lal mirch", "dried red chili", "red chilli", "suka lal marcha", "akha lal marcha"),
        )

    @Test fun `an ingredient with no other names shows just its name`() {
        sheet("Salt", emptyList())
        val title = compose.onNodeWithText("Salt").dp()
        assertTrue(title.height in 1f..48f)
    }
}

private const val HINT = "Tap how it's prepared and how much"
