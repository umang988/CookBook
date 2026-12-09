package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PhraseBookTest {
    private fun texts(book: PhraseBook) = book.phrases.map { it.text }

    @Test fun `a step splits into clauses and the pieces inside them`() {
        val book = PhraseBook(listOf("Heat the ghee, add the cumin and let it crackle. Serve."), emptyList())
        assertEquals(
            listOf(
                Phrase("Heat the ghee", own = true, count = 1, opener = true),
                Phrase("add the cumin and let it crackle", own = true, count = 1, opener = true),
                Phrase("and let it crackle", own = true, count = 1, opener = false),
            ),
            book.phrases,
        )
    }

    @Test fun `then and dashes end a clause and a leading and is dropped`() {
        val book = PhraseBook(listOf("Fry until golden then add salt — and stir well"), emptyList())
        assertEquals(listOf("Fry until golden", "until golden", "add salt", "stir well"), texts(book))
    }

    @Test fun `a phrase used more often comes first, written as first seen`() {
        val book = PhraseBook(listOf("Cook on low heat.", "Simmer on Low Heat.", "Cook on low heat."), emptyList())
        assertEquals(
            listOf("on low heat" to 3, "Cook on low heat" to 2, "Simmer on Low Heat" to 1),
            book.phrases.map { it.text to it.count },
        )
    }

    @Test fun `built-in phrases follow own ones in file order without repeating them`() {
        val book = PhraseBook(listOf("Heat the oil."), listOf("Wash and drain", "heat the oil", "until soft"))
        assertEquals(listOf("Heat the oil", "Wash and drain", "until soft"), texts(book))
        assertEquals(Phrase("Wash and drain", own = false, count = 0, opener = true), book.phrases[1])
        assertEquals(false, book.phrases[2].opener)
    }

    @Test fun `parse skips blanks and comments`() {
        assertEquals(listOf("Heat the oil", "Wash and drain"), PhraseBook.parse("# openers\nHeat the oil\n\n  Wash and drain  \n"))
    }

    @Test fun `plus counts a draft's steps as own`() {
        val book = PhraseBook(listOf("Cook on low heat."), emptyList()).plus(listOf("Simmer on low heat."))
        assertEquals(Phrase("on low heat", own = true, count = 2, opener = false), book.phrases.first())
    }
}
