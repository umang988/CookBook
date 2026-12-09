package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientSearchTest {
    private val potato = SearchItem(1, "Potato", listOf("aloo"))
    private val tomato = SearchItem(2, "Tomato", listOf("tamatar"))
    private val cumin = SearchItem(3, "Cumin seeds", listOf("jeera", "zeera"))
    private val greenChilli = SearchItem(4, "Green chilli", listOf("hari mirch"))
    private val chilliPowder = SearchItem(5, "Red chilli powder", listOf("lal mirch"))
    private val chickpeas = SearchItem(6, "Chickpeas", listOf("kabuli chana"))
    private val all = listOf(tomato, potato, cumin, greenChilli, chilliPowder, chickpeas)

    private fun search(q: String) = IngredientSearch.filter(q, all).map { it.name }

    @Test fun `blank query lists everything alphabetically`() {
        assertEquals(
            listOf("Chickpeas", "Cumin seeds", "Green chilli", "Potato", "Red chilli powder", "Tomato"),
            search("  "),
        )
    }

    @Test fun `matches the start of the English name ignoring case`() {
        assertEquals(listOf("Potato"), search("POT"))
    }

    @Test fun `matches the Hindi name`() {
        assertEquals(listOf("Cumin seeds"), search("jeera"))
        assertEquals(listOf("Cumin seeds"), search("zee"))
    }

    @Test fun `name start ranks above word start which ranks above anywhere`() {
        // "Chickpeas" starts with "chi"; both chillies only have a later word starting with it.
        assertEquals(listOf("Chickpeas", "Green chilli", "Red chilli powder"), search("chi"))
        assertEquals(listOf("Potato", "Tomato"), search("ato"))
    }

    @Test fun `alias word start counts as a word start`() {
        assertEquals(listOf("Green chilli", "Red chilli powder"), search("mirch"))
    }

    @Test fun `the index ranks like before`() {
        val index = IngredientIndex(all)
        fun find(q: String) = index.search(q).map { it.name }
        assertEquals(listOf("Chickpeas", "Green chilli", "Red chilli powder"), find("chi"))
        assertEquals(listOf("Potato", "Tomato"), find("ato"))
        assertEquals(listOf("Cumin seeds"), find("zee"))
        assertEquals(listOf("Green chilli", "Red chilli powder"), find("mirch"))
        assertEquals(search("  "), find(""))
    }

    @Test fun `exact name check ignores case and accents`() {
        val index = IngredientIndex(listOf(SearchItem(1, "Jalapeño", listOf("chile jalapeño"))))
        assertTrue(index.hasExactName("jalapeno"))
        assertTrue(index.hasExactName("  CHILE   JALAPENO "))
        assertFalse(index.hasExactName("jalap"))
    }

    @Test fun `an exact name or other name comes first`() {
        val chips = SearchItem(10, "Tortilla chips", listOf("nachos"))
        val tortillas = SearchItem(11, "Flour tortillas", listOf("tortilla", "wraps"))
        val butter = SearchItem(12, "Cocoa butter", emptyList())
        val powder = SearchItem(13, "Cocoa powder", listOf("cocoa"))
        val index = IngredientIndex(listOf(chips, tortillas, butter, powder))
        assertEquals(listOf("Flour tortillas", "Tortilla chips"), index.search("Tortilla").map { it.name })
        assertEquals(listOf("Cocoa powder", "Cocoa butter"), index.search("cocoa").map { it.name })
        assertEquals(listOf("Cocoa butter", "Cocoa powder"), index.search("coc").map { it.name })
    }
}
