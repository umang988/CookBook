package com.homecookbook.app.ui

import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.CookbookApp
import com.homecookbook.app.MainActivity
import com.homecookbook.app.domain.Recipe
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/**
 * The real app from the recipe page to the preview and back. Robolectric can't make a real PDF (no native
 * PdfDocument), so here the export always fails, which exercises the preview's failure path end to end.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class PdfPreviewFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `when the PDF can't be made the preview says so and goes back to the recipe`() {
        val app = ApplicationProvider.getApplicationContext<CookbookApp>()
        runBlocking { app.container.recipes.save(Recipe(name = "Chole", steps = listOf("Boil"))) }
        compose.waitUntilAtLeastOneExists(hasText("Chole"), timeoutMillis = 10_000)
        compose.onAllNodesWithText("Chole")[0].performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("View PDF"), timeoutMillis = 10_000)

        compose.onNodeWithContentDescription("View PDF").performClick()

        // Polling only the toast never lets Robolectric run the main-thread work the export posts, so run it here.
        compose.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ShadowToast.getTextOfLatestToast() == "Couldn't make the PDF"
        }
        compose.waitUntilAtLeastOneExists(hasContentDescription("View PDF"), timeoutMillis = 10_000)
        compose.waitUntilDoesNotExist(hasContentDescription("Making the PDF"), timeoutMillis = 10_000)
    }
}
