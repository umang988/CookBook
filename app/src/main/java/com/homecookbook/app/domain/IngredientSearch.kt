package com.homecookbook.app.domain

import java.text.Normalizer

/** A name to search: the English [name] plus Hindi or other [aliases] ("jeera", "zeera"). */
data class SearchItem(val id: Long, val name: String, val aliases: List<String>)

/**
 * Searchable ingredient names, prepared once so each keystroke only compares text: with thousands
 * of built-in ingredients, preparing every name again on each keystroke would make typing lag.
 */
class IngredientIndex(items: List<SearchItem>) {
    private class Entry(val item: SearchItem, val sortName: String, val name: String, val aliases: List<String>) {
        val words: List<String> = (listOf(name) + aliases).flatMap { it.split(' ') }
    }

    private val entries = items.map { item ->
        Entry(item, item.name.lowercase(), IngredientSearch.normalize(item.name), item.aliases.map(IngredientSearch::normalize))
    }
    private val exactNames: Set<String> = entries.flatMapTo(HashSet()) { listOf(it.name) + it.aliases }

    /** Best matches first: exact name or other name, name start, other-name start, any word start, anywhere; then by name. */
    fun search(query: String): List<SearchItem> {
        val q = IngredientSearch.normalize(query)
        if (q.isEmpty()) return entries.sortedBy { it.sortName }.map { it.item }
        return entries
            .mapNotNull { entry -> rank(q, entry)?.let { entry to it } }
            .sortedWith(compareBy<Pair<Entry, Int>> { it.second }.thenBy { it.first.sortName })
            .map { it.first.item }
    }

    /** True when [query] is already some ingredient's name or other name ("aloo" is Potato). */
    fun hasExactName(query: String): Boolean = IngredientSearch.normalize(query) in exactNames

    private fun rank(q: String, entry: Entry): Int? = when {
        entry.name == q || q in entry.aliases -> EXACT
        entry.name.startsWith(q) -> NAME_START
        entry.aliases.any { it.startsWith(q) } -> ALIAS_START
        entry.words.any { it.startsWith(q) } -> WORD_START
        q in entry.name || entry.aliases.any { q in it } -> ANYWHERE
        else -> null
    }

    private companion object {
        const val EXACT = 0
        const val NAME_START = 1
        const val ALIAS_START = 2
        const val WORD_START = 3
        const val ANYWHERE = 4
    }
}

object IngredientSearch {
    fun filter(query: String, items: List<SearchItem>): List<SearchItem> = IngredientIndex(items).search(query)

    private val marks = Regex("""\p{M}+""")
    private val spaces = Regex("""\s+""")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "")
            .lowercase().trim().replace(spaces, " ")
}
