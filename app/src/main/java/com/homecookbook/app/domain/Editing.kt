package com.homecookbook.app.domain

import java.util.Locale

/** Reads what people type for an amount: "2", "1.5", "1,5", "1/2", "1 1/4", "1½". */
object QuantityText {
    private val glyphs = mapOf('¼' to 0.25, '½' to 0.5, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3)
    private val fraction = Regex("""(\d+)\s*/\s*(\d+)""")

    fun parse(text: String): Double? {
        val clean = text.trim().replace(',', '.')
        if (clean.isEmpty()) return null
        val parts = clean.split(Regex("""\s+"""))
        if (parts.size > 2) return null
        var total = 0.0
        for (part in parts) total += parsePart(part) ?: return null
        return total.takeIf { it > 0.0 }
    }

    private fun parsePart(part: String): Double? {
        fraction.matchEntire(part)?.let { match ->
            val (top, bottom) = match.destructured
            val denominator = bottom.toDouble()
            return if (denominator == 0.0) null else top.toDouble() / denominator
        }
        val glyph = part.lastOrNull()?.let(glyphs::get)
        if (glyph != null) {
            val whole = part.dropLast(1)
            return if (whole.isEmpty()) glyph else whole.toDoubleOrNull()?.let { it + glyph }
        }
        return part.toDoubleOrNull()?.takeIf { it >= 0.0 }
    }

    /** Plain decimals for a text field, where fraction glyphs are awkward to edit. */
    fun forEditing(value: Double?): String =
        value?.let { String.format(Locale.US, "%.2f", it).trimEnd('0').trimEnd('.') } ?: ""
}

/** The list with the item at [from] moved to [to]; unchanged if either is out of range. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Which photo files to delete as the editor autosaves. */
object PhotoCleanup {
    /**
     * After an automatic save: photos this editor has seen that are neither saved nor still in the
     * draft (a photo picked while the save was running is in the draft but not yet saved).
     */
    fun afterAutosave(known: Set<String>, saved: List<String>, current: List<String>): Set<String> =
        known - saved.toSet() - current.toSet()
}
