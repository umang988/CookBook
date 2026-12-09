package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.BinnedRecipe
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.ui.bin.RecycleBinScreen
import com.homecookbook.app.ui.bin.RecycleBinUiState
import com.homecookbook.app.ui.home.HomeScreen
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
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
 * Settings and Recycle bin: Back and the page title sit on one line, title right of Back.
 * Home: the book logo, "Cookbook" and the Settings button sit on one line.
 * Also saves screenshots to app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class TitleRowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun assertBackBeside(title: String) {
        compose.waitForIdle()
        val back = compose.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val text = compose.onNodeWithText(title).getUnclippedBoundsInRoot()
        val middle = (text.top + text.bottom) / 2
        assertTrue("$title's middle ($middle) should be within Back's height (${back.top}..${back.bottom})", middle > back.top && middle < back.bottom)
        assertTrue("$title (left ${text.left}) should start right of Back (right ${back.right})", text.left >= back.right)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `settings has Back and its title on one line`() {
        compose.setContent {
            CookbookTheme(darkTheme = true) {
                SettingsScreen(
                    state = SettingsUiState(),
                    onBack = {},
                    onLayout = {},
                    onTheme = {},
                    onAccent = {},
                    onBackUp = {},
                    onRestore = {},
                    onMessageShown = {},
                )
            }
        }
        assertBackBeside("Settings")
        shot("title-row-settings-dark")
    }

    @Test fun `recycle bin has Back and its title on one line`() {
        compose.setContent {
            CookbookTheme {
                RecycleBinScreen(
                    state = RecycleBinUiState(loading = false, recipes = listOf(BinnedRecipe(1, "Rajma", null, 0L))),
                    photoFile = { File("none") },
                    onBack = {},
                    onOpenRecipe = {},
                    onRestore = {},
                    onDeleteForever = {},
                )
            }
        }
        assertBackBeside("Recycle bin")
        shot("title-row-bin")
    }

    @Test fun `home has the logo, the app name and settings on one line`() {
        compose.setContent {
            CookbookTheme {
                HomeScreen(
                    state = HomeUiState(
                        loading = false,
                        recipes = listOf(RecipeSummary(1, "Rajma", "", null, 2, 3, emptyList(), 0)),
                        totalCount = 1,
                    ),
                    photoFile = { File("none") }, onQueryChange = {}, onFilterChange = {}, onOpenRecipe = {}, onNewRecipe = {},
                    onOpenSettings = {},
                )
            }
        }
        compose.waitForIdle()
        val settings = compose.onNodeWithContentDescription("Settings and backup").getUnclippedBoundsInRoot()
        val name = compose.onNodeWithText("Cookbook").getUnclippedBoundsInRoot()
        val middle = (name.top + name.bottom) / 2
        assertTrue("Cookbook's middle ($middle) should be within Settings' height (${settings.top}..${settings.bottom})", middle > settings.top && middle < settings.bottom)
        assertTrue("Cookbook (left ${name.left}) should leave room for the logo before it", name.left > 24.dp)
        compose.onNodeWithText("1 recipe").assertExists()
        shot("title-row-home")
    }
}
