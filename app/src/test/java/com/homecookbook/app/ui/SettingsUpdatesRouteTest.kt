package com.homecookbook.app.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.homecookbook.app.BuildConfig
import com.homecookbook.app.MainActivity
import com.homecookbook.app.TestCookbookApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The owner's choice: the app looks for a new version each time Settings opens, and nowhere else. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class SettingsUpdatesRouteTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val releases get() = (compose.activity.application as TestCookbookApp).releases

    @Test fun `tests never reach GitHub`() {
        assertTrue(compose.activity.application.javaClass.name, compose.activity.application is TestCookbookApp)
    }

    private fun openSettings() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Settings and backup"), timeoutMillis = 10_000)
        compose.onNodeWithContentDescription("Settings and backup").performClick()
        compose.waitUntilAtLeastOneExists(hasText("You have the latest version, ${BuildConfig.VERSION_NAME}."), timeoutMillis = 10_000)
    }

    @Test fun `opening settings looks for a new version each time`() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Settings and backup"), timeoutMillis = 10_000)
        assertEquals("nothing is checked before Settings opens", 0, releases.checks)
        openSettings()
        assertEquals(1, releases.checks)

        compose.onNodeWithContentDescription("Back").performClick()
        openSettings()
        assertEquals(2, releases.checks)
    }
}
