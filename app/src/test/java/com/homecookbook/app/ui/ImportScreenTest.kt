package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.ui.home.HomeScreen
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.importer.ImportScreen
import com.homecookbook.app.ui.importer.ImportUiState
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ImportScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private fun shot(name: String, withPopup: Boolean = false) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)
        if (withPopup) {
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
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun home(empty: Boolean = false, dark: Boolean = false) = compose.setContent {
        CookbookTheme(darkTheme = dark) {
            HomeScreen(
                state = HomeUiState(loading = false, totalCount = if (empty) 0 else 1),
                photoFile = { File("none") }, onQueryChange = {}, onFilterChange = {}, onOpenRecipe = {},
                onNewRecipe = { calls += "new" }, onOpenSettings = {}, onImport = { calls += "import" },
            )
        }
    }

    @Test fun `plus opens the sheet with both choices`() {
        home()
        compose.onNodeWithContentDescription("New recipe").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("New recipe").assertIsDisplayed()
        compose.onNodeWithText("Type it in").assertIsDisplayed()
        compose.onNodeWithText("Import from a photo or PDF").assertIsDisplayed()
        shot("import-sheet", withPopup = true)
    }

    @Test fun `Type it in calls onNewRecipe and closes the sheet`() {
        home()
        compose.onNodeWithContentDescription("New recipe").performClick()
        compose.onNodeWithText("Type it in").performClick()
        compose.waitForIdle()
        assertEquals(listOf("new"), calls)
        compose.onAllNodesWithText("Type it in").assertCountEquals(0)
    }

    @Test fun `Import calls onImport`() {
        home()
        compose.onNodeWithContentDescription("New recipe").performClick()
        compose.onNodeWithText("Import from a photo or PDF").performClick()
        compose.waitForIdle()
        assertEquals(listOf("import"), calls)
    }

    @Test fun `Add your first recipe opens the same sheet`() {
        home(empty = true)
        compose.onNodeWithText("Add your first recipe").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Import from a photo or PDF").assertIsDisplayed()
        assertTrue(calls.isEmpty())
    }

    private var current by mutableStateOf<ImportUiState>(ImportUiState.Reading)

    private fun page(state: ImportUiState, isPdf: Boolean = false, dark: Boolean = false) {
        current = state
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                ImportScreen(
                    state = current,
                    preview = Uri.parse("content://test/file"),
                    isPdf = isPdf,
                    onCancel = { calls += "cancel" },
                    onRetry = { calls += "retry" },
                    onChooseAnother = { calls += "another" },
                    onOpenAiImport = { calls += "ai" },
                    onTypeItIn = { calls += "type" },
                )
            }
        }
    }

    @Test fun `reading page copy and Cancel`() {
        page(ImportUiState.Reading)
        compose.onNodeWithText("Reading your recipe…").assertIsDisplayed()
        compose.onNodeWithText("This can take up to half a minute.").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(listOf("cancel"), calls)
        shot("import-reading")
    }

    @Test fun `a PDF shows the PDF label`() {
        page(ImportUiState.Reading, isPdf = true)
        compose.onNodeWithText("PDF").assertIsDisplayed()
    }

    @Test fun `Back and the title are on one line`() {
        page(ImportUiState.Failed(ImportFailure.LIMIT))
        compose.waitForIdle()
        val back = compose.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("Import").getUnclippedBoundsInRoot()
        val middle = (title.top + title.bottom) / 2
        assertTrue(title.left >= back.right)
        assertTrue(middle > back.top && middle < back.bottom)
    }

    private val shown = mapOf(
        ImportFailure.NO_INTERNET to "No internet. Import needs a connection; the rest of the app works without one.",
        ImportFailure.LIMIT to "Google's free limit is used up for now. Try again later or tomorrow.",
        ImportFailure.KEY_REFUSED to "Google didn't accept your key.",
        ImportFailure.NO_KEY to "Google didn't accept your key.",
        ImportFailure.NO_RECIPE to "Couldn't find a recipe in this file.",
        ImportFailure.TOO_BIG to "This file is too big to send (max 14 MB).",
        ImportFailure.UNREADABLE_FILE to "Couldn't open this file.",
        ImportFailure.NEEDS_UPDATE to "Import needs an app update.",
        ImportFailure.REFUSED to "Google wouldn't read this recipe. You can type it in instead.",
        ImportFailure.OTHER to "Something went wrong reading the file. Try again.",
    )

    @Test fun `each failure shows its copy and the two buttons`() {
        page(ImportUiState.Reading)
        assertEquals(ImportFailure.entries.toSet(), shown.keys)
        shown.forEach { (failure, copy) ->
            current = ImportUiState.Failed(failure)
            compose.waitForIdle()
            compose.onNodeWithText(copy).assertIsDisplayed()
            compose.onNodeWithText("Try again").assertIsDisplayed()
            compose.onNodeWithText("Choose another file").assertIsDisplayed()
            val ai = failure == ImportFailure.KEY_REFUSED || failure == ImportFailure.NO_KEY
            compose.onAllNodesWithText("Open AI import").assertCountEquals(if (ai) 1 else 0)
            compose.onAllNodesWithText("Type it in").assertCountEquals(if (failure == ImportFailure.REFUSED) 1 else 0)
        }
    }

    @Test fun `failure buttons call back`() {
        page(ImportUiState.Failed(ImportFailure.REFUSED))
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Choose another file").performClick()
        compose.onNodeWithText("Type it in").performClick()
        current = ImportUiState.Failed(ImportFailure.KEY_REFUSED)
        compose.waitForIdle()
        compose.onNodeWithText("Open AI import").performClick()
        assertEquals(listOf("retry", "another", "type", "ai"), calls)
    }

    @Test fun `limit failure screenshot, dark`() {
        page(ImportUiState.Failed(ImportFailure.LIMIT), dark = true)
        shot("import-failed-limit-dark")
    }
}
