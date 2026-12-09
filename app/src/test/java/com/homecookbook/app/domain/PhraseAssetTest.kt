package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The built-in Method phrases that ship in the app. */
class PhraseAssetTest {
    private val phrases = PhraseBook.parse(File("src/main/assets/hints/phrases.txt").readText())

    @Test fun `the built-in phrases are usable`() {
        assertTrue("${phrases.size} phrases", phrases.size in 250..400)
        phrases.forEach { line ->
            val words = line.split(Regex("""\s+""")).size
            assertTrue("'$line' has $words words", words in 2..8)
            assertTrue("'$line' ends in punctuation", line.last() !in ".,;:")
        }
        val repeated = phrases.groupBy { IngredientSearch.normalize(it) }.filterValues { it.size > 1 }.keys
        assertEquals(emptySet<String>(), repeated)
        listOf("Heat the oil in a kadhai", "until golden brown", "on low heat", "for 3 whistles", "Serve hot with").forEach {
            assertTrue("missing '$it'", it in phrases)
        }
        assertTrue(phrases.first().first().isUpperCase())
    }
}
