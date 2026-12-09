package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import com.homecookbook.app.domain.Recipe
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class PdfPreviewScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val a4 = 842 / 595f
    private val twoPages = PdfPreviewUiState(title = "Chole", making = false, aspects = listOf(a4, a4))

    private fun whitePage(widthPx: Int): Bitmap =
        Bitmap.createBitmap(widthPx, (widthPx * a4).toInt(), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private fun show(state: PdfPreviewUiState, onBack: () -> Unit = {}, onShare: () -> Unit = {}) = compose.setContent {
        CookbookTheme {
            PdfPreviewScreen(state = state, page = { _, width -> whitePage(width) }, onBack = onBack, onShare = onShare)
        }
    }

    @Test fun `shows the recipe name and page count`() {
        show(twoPages)
        compose.onNodeWithText("Chole").assertExists()
        compose.onNodeWithText("2 pages").assertExists()
    }

    @Test fun `a one-page PDF says 1 page`() {
        show(twoPages.copy(aspects = listOf(a4)))
        compose.onNodeWithText("1 page").assertExists()
    }

    @Test fun `each page is labelled`() {
        show(twoPages)
        compose.onNodeWithContentDescription("Page 1 of 2").assertExists()
        compose.onNodeWithContentDescription("Page 2 of 2").assertExists()
    }

    @Test fun `a spinner shows while the PDF is made`() {
        show(PdfPreviewUiState(title = "Chole"))
        compose.onNodeWithContentDescription("Making the PDF").assertExists()
        compose.onNodeWithText("Share").assertIsNotEnabled()
    }

    @Test fun `share and back call through`() {
        var shared = false
        var back = false
        show(twoPages, onBack = { back = true }, onShare = { shared = true })
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertTrue(shared)
        assertTrue(back)
    }

    // --- zoom gestures

    /** Where page [number] really is, zoom included (boundsInWindow would clip it to the screen). */
    private fun pageBounds(number: Int): Rect {
        val coordinates = compose.onNodeWithContentDescription("Page $number of 2").fetchSemanticsNode().layoutInfo.coordinates
        val size = coordinates.size
        return Rect(coordinates.localToWindow(Offset.Zero), coordinates.localToWindow(Offset(size.width.toFloat(), size.height.toFloat())))
    }

    private fun zoomInNearTop() {
        compose.onRoot().performTouchInput { doubleClick(Offset(centerX, 140f)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun swipeTheList(up: Boolean, times: Int) = repeat(times) {
        compose.onRoot().performTouchInput {
            val (from, to) = if (up) height * 0.65f to height * 0.25f else height * 0.25f to height * 0.65f
            swipe(Offset(centerX, from), Offset(centerX, to), durationMillis = 250)
        }
        compose.waitForIdle()
    }

    @Test fun `zoomed in, one finger reaches the bottom of the last page and the top of the first`() {
        show(twoPages)
        zoomInNearTop()
        val fitWidth = compose.onRoot().fetchSemanticsNode().boundsInWindow.width
        assertTrue("double tap should zoom in", pageBounds(1).width > fitWidth)
        val shareTop = compose.onNodeWithText("Share").fetchSemanticsNode().boundsInWindow.top
        swipeTheList(up = true, times = 12)
        assertTrue("the last page's bottom (${pageBounds(2).bottom}) is below the view (ends $shareTop)", pageBounds(2).bottom <= shareTop)
        val barBottom = compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInWindow.bottom
        swipeTheList(up = false, times = 12)
        assertTrue("the first page's top (${pageBounds(1).top}) is above the view (starts $barBottom)", pageBounds(1).top >= barBottom)
    }

    @Test fun `quick sideways swipes while zoomed keep the zoom`() {
        show(twoPages)
        zoomInNearTop()
        val zoomedWidth = pageBounds(1).width
        compose.onRoot().performTouchInput {
            swipeLeft(startX = width * 0.7f, endX = width * 0.4f, durationMillis = 150)
            advanceEventTime(100)
            swipeLeft(startX = width * 0.7f, endX = width * 0.4f, durationMillis = 150)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(zoomedWidth, pageBounds(1).width, 1f)
    }

    @Test fun `quick sideways swipes at full size don't zoom in`() {
        show(twoPages)
        val fitWidth = pageBounds(1).width
        compose.onRoot().performTouchInput {
            swipeLeft(startX = width * 0.7f, endX = width * 0.4f, durationMillis = 150)
            advanceEventTime(100)
            swipeLeft(startX = width * 0.7f, endX = width * 0.4f, durationMillis = 150)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(fitWidth, pageBounds(1).width, 1f)
    }

    @Test fun `View PDF waits while Share is making its PDF`() {
        compose.setContent {
            CookbookTheme {
                DetailScreen(
                    recipe = Recipe(name = "Chole"),
                    photoFile = { File("none") },
                    onBack = {},
                    onEdit = {},
                    onDelete = {},
                    onSetActual = { _, _ -> },
                    sharing = true,
                )
            }
        }
        compose.onNodeWithContentDescription("View PDF").assertIsNotEnabled()
    }

    @Test fun `the recipe page has a View PDF button`() {
        var opened = false
        compose.setContent {
            CookbookTheme {
                DetailScreen(
                    recipe = Recipe(name = "Chole"),
                    photoFile = { File("none") },
                    onBack = {},
                    onEdit = {},
                    onDelete = {},
                    onSetActual = { _, _ -> },
                    onViewPdf = { opened = true },
                )
            }
        }
        compose.onNodeWithContentDescription("View PDF").performClick()
        assertTrue(opened)
    }
}
