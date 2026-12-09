package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.detail.DetailScreen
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class VideoLinkScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun showRecipe(videoUrl: String, onOpenVideo: (String) -> Unit = {}) = compose.setContent {
        CookbookTheme {
            DetailScreen(
                recipe = Recipe(name = "Chole", videoUrl = videoUrl),
                photoFile = { File("none") },
                onBack = {},
                onEdit = {},
                onDelete = {},
                onSetActual = { _, _ -> },
                onOpenVideo = onOpenVideo,
            )
        }
    }

    @Test fun `a YouTube link shows a button that opens the full address`() {
        var opened: String? = null
        showRecipe("youtu.be/abc123") { opened = it }
        compose.onNodeWithText("Watch on YouTube").performClick()
        assertEquals("https://youtu.be/abc123", opened)
    }

    @Test fun `another site's link is offered as a plain video`() {
        showRecipe("https://www.instagram.com/reel/abc")
        compose.onNodeWithText("Watch the video").assertExists()
    }

    @Test fun `no button without a usable link`() {
        showRecipe("")
        compose.onNodeWithText("Watch on YouTube").assertDoesNotExist()
        compose.onNodeWithText("Watch the video").assertDoesNotExist()
    }

    @Test fun `no button when the text isn't a link`() {
        showRecipe("chole recipe")
        compose.onNodeWithText("Watch on YouTube").assertDoesNotExist()
        compose.onNodeWithText("Watch the video").assertDoesNotExist()
    }

    // --- editor

    private val noActions = EditorActions(
        onClose = {}, onGoTo = {}, onNext = {}, onBack = {}, onFinish = {}, onName = {}, onDescription = {},
        onServings = {}, onWeight = {}, onWeightUnit = {}, onPickPhotos = {}, onTakePhoto = {}, onRemovePhoto = {},
        onMakeCover = {}, onSearch = {}, onPick = {}, onEditLine = {}, onMoveLine = { _, _ -> },
        onAddNewIngredient = {}, onStep = { _, _ -> }, onRemoveStep = {}, onMoveStep = { _, _ -> },
        onStepFocusHandled = {}, onNotes = {}, onVideoUrl = {}, onMessageShown = {},
    )
    private val noSheetActions = SheetActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private fun showEditor(videoUrl: String) = compose.setContent {
        CookbookTheme {
            EditorScreen(
                EditorUiState(loading = false, page = EditorPage.DETAILS, draft = EditorDraft(name = "Chole", videoUrl = videoUrl)),
                { File("none") },
                noActions,
                noSheetActions,
            )
        }
    }

    @Test fun `the editor warns when the text isn't a link`() {
        showEditor("chole recipe")
        compose.onNodeWithText("This doesn't look like a web link").assertExists()
    }

    @Test fun `the editor stays quiet for a good link`() {
        showEditor("https://youtu.be/abc123")
        compose.onNodeWithText("This doesn't look like a web link").assertDoesNotExist()
    }
}
