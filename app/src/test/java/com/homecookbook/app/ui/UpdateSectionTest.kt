package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.homecookbook.app.BuildConfig
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import com.homecookbook.app.update.Release
import com.homecookbook.app.update.UpdateState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Settings › App updates: one line saying where things are, and one button that does the next step.
 * Also saves screenshots to app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class UpdateSectionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val current = BuildConfig.VERSION_NAME
    private val release = Release("0.2.17", "https://example.invalid/a.apk", 6_100_000, "### Added\n- Update from Settings")
    private val unsized = release.copy(apkSize = 0)
    private val buttons = listOf("Check again", "Update now", "Install", "Try again")

    private var update by mutableStateOf<UpdateState?>(null)
    private var dark by mutableStateOf(false)
    private var taps = 0

    private fun show(state: UpdateState?) {
        update = state
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                SettingsScreen(
                    state = SettingsUiState(),
                    onBack = {},
                    onLayout = {},
                    onTheme = {},
                    onAccent = {},
                    onBackUp = {},
                    onRestore = {},
                    onMessageShown = {},
                    update = update,
                    onUpdateTap = { taps++ },
                )
            }
        }
    }

    private fun seen(text: String, substring: Boolean = false) =
        compose.onNodeWithText(text, substring = substring).performScrollTo().assertIsDisplayed()

    private fun absent(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    /** Shows [state], checks [line] and that the only button is [button] (or none). */
    private fun expect(state: UpdateState, line: String, button: String?) {
        update = state
        compose.waitForIdle()
        seen(line)
        for (b in buttons) if (b == button) seen(b) else absent(b)
    }

    @Test fun `each state shows its line and button`() {
        show(UpdateState.Checking)
        expect(UpdateState.Checking, "Looking for a new version…", null)
        expect(UpdateState.UpToDate, "You have the latest version, $current.", "Check again")
        expect(UpdateState.Available(release), "Update available: 0.2.17 (6.1 MB)", "Update now")
        seen("You have $current. Recipes, photos and settings stay as they are.")
        expect(UpdateState.Available(unsized), "Update available: 0.2.17", "Update now")
        expect(UpdateState.Downloading(release, 0.45f), "Downloading 0.2.17 · 45% of 6.1 MB", null)
        expect(UpdateState.Downloading(release, null), "Downloading 0.2.17 · starting", null)
        expect(UpdateState.Downloading(unsized, 0.45f), "Downloading 0.2.17 · 45%", null)
        expect(
            UpdateState.Downloaded(release, File("cookbook-0.2.17.apk")),
            "Ready to install 0.2.17. Tap Update on the screen Android shows.",
            "Install",
        )
        expect(UpdateState.Failed("Couldn't reach GitHub. Check the internet, then try again."), "Couldn't reach GitHub. Check the internet, then try again.", "Try again")
        expect(
            UpdateState.Failed("The download didn't finish. Check the internet, then try again.", release),
            "The download didn't finish. Check the internet, then try again.",
            "Try again",
        )
        seen("Updates come from the app's GitHub page. Nothing about you or your recipes is sent.")
    }

    @Test fun `the button does the next step`() {
        show(UpdateState.Available(release))
        compose.onNodeWithText("Update now").performScrollTo().performClick()
        assertEquals(1, taps)
        update = UpdateState.Downloaded(release, File("cookbook-0.2.17.apk"))
        compose.onNodeWithText("Install").performScrollTo().performClick()
        assertEquals(2, taps)
        update = UpdateState.Failed("The download didn't finish. Check the internet, then try again.", release)
        compose.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(3, taps)
        update = UpdateState.UpToDate
        compose.onNodeWithText("Check again").performScrollTo().performClick()
        assertEquals(4, taps)
    }

    @Test fun `what's new opens on tap`() {
        show(UpdateState.Available(release))
        compose.onNodeWithText("Update from Settings", substring = true).assertDoesNotExist()
        compose.onNodeWithText("What's new").performScrollTo().performClick()
        seen("• Update from Settings", substring = true)
        compose.onNodeWithText("What's new").performScrollTo().performClick()
        compose.onNodeWithText("Update from Settings", substring = true).assertDoesNotExist()
    }

    @Test fun `long notes are shown in full`() {
        val notes = "### Added\n" + (1..16).joinToString("\n") { "- Change number $it" }
        show(UpdateState.Available(release.copy(notes = notes)))
        compose.onNodeWithText("What's new").performScrollTo().performClick()
        val node = compose.onNodeWithText("• Change number 16", substring = true).performScrollTo().fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        // "Added" + 16 changes, each on its own line, none cut off. (Robolectric reports a width overflow for any
        // multi-line text, so only the height and the line count say anything here.)
        val layout = layouts.single()
        assertEquals(17, layout.lineCount)
        assertFalse("the last change is cut off", layout.didOverflowHeight)
    }

    @Test fun `no notes means no what's new`() {
        show(UpdateState.Available(release.copy(notes = "")))
        seen("Update now")
        absent("What's new")
    }

    @Test fun `no update state hides the section`() {
        show(null)
        compose.onNodeWithText("Recycle bin".uppercase()).performScrollTo()
        absent("App updates".uppercase())
        absent("Updates come from the app's GitHub page. Nothing about you or your recipes is sent.")
    }

    @Test fun `about says when the app goes online`() {
        show(UpdateState.UpToDate)
        seen("The app goes online only to look for and fetch updates, and for AI import.", substring = true)
        seen("App updates".uppercase())
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `screenshots light`() {
        show(UpdateState.Available(release))
        compose.onNodeWithText("What's new").performScrollTo().performClick()
        compose.onNodeWithText("Updates come from the app's GitHub page.", substring = true).performScrollTo()
        shot("updates-available-light")
    }

    @Test fun `screenshots dark`() {
        dark = true
        show(UpdateState.Available(release))
        compose.onNodeWithText("What's new").performScrollTo().performClick()
        compose.onNodeWithText("Updates come from the app's GitHub page.", substring = true).performScrollTo()
        shot("updates-available-dark")
        update = UpdateState.Failed("Couldn't reach GitHub. Check the internet, then try again.")
        compose.onNodeWithText("Try again").performScrollTo()
        shot("updates-failed-dark")
        update = UpdateState.Downloading(release, 0.45f)
        compose.onNodeWithText("Downloading", substring = true).performScrollTo()
        shot("updates-downloading-dark")
    }
}
