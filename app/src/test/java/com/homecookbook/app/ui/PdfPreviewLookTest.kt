package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.RecipePdfWriter
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSheet
import com.homecookbook.app.domain.SheetRow
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.pdf.PdfPreviewScreen
import com.homecookbook.app.ui.pdf.PdfPreviewUiState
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

/**
 * The preview with real recipe pages (drawn by [RecipePdfWriter.render], since Robolectric can't make a PDF file):
 * pages stay white and the bar stays readable in dark mode. Also saves screenshots to app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class PdfPreviewLookTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val sheet = RecipeSheet(
        title = "Chole",
        description = "Punjabi chickpea curry, slow-cooked with tea for colour.",
        stats = "Serves 4 · Makes 1.2 kg",
        ingredients = List(14) { SheetRow("Ingredient ${it + 1}, chopped", "${it + 1} tbsp") },
        steps = List(12) { "Step ${it + 1}: heat the oil, add the whole spices and let them splutter before the onions go in." },
        notes = "Soak the chickpeas overnight.",
        fileName = "Chole.pdf",
    )

    private val drawn: List<Bitmap> = run {
        val pages = mutableListOf<Bitmap>()
        RecipePdfWriter(ApplicationProvider.getApplicationContext()).render(sheet, null) { _, _, draw ->
            pages += Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE); draw(Canvas(this)) }
        }
        pages
    }

    private fun page(index: Int, widthPx: Int): Bitmap =
        Bitmap.createScaledBitmap(drawn[index], widthPx, (widthPx * 842f / 595f).toInt(), true)

    private fun show(dark: Boolean = false) = compose.setContent {
        CookbookTheme(darkTheme = dark) {
            PdfPreviewScreen(
                state = PdfPreviewUiState(title = "Chole", making = false, aspects = List(drawn.size) { 842f / 595f }),
                page = { i, w -> page(i, w) },
                onBack = {},
                onShare = {},
            )
        }
    }

    private fun window(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }

    private fun Bitmap.save(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `in dark mode the pages stay white and the title stays readable`() {
        assertTrue("the sample recipe should fill more than one page", drawn.size >= 2)
        show(dark = true)
        val shot = window().also { it.save("pdf-preview-dark") }
        val title = compose.onNodeWithText("Chole").fetchSemanticsNode().boundsInWindow
        val brightest = (title.left.toInt() until title.right.toInt()).maxOf { x ->
            (title.top.toInt() until title.bottom.toInt()).maxOf { y -> Color.luminance(shot.getPixel(x, y)) }
        }
        assertTrue("title's brightest pixel has luminance $brightest", brightest > 0.6f)
        // The page's top-left margin is blank paper: it must be white, not dark.
        val first = compose.onNodeWithContentDescription("Page 1 of ${drawn.size}").fetchSemanticsNode().boundsInWindow
        assertEquals(Color.WHITE, shot.getPixel(first.left.toInt() + 6, first.top.toInt() + 6))
    }

    @Test fun `light screenshot`() {
        show()
        window().save("pdf-preview-light")
    }

    @Config(qualifiers = "w860dp-h400dp-xhdpi")
    @Test fun `sideways screenshots`() {
        show()
        window().save("pdf-preview-sideways")
    }

    @Config(qualifiers = "w860dp-h400dp-xhdpi")
    @Test fun `the recipe page's buttons fit sideways`() {
        compose.setContent {
            CookbookTheme {
                DetailScreen(recipe = Recipe(name = "Chole"), photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> })
            }
        }
        window().save("detail-buttons-sideways")
        val back = compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInWindow
        val edit = compose.onNodeWithContentDescription("Edit recipe").fetchSemanticsNode().boundsInWindow
        val viewPdf = compose.onNodeWithContentDescription("View PDF").fetchSemanticsNode().boundsInWindow
        assertTrue("View PDF overlaps Back", viewPdf.left >= back.right)
        assertTrue("Edit is cut off (right ${edit.right})", edit.right <= 860f * 2)
    }

    @Test fun `portrait recipe page screenshot`() {
        compose.setContent {
            CookbookTheme {
                DetailScreen(recipe = Recipe(name = "Chole"), photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> })
            }
        }
        window().save("detail-buttons")
    }
}
