package com.homecookbook.app.domain

/** An ingredient of the recipe being written, as the Method hints know it. */
data class HintIngredient(val name: String, val otherNames: List<String> = emptyList())

/** One hint in the strip: [text] as it will be inserted; it replaces the [replaces] characters before the cursor. */
data class Hint(val text: String, val replaces: Int, val ingredient: Boolean)

data class HintEdit(val text: String, val cursor: Int)

/**
 * Picks the hints for a step being typed: phrases that continue the words just typed (more words matched first)
 * and this recipe's ingredients. Nothing here changes a step; [apply] is only called for a tapped hint.
 */
object MethodHints {
    const val MAX = 10
    /** The most typed words a phrase is matched against. */
    private const val LONGEST_MATCH = 6
    /** The most typed words an ingredient name is matched against. */
    private const val LONGEST_NAME = 3
    /** An ingredient right after one of these (or at a clause's start mid-step) counts as this many more words. */
    private const val INGREDIENT_BONUS = 2
    private val triggers = setOf("add", "the", "and", "with")
    private val word = Regex("""\S+""")

    private const val UNUSED_INGREDIENT = 0
    private const val OWN_PHRASE = 1
    private const val BUILT_IN_PHRASE = 2
    private const val USED_INGREDIENT = 3

    private class Token(val start: Int, val word: String)
    private class Candidate(val text: String, val start: Int, val score: Int, val group: Int, val order: Int, val ingredient: Boolean)
    private class Ingredient(val order: Int, val forms: List<Pair<String, List<String>>>, val used: Boolean)

    /** [before]: the step's text before the cursor; [steps]: all the recipe's steps (tells which ingredients are used). */
    fun hints(before: String, book: PhraseBook, ingredients: List<HintIngredient>, steps: List<String>): List<Hint> {
        val clauseStart = PhraseText.breaks.findAll(before).lastOrNull()?.range?.last?.plus(1) ?: 0
        val tokens = word.findAll(before, clauseStart).map { Token(it.range.first, IngredientSearch.normalize(it.value)) }.toList()
        val halfTyped = tokens.isNotEmpty() && !before.last().isWhitespace()
        val midStep = before.substring(0, clauseStart).isNotBlank()
        val stepsText = steps.joinToString(" ") { IngredientSearch.normalize(it) }
        val ings = ingredients.mapIndexedNotNull { i, ing ->
            val forms = (listOf(ing.name) + ing.otherNames).filter { it.isNotBlank() }.map { form ->
                form.trim() to IngredientSearch.normalize(form).split(' ')
            }
            if (forms.isEmpty()) null
            else Ingredient(i, forms, forms.any { (_, words) -> containsAtWordStart(stepsText, words.joinToString(" ")) })
        }
        val unused = ings.filter { !it.used }
        val end = before.length
        fun offer(ing: Ingredient, score: Int) =
            Candidate(ing.forms.first().first, end, score, if (ing.used) USED_INGREDIENT else UNUSED_INGREDIENT, ing.order, ingredient = true)

        val candidates = mutableListOf<Candidate>()
        if (tokens.isEmpty()) {
            if (midStep) unused.forEach { candidates += offer(it, INGREDIENT_BONUS) }
            book.entries.asSequence().withIndex().filter { it.value.phrase.opener }.take(MAX * 2).forEach { (i, entry) ->
                candidates += Candidate(entry.phrase.text, end, 0, group(entry), i, ingredient = false)
            }
        } else {
            candidates += phraseMatches(book, tokens, halfTyped)
            candidates += ingredientMatches(ings, tokens, halfTyped, midStep)
            if (!halfTyped && tokens.last().word in triggers) {
                val matched = candidates.filter { it.ingredient }.map { it.order }.toSet()
                unused.filter { it.order !in matched }.forEach { candidates += offer(it, INGREDIENT_BONUS) }
            }
        }
        if (candidates.isEmpty() && !halfTyped) unused.forEach { candidates += offer(it, 0) }

        return candidates
            .sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.group }.thenBy { it.order })
            .distinctBy { IngredientSearch.normalize(it.text) }
            .take(MAX)
            .map { Hint(cased(it.text, before, it.start), end - it.start, it.ingredient) }
    }

    /**
     * Puts a tapped [hint] in at [cursor], with a space after it (not before a space or punctuation). A hint that
     * continues a half-typed word replaces the whole word, also the part after the cursor ("gh|ee" → "ghee").
     */
    fun apply(text: String, cursor: Int, hint: Hint): HintEdit {
        var end = cursor.coerceIn(0, text.length)
        val start = (end - hint.replaces).coerceIn(0, end)
        if (hint.replaces > 0) while (end < text.length && text[end].isWordPart()) end++
        val head = text.substring(0, start)
        val tail = text.substring(end)
        val lead = if (head.isNotEmpty() && !head.last().isWhitespace() && head.last() != '(') " " else ""
        val trail = if (tail.firstOrNull()?.let { it.isWhitespace() || it in ".,;:!?)" } == true) "" else " "
        val inserted = lead + hint.text + trail
        return HintEdit(head + inserted + tail, head.length + inserted.length)
    }

    private fun Char.isWordPart() = isLetterOrDigit() || this in "'’-"

    private fun group(entry: PhraseEntry) = if (entry.phrase.own) OWN_PHRASE else BUILT_IN_PHRASE

    /** Phrases whose first words are the last k typed words (the last one may be half-typed); each keeps its longest k. */
    private fun phraseMatches(book: PhraseBook, tokens: List<Token>, halfTyped: Boolean): List<Candidate> {
        val found = mutableListOf<Candidate>()
        val seen = HashSet<Int>()
        for (k in minOf(LONGEST_MATCH, tokens.size) downTo 1) {
            val typed = tokens.takeLast(k).map { it.word }
            val partial = if (halfTyped) typed.last() else null
            val complete = if (halfTyped) typed.dropLast(1) else typed
            val pool = if (complete.isNotEmpty()) book.byFirstWord[complete.first()].orEmpty().asSequence()
            else book.byFirstWord.asSequence().filter { it.key.startsWith(partial!!) }.flatMap { it.value.asSequence() }
            for (i in pool) {
                if (i in seen) continue
                val entry = book.entries[i]
                if (continues(entry.words, complete, partial)) {
                    seen += i
                    found += Candidate(entry.phrase.text, tokens[tokens.size - k].start, k, group(entry), i, ingredient = false)
                }
            }
        }
        return found
    }

    /** Ingredient names (and other names) the typed words start; a half-typed word may also start a later word of the name. */
    private fun ingredientMatches(ings: List<Ingredient>, tokens: List<Token>, halfTyped: Boolean, midStep: Boolean): List<Candidate> =
        ings.mapNotNull { ing ->
            for (k in minOf(LONGEST_NAME, tokens.size) downTo 1) {
                val typed = tokens.takeLast(k).map { it.word }
                val partial = if (halfTyped) typed.last() else null
                val complete = if (halfTyped) typed.dropLast(1) else typed
                val form = ing.forms.firstOrNull { (_, words) ->
                    continues(words, complete, partial) ||
                        (k == 1 && partial != null && words.drop(1).any { it.startsWith(partial) && it != partial })
                } ?: continue
                val before = tokens.getOrNull(tokens.size - k - 1)?.word
                val bonus = if (before in triggers || (before == null && midStep)) INGREDIENT_BONUS else 0
                return@mapNotNull Candidate(
                    form.first, tokens[tokens.size - k].start, k + bonus,
                    if (ing.used) USED_INGREDIENT else UNUSED_INGREDIENT, ing.order, ingredient = true,
                )
            }
            null
        }

    /** True when [words] start with [complete] and then a word starting with [partial] — and add something to what's typed. */
    private fun continues(words: List<String>, complete: List<String>, partial: String?): Boolean {
        val needed = complete.size + if (partial != null) 1 else 0
        if (words.size < needed) return false
        for (i in complete.indices) if (words[i] != complete[i]) return false
        return if (partial != null) {
            words[complete.size].startsWith(partial) && !(words.size == needed && words.last() == partial)
        } else {
            words.size > complete.size
        }
    }

    /** The first letter follows what was typed; with nothing typed, a capital starts the step or a sentence. */
    private fun cased(text: String, before: String, start: Int): String {
        val first = text.firstOrNull()?.takeIf { it.isLetter() } ?: return text
        val firstWord = text.substringBefore(' ')
        if (firstWord.count { it.isLetter() } >= 2 && firstWord.none { it.isLowerCase() }) return text // MDH, BBQ
        val typed = before.substring(start).firstOrNull { it.isLetter() }
        val upper = typed?.isUpperCase() ?: before.substring(0, start).trimEnd().let { it.isEmpty() || it.last() in ".!?" }
        return (if (upper) first.uppercaseChar() else first.lowercaseChar()) + text.substring(1)
    }

    /** "onions" uses Onion: the name counts when it appears at the start of a word. */
    private fun containsAtWordStart(text: String, name: String): Boolean {
        if (name.isEmpty()) return false
        var i = text.indexOf(name)
        while (i >= 0) {
            if (i == 0 || !text[i - 1].isLetterOrDigit()) return true
            i = text.indexOf(name, i + 1)
        }
        return false
    }
}
