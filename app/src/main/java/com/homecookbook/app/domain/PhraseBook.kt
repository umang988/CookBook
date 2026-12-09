package com.homecookbook.app.domain

/** A phrase to offer while typing a step. [own]: from the user's steps; [count]: times seen (0 for built-in); [opener]: may start a step. */
data class Phrase(val text: String, val own: Boolean, val count: Int, val opener: Boolean)

/** A phrase with its normalised words, worked out once so matching never re-normalises the book. */
internal class PhraseEntry(val phrase: Phrase, val key: String, val words: List<String>)

/**
 * The phrases Method hints come from: the user's own steps, split into clauses and the pieces inside them and
 * counted (most used first), then the built-in list in its file order.
 */
class PhraseBook private constructor(
    /** The user's phrases by normalised text, in the order first seen. */
    private val tallies: Map<String, Tally>,
    private val builtIn: List<PhraseEntry>,
) {
    constructor(ownSteps: List<String>, builtIn: List<String>) :
        this(tally(ownSteps, emptyMap()), builtIn.map { builtInEntry(it) })

    private data class Tally(val text: String, val key: String, val words: List<String>, val count: Int, val opener: Boolean, val order: Int)

    internal val entries: List<PhraseEntry> by lazy {
        val own = tallies.values
            .sortedWith(compareByDescending<Tally> { it.count }.thenBy { it.order })
            .map { PhraseEntry(Phrase(it.text, own = true, count = it.count, opener = it.opener), it.key, it.words) }
        own + builtIn.filter { it.key !in tallies }.distinctBy { it.key }
    }

    /** Positions in [entries] by each phrase's first word, so typing only looks at phrases that can match. */
    internal val byFirstWord: Map<String, List<Int>> by lazy { entries.indices.groupBy { entries[it].words.first() } }

    /** Own phrases (most used first, then first seen), then built-in ones that aren't own (file order). */
    val phrases: List<Phrase> by lazy { entries.map { it.phrase } }

    /** This book plus [steps]' phrases counted as own; only [steps] are split. */
    fun plus(steps: List<String>): PhraseBook = if (steps.isEmpty()) this else PhraseBook(tally(steps, tallies), builtIn)

    companion object {
        val EMPTY = PhraseBook(emptyList(), emptyList())

        /** One phrase per line; blank lines and lines starting with # are skipped. */
        fun parse(asset: String): List<String> =
            asset.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

        private fun tally(steps: List<String>, start: Map<String, Tally>): Map<String, Tally> {
            val map = LinkedHashMap(start)
            for (step in steps) {
                for (piece in PhraseText.pieces(step)) {
                    val old = map[piece.key]
                    map[piece.key] = old?.copy(count = old.count + 1, opener = old.opener || piece.opener)
                        ?: Tally(piece.text, piece.key, piece.words, 1, piece.opener, map.size)
                }
            }
            return map
        }

        /** A built-in line written with a capital can start a step; one in lower case only continues one. */
        private fun builtInEntry(text: String): PhraseEntry {
            val key = IngredientSearch.normalize(text)
            return PhraseEntry(Phrase(text, own = false, count = 0, opener = text.first().isUpperCase()), key, key.split(' '))
        }
    }
}

/** How step text is cut into phrases: clauses end at punctuation, dashes and "then". */
internal object PhraseText {
    val breaks = Regex("""[.,;:!?()\n—–]| - |(?i:\bthen\b)""")
    private val spaces = Regex("""\s+""")
    private val connectors = setOf("until", "till", "for", "on", "over", "in", "into", "with", "and")
    private val dropped = setOf("and", "or")
    private val sizes = 2..8

    class Piece(val text: String, val key: String, val words: List<String>, val opener: Boolean)

    /** Each clause (a leading "and" dropped) can start a step; pieces from a connector word to the clause's end only continue one. */
    fun pieces(step: String): List<Piece> = buildList {
        for (raw in step.split(breaks)) {
            var words = raw.trim().split(spaces).filter { it.isNotEmpty() }
            if (words.isNotEmpty() && IngredientSearch.normalize(words.first()) in dropped) words = words.drop(1)
            if (words.size in sizes) add(piece(words, opener = true))
            for (i in 1 until words.size) {
                if (words.size - i in sizes && IngredientSearch.normalize(words[i]) in connectors) add(piece(words.drop(i), opener = false))
            }
        }
    }

    private fun piece(words: List<String>, opener: Boolean): Piece {
        val text = words.joinToString(" ")
        val key = IngredientSearch.normalize(text)
        return Piece(text, key, key.split(' '), opener)
    }
}
