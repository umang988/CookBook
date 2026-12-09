package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Text must stay readable when the app is dark: drawn light on the dark background, never left black. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class DarkModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Luminance (0 = black, 1 = white) of the brightest pixel; text on the dark background is the bright part. */
    private fun Bitmap.brightest(): Float =
        (0 until width).maxOf { x -> (0 until height).maxOf { y -> Color.luminance(getPixel(x, y)) } }

    /** The window drawn into a bitmap, cropped to the node with [text] (captureToImage waits for a frame Robolectric never draws). */
    private fun pixelsOf(text: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val window = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(window))
        val box = compose.onNodeWithText(text).fetchSemanticsNode().boundsInWindow
        return Bitmap.createBitmap(window, box.left.toInt(), box.top.toInt(), box.width.toInt(), box.height.toInt())
    }

    @Test fun `the recipe name is readable in dark mode`() {
        compose.setContent {
            CookbookTheme(darkTheme = true) {
                DetailScreen(
                    recipe = Recipe(name = "Masala Chai", description = "Strong ginger tea."),
                    photoFile = { File("none") },
                    onBack = {},
                    onEdit = {},
                    onDelete = {},
                    onSetActual = { _, _ -> },
                )
            }
        }
        val brightest = pixelsOf("Masala Chai").brightest()
        assertTrue("the title's brightest pixel has luminance $brightest — it is dark text on a dark page", brightest > 0.6f)
    }
}
