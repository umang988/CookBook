package com.homecookbook.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.domain.RecipeSheet
import com.homecookbook.app.domain.SheetRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * Robolectric has no native PdfDocument (it reports "document is closed" at once), so these tests draw
 * the same pages onto bitmaps through [RecipePdfWriter.render]; the PDF file itself is checked on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipePdfWriterTest {
    @get:Rule val tmp = TemporaryFolder()

    private val writer = RecipePdfWriter(ApplicationProvider.getApplicationContext())

    private fun sheet(rows: Int = 3, steps: Int = 2) = RecipeSheet(
        title = "Aloo jeera",
        description = "Quick dry potatoes with cumin.",
        stats = "Serves 3 · Makes 1.1 kg",
        ingredients = List(rows) { SheetRow("Ingredient ${it + 1}, boiled, peeled", "${it + 1} pcs") },
        steps = List(steps) { "Step ${it + 1}: heat the ghee, add cumin and wait until it splutters." },
        notes = "Use waxy potatoes.\n\nLess salt next time.",
        fileName = "Aloo jeera.pdf",
    )

    /** Draws every page onto an A4-sized bitmap, as the PDF would get it. */
    private fun pages(sheet: RecipeSheet, cover: File? = null): List<Bitmap> {
        val drawn = mutableListOf<Bitmap>()
        val count = writer.render(sheet, cover) { _, _, draw ->
            val page = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            draw(Canvas(page))
            drawn += page
        }
        assertEquals("render's count matches the pages it drew", drawn.size, count)
        return drawn
    }

    private fun photo(color: Int, width: Int = 1600, height: Int = 1200): File {
        val file = File(tmp.root, "cover-${width}x$height.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    @Test fun `a short recipe makes a one-page PDF`() {
        assertEquals(1, pages(sheet()).size)
    }

    @Test fun `a long recipe takes more than one page`() {
        val drawn = pages(sheet(rows = 80, steps = 20))
        assertTrue("expected at least 2 pages, got ${drawn.size}", drawn.size >= 2)
    }

    @Test fun `a missing cover file is skipped`() {
        val drawn = pages(sheet(), cover = File(tmp.root, "gone.jpg"))
        assertEquals(1, drawn.size)
        assertEquals(Color.WHITE, drawn[0].getPixel(297, 120))
    }

    @Test fun `a stored photo becomes a 1200 px wide 16 by 10 cover`() {
        // Photos are kept up to 2000 px; PdfDocument stores images losslessly, so the cover must shrink.
        val cover = writer.coverBitmap(photo(Color.GRAY, width = 2000, height = 1500))!!
        assertEquals(1200 to 750, cover.width to cover.height)
    }

    @Test fun `a small photo is cropped to 16 by 10 but not enlarged`() {
        val cover = writer.coverBitmap(photo(Color.GRAY, width = 800, height = 600))!!
        assertEquals(800 to 500, cover.width to cover.height)
    }

    /** Whether any pixel on the page is [argb] give or take a little anti-aliasing. */
    private fun Bitmap.has(argb: Long): Boolean {
        val want = argb.toInt()
        fun near(a: Int, b: Int) = abs(a - b) <= 12
        return (0 until width).any { x ->
            (0 until height).any { y ->
                val p = getPixel(x, y)
                near(Color.red(p), Color.red(want)) && near(Color.green(p), Color.green(want)) && near(Color.blue(p), Color.blue(want))
            }
        }
    }

    @Test fun `step numbers are drawn in the colour picked in settings`() {
        val blue = RecipePdfWriter(ApplicationProvider.getApplicationContext()) { Accent.BLUE }
        val page = mutableListOf<Bitmap>()
        blue.render(sheet(rows = 1, steps = 3), null) { _, _, draw ->
            page += Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }.also { draw(Canvas(it)) }
        }
        assertTrue("no blue step number on the page", page[0].has(Accent.BLUE.light))
        assertFalse("the step numbers are still green", page[0].has(Accent.GREEN.light))
    }

    @Test fun `ingredients are numbered in the colour picked in settings`() {
        // No steps, so any blue on the page can only be the ingredient numbers.
        val blue = RecipePdfWriter(ApplicationProvider.getApplicationContext()) { Accent.BLUE }
        val page = mutableListOf<Bitmap>()
        blue.render(sheet(rows = 3, steps = 0), null) { _, _, draw ->
            page += Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }.also { draw(Canvas(it)) }
        }
        assertTrue("no blue ingredient number on the page", page[0].has(Accent.BLUE.light))
    }

    @Test fun `the cover photo fills the top of the first page`() {
        val drawn = pages(sheet(), cover = photo(Color.rgb(200, 30, 30)))
        val middle = drawn[0].getPixel(297, 48 + 150)
        assertTrue("expected the red photo, got #${Integer.toHexString(middle)}", Color.red(middle) > 150 && Color.green(middle) < 80)
    }
}
