package com.homecookbook.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import com.homecookbook.app.R
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.domain.Block
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.Paginator
import com.homecookbook.app.domain.PhotoSizing
import com.homecookbook.app.domain.RecipeSheet
import com.homecookbook.app.domain.SheetRow
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Draws a [RecipeSheet] as an A4 PDF with the app's fonts, always in light colours (it is read on
 * other people's phones and printed); step numbers take the light shade of the [accent] picked in
 * Settings. Blocks are measured first so the footer can say "page N of M".
 */
class RecipePdfWriter(private val context: Context, private val accent: () -> Accent = { Accent.GREEN }) {

    /** Writes the PDF to [out] and returns its page count. A [cover] that is missing or unreadable is left out. */
    fun write(sheet: RecipeSheet, cover: File?, out: File): Int {
        val doc = PdfDocument()
        try {
            val count = render(sheet, cover) { number, _, draw ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, number).create())
                draw(page.canvas)
                doc.finishPage(page)
            }
            out.parentFile?.mkdirs()
            out.outputStream().use { doc.writeTo(it) }
            return count
        } finally {
            doc.close()
        }
    }

    /**
     * Lays the sheet out on A4 pages and hands each page's drawing to [page] in order, with its 1-based
     * number and the page count; returns the count. [write] gives it PDF pages; tests give it bitmaps.
     */
    internal fun render(sheet: RecipeSheet, cover: File?, page: (number: Int, count: Int, draw: (Canvas) -> Unit) -> Unit): Int {
        val picture = cover?.let(::coverBitmap)
        try {
            val fonts = fonts()
            val pieces = Pieces(Paints(fonts, accent().light.toInt(), accent().lightSaved.toInt())).of(sheet, picture)
            val placed = Paginator.place(pieces.map { Block(it.height, it.keepWithNext) }, CONTENT_H)
            val count = (placed.maxOrNull() ?: 0) + 1
            val footer = Paints.text(fonts.regular, 8f, MUTED).apply { textAlign = Paint.Align.CENTER }
            for (index in 0 until count) {
                page(index + 1, count) { canvas ->
                    var top = MARGIN
                    pieces.forEachIndexed { i, piece ->
                        if (placed[i] == index) {
                            piece.draw(canvas, MARGIN, top)
                            top += piece.height
                        }
                    }
                    canvas.drawText("Cookbook · page ${index + 1} of $count", PAGE_W / 2f, PAGE_H - FOOTER_BASELINE, footer)
                }
            }
            return count
        } finally {
            picture?.recycle()
        }
    }

    private var loaded: Fonts? = null

    private fun fonts(): Fonts = loaded ?: Fonts(
        display = font(R.font.fraunces_display, Typeface.SERIF),
        text = font(R.font.fraunces_text, Typeface.SERIF),
        medium = font(R.font.inter_medium, Typeface.DEFAULT),
        regular = font(R.font.inter_regular, Typeface.DEFAULT),
        semibold = font(R.font.inter_semibold, Typeface.DEFAULT_BOLD),
    ).also { loaded = it }

    private fun font(id: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: fallback

    /**
     * The cover as drawn: the middle of the photo at 16:10, at most [COVER_PX] wide. PdfDocument stores
     * images losslessly, so a full-size photo would make every shared PDF several MB.
     */
    internal fun coverBitmap(file: File): Bitmap? {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, COVER_PX)
        val photo = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val crop = centreCrop(photo.width, photo.height)
        val scale = min(1f, COVER_PX / crop.width().toFloat())
        val cover = Bitmap.createBitmap(photo, crop.left, crop.top, crop.width(), crop.height(), Matrix().apply { setScale(scale, scale) }, true)
        if (cover !== photo) photo.recycle()
        return cover
    }

    private class Fonts(val display: Typeface, val text: Typeface, val medium: Typeface, val regular: Typeface, val semibold: Typeface)

    private class Paints(fonts: Fonts, accent: Int, partLineColor: Int) {
        val title = text(fonts.display, 26f, INK)
        val description = text(fonts.regular, 12f, MUTED)
        val stats = text(fonts.regular, 11f, MUTED)
        val label = text(fonts.medium, 9f, MUTED).apply { letterSpacing = 0.12f }
        val body = text(fonts.regular, 11f, INK)
        val amount = text(fonts.semibold, 11f, INK)
        val number = text(fonts.text, 13f, accent)
        val partTitle = text(fonts.medium, 11f, accent)
        val partLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = partLineColor; style = Paint.Style.FILL }
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HAIRLINE; strokeWidth = 0.75f }
        val softRule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HAIRLINE; strokeWidth = 0.4f }
        val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        companion object {
            fun text(typeface: Typeface, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = size
                this.color = color
            }
        }
    }

    /** One piece drawn as a unit, [height] including its own spacing; drawn at the content's left edge and [top]. */
    private class Piece(val height: Float, val keepWithNext: Boolean = false, val draw: (Canvas, left: Float, top: Float) -> Unit)

    /** Turns the sheet into pieces, splitting text taller than a page at line boundaries. */
    private class Pieces(private val p: Paints) {
        fun of(sheet: RecipeSheet, cover: Bitmap?): List<Piece> = buildList {
            cover?.let { add(cover(it)) }
            addAll(paragraph(sheet.title, p.title, after = 6f))
            sheet.description?.let { addAll(paragraph(it, p.description, after = 4f)) }
            sheet.stats?.let { addAll(paragraph(it, p.stats)) }
            if (sheet.ingredients.isNotEmpty()) {
                add(label("INGREDIENTS"))
                val parts = sheet.ingredients.map { it.part }
                val numbers = IngredientParts.numbers(parts) // starting again at 1 in each part
                for (run in IngredientParts.runs(parts)) {
                    val inPart = run.part.isNotBlank()
                    if (inPart) add(partTitle(run.part))
                    for (i in run.indices) {
                        // A part's last row has no rule under it.
                        add(ingredient(numbers[i], sheet.ingredients[i], last = i == run.indices.last, inPart = inPart))
                    }
                }
            }
            if (sheet.steps.isNotEmpty()) {
                add(label("METHOD"))
                sheet.steps.forEachIndexed { i, step -> addAll(step(i + 1, step)) }
            }
            sheet.notes?.let { notes ->
                add(label("NOTES"))
                notes.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { addAll(paragraph(it, p.body, after = 6f)) }
            }
        }

        private fun cover(bitmap: Bitmap): Piece {
            val height = CONTENT_W * 10f / 16f
            return Piece(height + 20f) { canvas, left, top ->
                canvas.drawBitmap(bitmap, null, RectF(left, top, left + CONTENT_W, top + height), p.picture)
            }
        }

        private fun label(text: String): Piece {
            val layout = layout(text, p.label, CONTENT_W)
            val ruleAt = SECTION_GAP + layout.height + 6f
            return Piece(ruleAt + 8f, keepWithNext = true) { canvas, left, top ->
                draw(canvas, layout, left, top + SECTION_GAP)
                canvas.drawLine(left, top + ruleAt, left + CONTENT_W, top + ruleAt, p.rule)
            }
        }

        /** A part's title, kept with its first row (and, above the first part, the label kept with both). */
        private fun partTitle(name: String): Piece {
            val layout = layout(name, p.partTitle, CONTENT_W)
            return Piece(PART_TITLE_TOP + layout.height + PART_TITLE_BOTTOM, keepWithNext = true) { canvas, left, top ->
                draw(canvas, layout, left, top + PART_TITLE_TOP)
            }
        }

        /**
         * A numbered row: the number in the same column and colour as the method's step numbers. In a part it is
         * indented by [PART_INDENT], with a line at the content's left edge that joins the part's other rows.
         */
        private fun ingredient(number: Int, row: SheetRow, last: Boolean, inPart: Boolean = false): Piece {
            val indent = if (inPart) PART_INDENT else 0f
            val width = CONTENT_W - indent
            val digits = layout("$number", p.number, NUMBER_W)
            val amountWidth = if (row.amount.isEmpty()) 0f else min(ceil(p.amount.measureText(row.amount)), MAX_AMOUNT_W)
            val amount = row.amount.takeIf { it.isNotEmpty() }?.let { layout(it, p.amount, amountWidth, Layout.Alignment.ALIGN_OPPOSITE) }
            val name = layout(row.name, p.body, width - NUMBER_W - amountWidth - if (amount != null) AMOUNT_GAP else 0f)
            // Line the number's baseline up with the first line of the name.
            val nudge = (name.getLineBaseline(0) - digits.getLineBaseline(0)).toFloat()
            val height = ROW_PAD + max(max(name.height, amount?.height ?: 0).toFloat(), digits.height + nudge) + ROW_PAD
            return Piece(height) { canvas, left, top ->
                if (inPart) canvas.drawRect(left, top, left + PART_LINE_W, top + height, p.partLine)
                val x = left + indent
                draw(canvas, digits, x, top + ROW_PAD + nudge)
                draw(canvas, name, x + NUMBER_W, top + ROW_PAD)
                amount?.let { draw(canvas, it, left + CONTENT_W - amountWidth, top + ROW_PAD) }
                if (!last) canvas.drawLine(x, top + height, left + CONTENT_W, top + height, p.softRule)
            }
        }

        private fun step(number: Int, text: String): List<Piece> {
            val digits = layout("$number", p.number, NUMBER_W)
            val body = layout(text, p.body, CONTENT_W - NUMBER_W)
            // Line the number's baseline up with the first line of the step.
            val nudge = (body.getLineBaseline(0) - digits.getLineBaseline(0)).toFloat()
            return slices(body, CONTENT_H - STEP_GAP).mapIndexed { i, lines ->
                val height = max(sliceHeight(body, lines), if (i == 0) digits.height + nudge else 0f) + STEP_GAP
                Piece(height) { canvas, left, top ->
                    if (i == 0) draw(canvas, digits, left, top + nudge)
                    drawSlice(canvas, body, lines, left + NUMBER_W, top)
                }
            }
        }

        private fun paragraph(text: String, paint: TextPaint, before: Float = 0f, after: Float = 0f): List<Piece> {
            val layout = layout(text, paint, CONTENT_W)
            return slices(layout, CONTENT_H - before - after).map { lines ->
                Piece(before + sliceHeight(layout, lines) + after) { canvas, left, top -> drawSlice(canvas, layout, lines, left, top + before) }
            }
        }

        private fun layout(text: String, paint: TextPaint, width: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, ceil(width).toInt()))
                .setAlignment(align)
                .setLineSpacing(0f, LINE_SPACING)
                .setIncludePad(false)
                .build()

        /** Runs of whole lines, each no taller than [max]; a single line taller than [max] gets a run of its own. */
        private fun slices(layout: StaticLayout, max: Float): List<IntRange> {
            val runs = mutableListOf<IntRange>()
            var start = 0
            while (start < layout.lineCount) {
                var end = start
                while (end + 1 < layout.lineCount && layout.getLineBottom(end + 1) - layout.getLineTop(start) <= max) end++
                runs += start..end
                start = end + 1
            }
            return runs
        }

        private fun sliceHeight(layout: StaticLayout, lines: IntRange) =
            (layout.getLineBottom(lines.last) - layout.getLineTop(lines.first)).toFloat()

        private fun draw(canvas: Canvas, layout: StaticLayout, left: Float, top: Float) =
            drawSlice(canvas, layout, 0 until layout.lineCount, left, top)

        private fun drawSlice(canvas: Canvas, layout: StaticLayout, lines: IntRange, left: Float, top: Float) {
            val from = layout.getLineTop(lines.first).toFloat()
            canvas.withTranslation(left, top - from) {
                clipRect(0f, from, layout.width.toFloat(), layout.getLineBottom(lines.last).toFloat())
                layout.draw(this)
            }
        }
    }

    /** The middle of a photo at 16:10. */
    private fun centreCrop(width: Int, height: Int): Rect {
        val ratio = 16f / 10f
        return if (width / height.toFloat() > ratio) {
            val w = (height * ratio).toInt()
            Rect((width - w) / 2, 0, (width - w) / 2 + w, height)
        } else {
            val h = (width / ratio).toInt()
            Rect(0, (height - h) / 2, width, (height - h) / 2 + h)
        }
    }

    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val MARGIN = 48f
        const val CONTENT_W = PAGE_W - 2 * MARGIN
        const val CONTENT_H = PAGE_H - 2 * MARGIN
        const val FOOTER_BASELINE = 24f
        const val COVER_PX = 1200
        const val SECTION_GAP = 20f
        const val ROW_PAD = 7f
        const val AMOUNT_GAP = 16f
        const val MAX_AMOUNT_W = 200f
        const val NUMBER_W = 28f
        const val PART_INDENT = 10f
        const val PART_LINE_W = 1.5f
        const val PART_TITLE_TOP = 12f
        const val PART_TITLE_BOTTOM = 4f
        const val STEP_GAP = 10f
        const val LINE_SPACING = 1.15f
        const val INK = 0xFF151515.toInt()
        const val MUTED = 0xFF6B6B6B.toInt()
        const val HAIRLINE = 0xFFE6E6E6.toInt()
    }
}
