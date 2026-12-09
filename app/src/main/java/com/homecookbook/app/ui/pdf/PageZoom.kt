package com.homecookbook.app.ui.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * How far the PDF preview is zoomed in and where. A point on the pages lands on the screen at
 * `point × scale + offset` (scaling from the top-left corner). Every change keeps the pages covering the
 * view: scale stays between 1 and [MAX], and the pages can't be dragged past their edges.
 */
data class PageZoom(val scale: Float = 1f, val offset: Offset = Offset.Zero) {

    /** Pinch: zoom by [factor] keeping the spot under [centroid] where it is, then move by [pan]. */
    fun zoomed(factor: Float, centroid: Offset, pan: Offset, size: Size): PageZoom {
        val newScale = (scale * factor).coerceIn(1f, MAX)
        val applied = newScale / scale
        return PageZoom(newScale, centroid - (centroid - offset) * applied + pan).clamped(size)
    }

    fun panned(pan: Offset, size: Size): PageZoom = copy(offset = offset + pan).clamped(size)

    /** Double tap: zoom in to [DOUBLE_TAP] at [at], or back to fit if already zoomed in. */
    fun toggled(at: Offset, size: Size): PageZoom =
        if (scale > 1f) PageZoom() else PageZoom().zoomed(DOUBLE_TAP, at, Offset.Zero, size)

    private fun clamped(size: Size) = copy(
        offset = Offset(
            offset.x.coerceIn(size.width * (1f - scale), 0f),
            offset.y.coerceIn(size.height * (1f - scale), 0f),
        ),
    )

    companion object {
        const val MAX = 4f
        const val DOUBLE_TAP = 2.5f
    }
}
