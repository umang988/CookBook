package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.homecookbook.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Walks the main journey through the real app — the four-page editor, the ingredient sheet, autosave on
 * Finish, recording an actual amount, the grid layout — and saves screenshots to app/build/screenshots.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class AppFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val shots = File("build/screenshots").apply { mkdirs() }

    /** Put before each screenshot's name, so the sideways run doesn't overwrite the upright one. */
    private var shotPrefix = ""

    /** Draws every open window (screen, then dialogs and sheets over a scrim) into one PNG. */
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

    /** How light the screen's background is (0 = black, 1 = white), read from the left margin halfway down. */
    private fun backgroundLuminance(): Float {
        val main = rootViews().first { it.isShown && it.width > 0 }
        val bitmap = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
        main.draw(Canvas(bitmap))
        return android.graphics.Color.luminance(bitmap.getPixel(4, main.height / 2))
    }

    @Suppress("UNCHECKED_CAST")
    private fun rootViews(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(instance) as List<View>).toList()
    }

    private fun waitForText(text: String) =
        compose.waitUntilAtLeastOneExists(hasText(text, substring = true), timeoutMillis = 10_000)

    private fun waitForGone(text: String) =
        compose.waitUntilDoesNotExist(hasText(text, substring = true), timeoutMillis = 10_000)

    private fun field(description: String): SemanticsMatcher = hasSetTextAction() and hasContentDescription(description)

    /** Waits for the button first: right after a tap opens a page, its buttons can be missing for a frame or two. */
    private fun tapDescription(description: String) {
        compose.waitUntilAtLeastOneExists(hasContentDescription(description), timeoutMillis = 10_000)
        compose.onNodeWithContentDescription(description).scrollIfInList().performClick()
    }

    /** Scrolls a node into view when it sits in a scrolling page; fixed buttons (Next, Back) are left alone. */
    private fun SemanticsNodeInteraction.scrollIfInList(): SemanticsNodeInteraction =
        apply { runCatching { performScrollTo() } }

    /** Taps [text] inside the open dialog (the screen behind may have a button with the same words). */
    private fun tapInDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()

    private fun tap(text: String) {
        bringIntoTree(text)
        compose.onNodeWithText(text).scrollIfInList().performClick()
    }

    /** A lazy list only builds the rows on screen; scroll each list until a row with [text] exists. */
    private fun bringIntoTree(text: String) {
        fun present() = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        if (present()) return
        val lists = compose.onAllNodes(hasScrollToNodeAction())
        for (i in lists.fetchSemanticsNodes().indices) {
            runCatching { lists[i].performScrollToNode(hasText(text)) }
            if (present()) return
        }
    }

    /** In the open ingredient sheet: prepared states in order, a quick amount, then the add button. */
    private fun fillSheet(states: List<String>, amount: String) {
        waitForText("How is it prepared?")
        states.forEach(::tap)
        tap(amount)
    }

    private fun confirmSheet(button: String) {
        tap(button)
        waitForGone("How is it prepared?")
    }

    private fun search(text: String, pick: String) {
        compose.onNode(field("Search ingredients")).performTextInput(text)
        compose.waitUntilAtLeastOneExists(hasText(pick), timeoutMillis = 10_000)
        tap(pick)
    }

    @Test fun `create a recipe across the four pages, then record an actual amount`() = journey()

    /** The same journey with the phone held sideways: the moto g35 is 960 × 432 dp in landscape. */
    @Test @Config(qualifiers = "w960dp-h432dp-land-xhdpi")
    fun `the same journey works with the phone held sideways`() = journey(shotPrefix = "land-")

    private fun journey(shotPrefix: String = "") {
        this.shotPrefix = shotPrefix
        waitForText("Your cookbook is empty")
        shot("1-home-empty")
        compose.onNodeWithText("Add your first recipe").performClick()
        waitForText("Import from a photo or PDF")
        compose.onNodeWithText("Type it in").performClick()

        // 1 of 4 · Details
        waitForText("New recipe")
        compose.onNode(field("Recipe name")).performTextInput("Aloo jeera")
        compose.onNode(field("Short description")).performTextInput("Dry-roasted potatoes with cumin, ready in twenty minutes.")
        repeat(3) { tapDescription("More servings") }
        waitForText("3")
        compose.onNode(field("YouTube link")).performTextInput("youtu.be/aloo-jeera")
        shot("2-details")
        tapDescription("Next: Ingredients")

        // 2 of 4 · Ingredients
        waitForText("Search below to add an ingredient.")
        waitForText("Type a name, e.g. tomato, jeera, paneer")
        compose.onNodeWithText("Onion & garlic").assertDoesNotExist() // no category tabs to browse
        search("green chi", "Green chilli")
        fillSheet(listOf("slit"), "2")
        confirmSheet("Add green chilli")

        search("aloo", "Potato")
        fillSheet(listOf("boiled", "peeled"), "2")
        shot("3-sheet")
        confirmSheet("Add potato")

        search("jeera", "Cumin seeds")
        fillSheet(listOf("whole"), "1")
        confirmSheet("Add cumin seeds")
        waitForText("boiled, peeled")
        shot("4-ingredients")
        tapDescription("Next: Method")

        // 3 of 4 · Method — Enter starts the next step
        compose.onNode(field("Step 1")).performTextInput("Boil, peel and cube the potatoes.\n")
        compose.waitUntilAtLeastOneExists(field("Step 2"), timeoutMillis = 10_000)
        compose.onNode(field("Step 2")).performTextInput("Heat oil, add cumin.")
        shot("5-method")
        // Back/Next hide while a step is typed in; closing the keyboard brings them back.
        tapDescription("Hide keyboard")
        tapDescription("Next: Notes")

        // 4 of 4 · Notes, then Finish saves and opens the recipe
        compose.onNode(field("Notes")).performTextInput("Use waxy potatoes.")
        shot("6-notes")
        tapDescription("Finish")

        waitForText("Watch on YouTube")
        // Share sits in the top bar; making the PDF needs a real phone (Robolectric has no PdfDocument).
        compose.onNodeWithContentDescription("Share recipe").assertIsDisplayed()
        shot("7-detail")

        tap("Potato")
        waitForText("Planned: 2 pcs")
        tapDescription("Type an amount")
        compose.onNode(field("Amount, e.g. 1½ or 340")).performTextInput("340")
        shot("7b-actual-sheet")
        tap("Save")
        waitForText("planned 2 pcs")
        shot("8-detail-after-actual")

        tapDescription("Back")
        waitForText("Favourites")
        waitForText("Aloo")
        shot("9-home-list")

        // Favourites: the heart on the recipe page puts it in Home's Favourites tab, with a heart on its card.
        tap("Aloo jeera")
        tapDescription("Add to favourites")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Remove from favourites"), timeoutMillis = 10_000)
        shot("9a-detail-favourite")
        tapDescription("Back")
        tap("Favourites")
        waitForText("Aloo jeera")
        compose.onNodeWithContentDescription("Favourite").assertExists()
        shot("9b-home-favourites")
        tap("All")

        // Recycle bin: Delete asks first, then the recipe waits in Settings → Recycle bin until it's restored (asked too).
        tap("Aloo jeera")
        tapDescription("Delete recipe")
        waitForText("Move Aloo jeera to the recycle bin?")
        shot("9f-move-to-bin")
        tapInDialog("Move to bin")
        waitForText("Your cookbook is empty")
        tapDescription("Settings and backup")
        tap("Open recycle bin (1)")
        waitForText("Deleted ")
        shot("9g-bin")
        tap("Restore")
        waitForText("Put Aloo jeera back in your recipes?")
        tapInDialog("Restore")
        waitForText("Nothing in the bin.")
        tapDescription("Back")
        waitForText("Grid")
        shot("9b-settings")
        // Theme: Dark turns the whole app dark at once, whatever the phone is set to; Auto goes back to the phone's.
        tap("Dark")
        compose.waitUntil(10_000) { backgroundLuminance() < 0.1f }
        shot("9c-settings-dark")
        tap("Auto")
        compose.waitUntil(10_000) { backgroundLuminance() > 0.9f }
        // Colour: the picked one is remembered and shown as chosen, light and dark; back to green for the rest.
        tap("Blue")
        compose.onNodeWithText("Blue").assertIsSelected()
        shot("9d-settings-colour")
        tap("Dark")
        compose.waitUntil(10_000) { backgroundLuminance() < 0.1f }
        bringIntoTree("Blue")
        compose.onNodeWithText("Blue").scrollIfInList()
        shot("9e-settings-colour-dark")
        tap("Auto")
        compose.waitUntil(10_000) { backgroundLuminance() > 0.9f }
        tap("Green")
        compose.onNodeWithText("Green").assertIsSelected()
        tap("Grid")
        tapDescription("Back")
        waitForText("Aloo")
        shot("10-home-grid")

        // Delete forever from a binned recipe's own (read-only) page: it asks, then lands back on the bin, now empty.
        tap("Aloo jeera")
        tapDescription("Delete recipe")
        tapInDialog("Move to bin")
        waitForText("Your cookbook is empty")
        tapDescription("Settings and backup")
        tap("Open recycle bin (1)")
        tap("Aloo jeera")
        waitForText("In the recycle bin since")
        compose.onNodeWithContentDescription("Edit recipe").assertDoesNotExist()
        shot("11-bin-recipe")
        tap("Delete forever")
        waitForText("Delete Aloo jeera forever?")
        tapInDialog("Delete forever")
        waitForText("Nothing in the bin.")
        shot("12-bin-empty")
    }
}
