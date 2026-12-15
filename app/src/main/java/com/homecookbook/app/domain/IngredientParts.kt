package com.homecookbook.app.domain

/** A part title with no lines yet, placed just before line [beforeLine] (== line count: at the end). Editor-only, never saved. */
data class EmptyPart(val name: String, val beforeLine: Int)

/** What the editor lists: a part title or an ingredient line (with its index in the saved list). */
sealed interface IngredientRow {
    data class Title(val part: String, val empty: Boolean = false) : IngredientRow
    data class Line(val index: Int, val line: IngredientLine) : IngredientRow
}

/** A stretch of neighbouring lines in the same part. */
data class PartRun(val part: String, val indices: IntRange)

/** Parts are stored as a name on each line; titles only exist as rows while editing or reading. */
object IngredientParts {
    const val MAX_NAME = 40

    val suggestions: List<String> = listOf("Dough", "Sauce", "Toppings", "Filling", "Gravy", "Marinade", "Tadka", "Batter", "Garnish")

    private val leadIn = Regex("""^for\s+(the\s+)?""", RegexOption.IGNORE_CASE)

    /** A typed part name tidied up ("for the dough:" -> "Dough"); null when nothing is left. */
    fun cleanName(raw: String): String? {
        val name = raw.trim().trimEnd(':').replace(leadIn, "")
            .trim().replace(Regex("""\s+"""), " ")
        if (name.isEmpty()) return null
        return name.replaceFirstChar { it.uppercase() }.take(MAX_NAME).trimEnd()
    }

    /** Lines with a title wherever the part changes, plus titles of parts that have no lines yet. */
    fun rows(lines: List<IngredientLine>, empty: List<EmptyPart>): List<IngredientRow> {
        val out = mutableListOf<IngredientRow>()
        var current = ""
        fun titleOf(part: String, isEmpty: Boolean) {
            out += IngredientRow.Title(part, isEmpty)
            current = part
        }
        lines.forEachIndexed { i, line ->
            val emptiesBefore = empty.filter { it.beforeLine == i }
            emptiesBefore.forEach { titleOf(it.name, true) }
            // An empty title just above has no lines, so the line needs its own title even under the same name.
            if (line.part.isNotBlank() && (line.part != current || emptiesBefore.isNotEmpty())) titleOf(line.part, false)
            out += IngredientRow.Line(i, line)
        }
        empty.filter { it.beforeLine >= lines.size }.forEach { titleOf(it.name, true) }
        return out
    }

    /** The reverse of [rows]: each line takes the nearest title above it; a title with no line under it is kept as an empty part. */
    fun fromRows(rows: List<IngredientRow>): Pair<List<IngredientLine>, List<EmptyPart>> {
        val lines = mutableListOf<IngredientLine>()
        val empty = mutableListOf<EmptyPart>()
        var current = ""
        var pending: String? = null
        for (row in rows) {
            when (row) {
                is IngredientRow.Title -> {
                    pending?.let { empty += EmptyPart(it, lines.size) }
                    pending = row.part
                    current = row.part
                }
                is IngredientRow.Line -> {
                    pending = null
                    lines += row.line.copy(part = current)
                }
            }
        }
        pending?.let { empty += EmptyPart(it, lines.size) }
        return lines to empty
    }

    /** Each entry's number in a shared PDF: counting starts again at 1 in each run, so with no parts it is 1…N. */
    fun numbers(parts: List<String>): List<Int> = runs(parts).flatMap { run -> run.indices.map { it - run.indices.first + 1 } }

    /** Neighbouring entries with the same part, as index ranges. */
    fun runs(parts: List<String>): List<PartRun> {
        val out = mutableListOf<PartRun>()
        var start = 0
        for (i in 1..parts.size) {
            if (i == parts.size || parts[i] != parts[start]) {
                out += PartRun(parts[start], start until i)
                start = i
            }
        }
        return out
    }
}
