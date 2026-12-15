package com.homecookbook.app.domain

/** Turns Gemini's answer into a draft against the app's ingredient list; no network, no Android. */
object ImportMapper {
    const val NOTES_HEADING = "Ingredients as written in the file:"
    const val UNTITLED = "Imported recipe"

    fun map(answer: ImportAnswer, options: List<IngredientOption>, states: List<PrepStateRef>): ImportDraft {
        val index = IngredientIndex(options.map { SearchItem(it.id, it.name, it.aliases) })
        val byId = options.associateBy { it.id }
        val byName = options.associateBy { IngredientSearch.normalize(it.name) }

        val lines = ArrayList<ImportLine>()
        val listed = ArrayList<String>()
        // Each line's part is the nearest heading above it: a line given no part after a heading stays under it.
        var lastPart = ""
        for (ing in answer.ingredients) {
            val part = partName(ing.part) ?: lastPart
            lastPart = part
            val written = ing.written.trim()
            val name = ing.name.replace(OPTIONAL_IN_NAME, "").trim().ifEmpty { written }
            if (name.isEmpty()) continue

            val option = byName[IngredientSearch.normalize(ing.listName)]
                ?: (listOf(name) + singulars(name)).firstOrNull { index.hasExactName(it) }
                    ?.let { index.search(it).firstOrNull() }?.let { byId[it.id] }
            val target = option?.let { IngredientTarget.Existing(it) } ?: IngredientTarget.New(capitalise(name))

            val amount = amountOf(ing)
            val matched = ing.prep.map { word -> states.firstOrNull { it.name.equals(word.trim(), ignoreCase = true) } }
            val keptStates = matched.filterNotNull().distinct()

            val wanted = IngredientSearch.normalize(name)
            val nameDiffers = option != null &&
                (listOf(option.name) + option.aliases).none { sameName(IngredientSearch.normalize(it), wanted) }
            val toTasteNumber = ing.quantity > 0 && ing.unit.trim().lowercase() == MeasureUnit.TO_TASTE.code
            val lostAmount = (amount == Amount.NONE && (ing.quantity > 0 || ing.unit.isNotBlank())) || toTasteNumber
            val isRange = RANGE.containsMatchIn(written)
            // Gemini should flag it, but may leave the word in extra or in the name instead.
            val (optionalWords, otherExtra) = ing.extra.split(PHRASE_BREAK).map { phrase -> phrase.trim { it.isWhitespace() || it == '-' } }
                .filter { it.isNotEmpty() }.partition { it.equals("optional", ignoreCase = true) }
            val optional = ing.optional || optionalWords.isNotEmpty() || OPTIONAL_IN_NAME.containsMatchIn(ing.name)
            // Said on the line but flagged nowhere: not ticked, since it may be about something else on the line ("plus
            // extra for greasing (optional)"), but kept in the notes.
            val missedOptional = !optional && written.contains("optional", ignoreCase = true)
            if (missedOptional || otherExtra.isNotEmpty() || lostAmount || isRange || matched.any { it == null } || nameDiffers) listed += written

            lines += ImportLine(target, keptStates, amount, part, optional)
        }

        val blockLines = listed.filter { it.isNotEmpty() }
        val block = if (blockLines.isEmpty()) "" else (listOf(NOTES_HEADING) + blockLines.map { "• $it" }).joinToString("\n")

        return ImportDraft(
            name = answer.name.trim().ifEmpty { UNTITLED },
            description = answer.description.trim(),
            servings = answer.servings.takeIf { it in 1..99 },
            steps = answer.steps.map { it.trim() }.filter { it.isNotEmpty() },
            notes = listOf(answer.notes.trim(), block).filter { it.isNotEmpty() }.joinToString("\n\n"),
            lines = lines,
        )
    }

    private fun amountOf(ing: AnswerIngredient): Amount {
        val unit = MeasureUnit.fromCode(ing.unit.trim().lowercase()) ?: return Amount.NONE
        return when {
            !unit.takesQuantity -> Amount(null, unit)
            ing.quantity > 0 -> Amount(ing.quantity, unit)
            else -> Amount.NONE
        }
    }

    /** Names that differ only by a plural ending (s, es, ies/y) are the same ingredient. */
    private fun sameName(a: String, b: String): Boolean = a == b || b in singulars(a) || a in singulars(b)

    private fun singulars(name: String): List<String> = buildList {
        if (name.length > 3 && name.endsWith("ies")) add(name.dropLast(3) + "y")
        if (name.length > 3 && name.endsWith("es")) add(name.dropLast(2))
        if (name.length > 2 && name.endsWith("s")) add(name.dropLast(1))
    }

    /** "2-3", "1–2", "2 to 3" in ASCII or Devanagari digits: an amount a single number can't hold. */
    private val RANGE = Regex("""[0-9०-९]\s*(?:[-–—]|\bto\b)\s*[0-9०-९]""")

    /** What separates phrases in "optional, or use almonds". A hyphen only between spaces, so "non-optional" stays whole. */
    private val PHRASE_BREAK = Regex("""[()\[\],;:.*–—]|\s-\s""")

    /** "cashews (optional)", "cashews, optional", "optional: cashews": the word is about the line, not the ingredient's name. */
    private val OPTIONAL_IN_NAME = Regex("""(?i)\s*[(\[]\s*optional\s*[)\]]|^\s*optional\b[\s:,–—-]*|[\s:,–—-]+optional\s*$""")

    private fun capitalise(text: String): String = text.replaceFirstChar { it.uppercase() }

    /** A heading as a part name; one written in capitals ("PIZZA DOUGH") reads as "Pizza dough". Null when blank. */
    private fun partName(heading: String): String? {
        val capitals = heading.any { it.isLetter() } && heading.none { it.isLowerCase() }
        return IngredientParts.cleanName(if (capitals) heading.lowercase() else heading)
    }
}
