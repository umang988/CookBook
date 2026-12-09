package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.home.HomeScreen
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pixel checks: the hearts must be seen, in dark mode and on small phones held sideways. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class FavouriteLookTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun window(name: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { bitmap ->
            root.draw(Canvas(bitmap))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** WCAG contrast against white of the heart's centre (the button, circle and heart share one centre). */
    private fun Bitmap.heartContrast(area: Rect): Double {
        val luminance = Color.luminance(getPixel(area.center.x.toInt(), area.center.y.toInt())).toDouble()
        return 1.05 / (luminance + 0.05)
    }

    private fun bounds(description: String) = compose.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInWindow

    // Berry is the owner's colour and the palest in dark mode; every accent's light shade is >= 4.5:1 on white (AccentTest).
    @Test fun `in dark mode the recipe page's filled heart stands out on its white circle`() {
        compose.setContent {
            CookbookTheme(darkTheme = true, accent = Accent.BERRY) {
                DetailScreen(
                    recipe = Recipe(id = 1, name = "Rajma", favourite = true),
                    photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> },
                )
            }
        }
        val contrast = window("detail-heart-dark-berry").heartContrast(bounds("Remove from favourites"))
        assertTrue("heart contrast $contrast on white", contrast >= 3.0)
    }

    @Test fun `in dark mode a favourite card's heart stands out on its white circle`() {
        compose.setContent {
            CookbookTheme(darkTheme = true, accent = Accent.BERRY) {
                HomeScreen(
                    state = HomeUiState(
                        loading = false,
                        recipes = listOf(RecipeSummary(1, "Rajma", "", null, 2, 3, emptyList(), 0, favourite = true)),
                        totalCount = 1,
                    ),
                    photoFile = { File("none") }, onQueryChange = {}, onFilterChange = {}, onOpenRecipe = {}, onNewRecipe = {},
                    onOpenSettings = {},
                )
            }
        }
        // The card is one tap target, so its merged node carries "Favourite"; the heart itself is in the unmerged tree.
        val heart = compose.onNodeWithContentDescription("Favourite", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val contrast = window("card-heart-dark-berry").heartContrast(heart)
        assertTrue("card heart contrast $contrast on white", contrast >= 3.0)
    }

    @Config(qualifiers = "w640dp-h360dp-xhdpi")
    @Test fun `on a small phone held sideways every photo button keeps its size, heart included`() {
        compose.setContent {
            CookbookTheme(darkTheme = false) {
                DetailScreen(
                    recipe = Recipe(id = 1, name = "Rajma"),
                    photoFile = { File("none") }, onBack = {}, onEdit = {}, onDelete = {}, onSetActual = { _, _ -> },
                )
            }
        }
        window("detail-buttons-sideways-640")
        val density = compose.activity.resources.displayMetrics.density
        listOf("Back", "View PDF", "Share recipe", "Delete recipe", "Edit recipe", "Add to favourites").forEach { description ->
            val width = bounds(description).width / density
            assertTrue("$description is $width dp wide", width >= 40f)
        }
        val title = compose.onNodeWithText("Rajma").fetchSemanticsNode().boundsInWindow
        assertTrue("the heart runs into the recipe text", bounds("Add to favourites").right <= title.left)
    }
}
