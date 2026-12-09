package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MethodHintsTest {
    private val book = PhraseBook(
        listOf("Heat the ghee, add the cumin and let it crackle.", "Cook until golden brown."),
        listOf("Heat the oil in a kadhai", "until soft", "Serve hot with"),
    )
    private val ings = listOf(
        HintIngredient("Cumin seeds", listOf("jeera", "jiru")),
        HintIngredient("Onion", listOf("pyaz")),
        HintIngredient("Ghee"),
    )

    private fun hints(before: String, steps: List<String> = listOf(before), ingredients: List<HintIngredient> = ings) =
        MethodHints.hints(before, book, ingredients, steps)

    private fun texts(before: String, steps: List<String> = listOf(before), ingredients: List<HintIngredient> = ings) =
        hints(before, steps, ingredients).map { it.text }

    @Test fun `an empty step offers openers, own first`() {
        assertEquals(
            listOf("Heat the ghee", "Add the cumin and let it crackle", "Cook until golden brown", "Heat the oil in a kadhai", "Serve hot with"),
            texts(""),
        )
    }

    @Test fun `typed words pick the phrases that continue them`() {
        assertEquals(listOf(Hint("Heat the ghee", 8, false), Hint("Heat the oil in a kadhai", 8, false)), hints("Heat the"))
    }

    @Test fun `a half-typed word after the offers this recipe's ingredient first`() {
        assertEquals(
            listOf(Hint("cumin seeds", 2, true), Hint("add the cumin and let it crackle", 10, false)),
            hints("Heat the ghee, add the cu"),
        )
    }

    @Test fun `after add the it offers unused ingredients in page order`() {
        val result = hints("Heat the ghee, add the ")
        assertEquals(listOf("cumin seeds", "onion", "add the cumin and let it crackle"), result.map { it.text })
        assertEquals(listOf(0, 0), result.take(2).map { it.replaces })
    }

    @Test fun `another name finds the ingredient as typed`() {
        assertEquals(listOf(Hint("jiru", 2, true)), hints("Fry the ji"))
    }

    @Test fun `a longer phrase match beats a half-typed ingredient`() {
        assertEquals(
            listOf("Cook until golden brown", "until golden brown", "ginger", "garlic"),
            texts("Cook until g", ingredients = listOf(HintIngredient("Ginger"), HintIngredient("Garlic"))),
        )
    }

    @Test fun `a comma starts a clause - unused ingredients, then openers in small letters`() {
        assertEquals(
            listOf(
                "cumin seeds", "onion", "heat the ghee", "add the cumin and let it crackle", "cook until golden brown",
                "heat the oil in a kadhai", "serve hot with",
            ),
            texts("Heat the ghee, "),
        )
    }

    @Test fun `after a full stop hints start with a capital`() {
        assertEquals(listOf("Cumin seeds", "Ghee"), texts("Fry the onion. ").take(2))
    }

    @Test fun `nothing matching falls back to unused ingredients only when no word is half-typed`() {
        assertEquals(listOf("cumin seeds", "onion", "ghee"), texts("Stir well "))
        assertEquals(emptyList<String>(), texts("Stir well xq"))
    }

    @Test fun `no repeats and at most ten`() {
        val single = MethodHints.hints(
            "add the ga", PhraseBook(listOf("Garam masala, salt."), emptyList()), listOf(HintIngredient("Garam masala")), listOf("add the ga"),
        )
        assertEquals(listOf("garam masala"), single.map { it.text })
        val many = MethodHints.hints("Add ", PhraseBook((1..15).map { "Add item$it now." }, emptyList()), emptyList(), listOf("Add "))
        assertEquals(10, many.size)
    }

    @Test fun `a tap replaces the typed words and adds a space`() {
        assertEquals(HintEdit("Heat the ghee ", 14), MethodHints.apply("Heat the gh", 11, Hint("Heat the ghee", 11, false)))
    }

    @Test fun `text after the cursor is kept without a doubled space`() {
        assertEquals(HintEdit("add the cumin seeds and stir", 19), MethodHints.apply("add the cu and stir", 10, Hint("cumin seeds", 2, true)))
        assertEquals(HintEdit("add the cumin seeds, stir", 19), MethodHints.apply("add the cu, stir", 10, Hint("cumin seeds", 2, true)))
    }

    @Test fun `a tap inside a word replaces the rest of that word`() {
        assertEquals(HintEdit("add the cumin seeds and stir", 19), MethodHints.apply("add the cumin and stir", 10, Hint("cumin seeds", 2, true)))
        assertEquals(HintEdit("Heat the ghee ", 14), MethodHints.apply("Heat the gh", 10, Hint("Heat the ghee", 10, false)))
    }

    @Test fun `a hint right after a comma gets a space before it`() {
        assertEquals(HintEdit("Heat the ghee, cumin seeds ", 27), MethodHints.apply("Heat the ghee,", 14, Hint("cumin seeds", 0, true)))
    }

    @Test fun `hints stay quick with 2,000 own steps`() {
        val steps = (1..2_000).map { "Step $it: heat the oil in pan $it, add item $it and cook on low heat for $it minutes." }
        val builtIn = (1..300).map { "Built-in phrase number $it" }
        val big = PhraseBook(steps, builtIn)
        val typed = listOf("add the it", "cook on l", "", "Heat the oil, ", "simmer ", "for 1")
        val ingredients = (1..12).map { HintIngredient("Item $it", listOf("other $it")) }
        repeat(3) { typed.forEach { MethodHints.hints(it, big, ingredients, listOf(it)) } } // warm up the JIT
        val start = System.nanoTime()
        repeat(200) { i -> MethodHints.hints(typed[i % typed.size], big, ingredients, listOf(typed[i % typed.size])) }
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("200 calls took $ms ms", ms < 400)
    }
}
