package com.homecookbook.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.homecookbook.app.ui.pdf.PageZoom
import org.junit.Assert.assertEquals
import org.junit.Test

class PageZoomTest {
    private val size = Size(400f, 800f)

    @Test fun `scale stays between 1 and 4`() {
        assertEquals(4f, PageZoom().zoomed(10f, Offset(200f, 400f), Offset.Zero, size).scale)
        assertEquals(1f, PageZoom(2f, Offset(-100f, -100f)).zoomed(0.1f, Offset(200f, 400f), Offset.Zero, size).scale)
    }

    @Test fun `the point under the fingers stays put`() {
        assertEquals(PageZoom(2f, Offset(-100f, -100f)), PageZoom().zoomed(2f, Offset(100f, 100f), Offset.Zero, size))
    }

    @Test fun `fingers moving together drag the pages`() {
        val zoomed = PageZoom(2f, Offset(-100f, -100f))
        assertEquals(PageZoom(2f, Offset(-130f, -80f)), zoomed.zoomed(1f, Offset(100f, 100f), Offset(-30f, 20f), size))
    }

    @Test fun `cannot drag past the page edges`() {
        val zoomed = PageZoom(2f, Offset.Zero)
        assertEquals(Offset.Zero, zoomed.panned(Offset(50f, 50f), size).offset)
        assertEquals(Offset(-400f, -800f), zoomed.panned(Offset(-1000f, -1000f), size).offset)
    }

    @Test fun `double tap zooms in at the tap and back out`() {
        val zoomed = PageZoom().toggled(Offset(200f, 400f), size)
        assertEquals(PageZoom(2.5f, Offset(-300f, -600f)), zoomed)
        assertEquals(PageZoom(), zoomed.toggled(Offset(10f, 10f), size))
    }

    @Test fun `at full size there is no offset`() {
        assertEquals(PageZoom(), PageZoom(2f, Offset(-100f, -100f)).zoomed(0.5f, Offset(300f, 300f), Offset.Zero, size))
    }
}
