package com.homecookbook.app.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.Closeable

/** An open PDF whose pages can be drawn as pictures; the PDF preview screen shows them. */
interface PdfPages : Closeable {
    val pageCount: Int

    /** Height ÷ width of page [index]. */
    fun aspect(index: Int): Float

    /** Page [index] drawn [widthPx] pixels wide on white, keeping its shape; null once closed. */
    fun render(index: Int, widthPx: Int): Bitmap?
}

/** Opens a PDF made by [RecipeExporter]. */
fun interface PdfOpener {
    fun open(uri: Uri): PdfPages
}

/**
 * [PdfPages] over Android's built-in [PdfRenderer]. PdfRenderer allows one open page at a time and isn't
 * thread-safe, so every call holds one lock; a draw that comes after [close] gets null instead of a crash.
 */
class RendererPdfPages(fd: ParcelFileDescriptor) : PdfPages {
    private val lock = Any()
    private val renderer = PdfRenderer(fd)
    private var closed = false

    override val pageCount: Int = renderer.pageCount

    private val aspects: List<Float> = List(pageCount) { i ->
        renderer.openPage(i).use { it.height.toFloat() / it.width }
    }

    override fun aspect(index: Int): Float = aspects[index]

    override fun render(index: Int, widthPx: Int): Bitmap? = synchronized(lock) {
        if (closed) return null
        val bitmap = Bitmap.createBitmap(widthPx, (widthPx * aspects[index]).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        renderer.openPage(index).use { it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
        bitmap
    }

    override fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            renderer.close()
        }
    }
}
