package com.homecookbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import com.homecookbook.app.ui.theme.extra
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings → Colour: the picked colour replaces the green across the app, in light and dark. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ColourSettingTest {
    @get:Rule val compose = createComposeRule()

    private fun themeColours(dark: Boolean, accent: Accent): List<Color> {
        var seen = emptyList<Color>()
        compose.setContent {
            CookbookTheme(darkTheme = dark, accent = accent) {
                seen = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.extra.tint, MaterialTheme.extra.saved)
            }
        }
        compose.waitForIdle()
        return seen
    }

    @Test fun `in light mode the app uses the deep shade of the picked colour`() {
        val a = Accent.BLUE
        assertEquals(listOf(Color(a.light), Color(a.lightTint), Color(a.lightSaved)), themeColours(dark = false, accent = a))
    }

    @Test fun `in dark mode the app uses the pale shade of the picked colour`() {
        val a = Accent.PLUM
        assertEquals(listOf(Color(a.dark), Color(a.darkTint), Color(a.dark)), themeColours(dark = true, accent = a))
    }

    private var picked: Accent? = null

    private fun settings(accent: Accent) = compose.setContent {
        CookbookTheme(darkTheme = false, accent = accent) {
            SettingsScreen(
                state = SettingsUiState(accent = accent),
                onBack = {},
                onLayout = {},
                onTheme = {},
                onAccent = { picked = it },
                onBackUp = {},
                onRestore = {},
                onMessageShown = {},
            )
        }
    }

    @Test fun `settings offer every colour by name`() {
        settings(Accent.GREEN)
        for (a in Accent.entries) compose.onNodeWithText(a.label).performScrollTo()
    }

    @Test fun `tapping a colour picks it`() {
        settings(Accent.GREEN)
        compose.onNodeWithText(Accent.TEAL.label).performScrollTo().performClick()
        assertEquals(Accent.TEAL, picked)
    }

    @Test fun `the current colour shows as chosen`() {
        settings(Accent.BERRY)
        compose.onNodeWithText(Accent.BERRY.label).performScrollTo().assertIsSelected()
        compose.onNodeWithText(Accent.GREEN.label).performScrollTo().assertIsNotSelected()
    }
}
