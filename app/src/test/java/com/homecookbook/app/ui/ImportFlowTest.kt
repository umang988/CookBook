package com.homecookbook.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.CookbookApp
import com.homecookbook.app.MainActivity
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.data.importer.ImportFile
import com.homecookbook.app.data.importer.ReadOutcome
import com.homecookbook.app.data.importer.RecipeReader
import com.homecookbook.app.domain.AnswerIngredient
import com.homecookbook.app.domain.ImportAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Import from a photo or PDF through the real app: the + sheet, the file picker, the reading page, the editor
 * with its message, and the recipe page. Gemini is replaced by a reader that answers with a plum cake.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ImportFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<CookbookApp>()
    private val shots = File("build/screenshots").apply { mkdirs() }
    private var shotPrefix = ""

    private val plumCake = ImportAnswer(
        found = true,
        name = "Plum Cake",
        description = "A soft cake with soaked plums.",
        servings = 8,
        steps = listOf("Mix the flour and butter.", "Bake for 40 minutes."),
        ingredients = listOf(
            AnswerIngredient(
                written = "1¼ cups refined flour, sifted twice",
                name = "Refined flour",
                listName = "Refined flour",
                quantity = 1.25,
                unit = "cup",
                extra = "sifted twice",
            ),
        ),
    )

    private class FakeReader(private val answer: ImportAnswer) : RecipeReader {
        var files = 0
        override suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome {
            files++
            return ReadOutcome.Answer(answer)
        }
        override suspend fun checkKey(key: String): ImportFailure? = null
    }

    @Suppress("UNCHECKED_CAST")
    private fun rootViews(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(instance) as List<View>).toList()
    }

    /** Draws every open window (screen, then sheets over a scrim) into one PNG. */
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
        File(shots, "$shotPrefix$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForText(text: String) =
        compose.waitUntilAtLeastOneExists(hasText(text, substring = true), timeoutMillis = 10_000)

    private fun testPhoto(): Uri {
        val file = File(app.cacheDir, "plum-cake.jpg")
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFCC8866.toInt()) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun openImportSheet() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("New recipe"), timeoutMillis = 10_000)
        compose.onNodeWithContentDescription("New recipe").performClick()
        waitForText("Import from a photo or PDF")
    }

    @Test fun `import a recipe from a photo`() = importJourney()

    @Test @Config(qualifiers = "w960dp-h432dp-land-xhdpi")
    fun `import a recipe from a photo with the phone held sideways`() = importJourney(shotPrefix = "land-")

    private fun importJourney(shotPrefix: String = "") {
        this.shotPrefix = shotPrefix
        val reader = FakeReader(plumCake)
        app.container.recipeReader = reader
        app.container.importKey.save("test-key")
        waitForText("Your cookbook is empty")
        openImportSheet()
        shot("import-1-sheet")

        compose.onNodeWithText("Import from a photo or PDF").performClick()
        val activity = compose.activity
        val request = shadowOf(activity).peekNextStartedActivityForResult()
        assertNotNull("the file picker was not opened", request)
        assertEquals("android.intent.action.OPEN_DOCUMENT", request.intent.action)
        shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(testPhoto()))

        // The editor opens on the imported recipe, with the message to check it.
        waitForText("Read from your file. Check everything before cooking.")
        compose.waitUntilAtLeastOneExists(hasText("Plum Cake"), timeoutMillis = 10_000)
        assertEquals(1, reader.files)
        shot("import-2-editor")

        compose.onNodeWithContentDescription("Close").performClick()
        waitForText("1¼ cup")
        waitForText("Refined flour")
        waitForText("Ingredients as written in the file:")
        waitForText("1¼ cups refined flour, sifted twice")
        shot("import-3-recipe")
    }

    @Test fun `without a key the import row opens the AI import page`() {
        waitForText("Your cookbook is empty")
        openImportSheet()
        compose.onNodeWithText("Import from a photo or PDF").performClick()
        waitForText("Open Google AI Studio")
        assertNull("no picker without a key", shadowOf(compose.activity).peekNextStartedActivityForResult())
        compose.onNodeWithText("AI import").assertExists()
        shot("import-4-needs-key")
    }
}
