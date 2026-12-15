package com.homecookbook.app.domain

import com.homecookbook.app.domain.MeasureUnit.GRAM
import com.homecookbook.app.domain.MeasureUnit.KILOGRAM
import com.homecookbook.app.domain.MeasureUnit.PIECE
import com.homecookbook.app.domain.MeasureUnit.TEASPOON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeSheetTest {
    private fun line(name: String, planned: Amount = Amount.NONE, actual: Amount = Amount.NONE, vararg states: String) =
        IngredientLine(
            ingredientId = name.hashCode().toLong(),
            ingredientName = name,
            states = states.mapIndexed { i, s -> PrepStateRef(i.toLong(), s) },
            planned = planned,
            actual = actual,
        )

    private fun sheet(vararg lines: IngredientLine) = RecipeSheet.of(Recipe(name = "Aloo jeera", ingredients = lines.toList()))

    @Test fun `actual amount wins, otherwise the first amount, never a tilde`() {
        val rows = sheet(
            line("Potato", planned = Amount(2.0, PIECE), actual = Amount(340.0, GRAM)),
            line("Cumin seeds", planned = Amount(1.0, TEASPOON)),
            line("Salt"),
        ).ingredients
        assertEquals(listOf("340 g", "1 tsp", ""), rows.map { it.amount })
    }

    @Test fun `rows carry their part`() {
        val rows = sheet(line("Salt"), line("Tomato").copy(part = "Sauce")).ingredients
        assertEquals(listOf("", "Sauce"), rows.map { it.part })
    }

    @Test fun `the row name joins the prepared states`() {
        val rows = sheet(line("Potato", Amount.NONE, Amount.NONE, "boiled", "peeled"), line("Ghee")).ingredients
        assertEquals(listOf("Potato, boiled, peeled", "Ghee"), rows.map { it.name })
    }

    @Test fun `an optional row says so after its name`() {
        val rows = sheet(
            line("Cashews", Amount(50.0, MeasureUnit.GRAM), Amount.NONE, "roasted").copy(optional = true),
            line("Salt").copy(optional = true),
        ).ingredients
        assertEquals(listOf(SheetRow("Cashews, roasted (optional)", "50 g"), SheetRow("Salt (optional)", "")), rows)
    }

    @Test fun `the stats line`() {
        assertEquals("Serves 3 · Makes 1.1 kg", RecipeSheet.of(Recipe(servings = 3, weight = Amount(1.1, KILOGRAM))).stats)
        assertEquals("Serves 3", RecipeSheet.of(Recipe(servings = 3)).stats)
        assertNull(RecipeSheet.of(Recipe()).stats)
    }

    @Test fun `blank steps and notes are left out`() {
        val s = RecipeSheet.of(Recipe(name = "Dal", description = "", steps = listOf("Boil", " ", "", "Fry"), notes = "  "))
        assertEquals(listOf("Boil", "Fry"), s.steps)
        assertNull(s.notes)
        assertNull(s.description)
    }

    @Test fun `the title of an unnamed recipe`() {
        assertEquals("Untitled recipe", RecipeSheet.of(Recipe()).title)
    }

    @Test fun `file name`() {
        assertEquals("Aloo jeera.pdf", RecipeSheet.fileName("Aloo jeera"))
        assertEquals("Dal tadka v2.pdf", RecipeSheet.fileName("Dal / tadka: v2?"))
        assertEquals("Recipe.pdf", RecipeSheet.fileName(""))
        assertEquals("Recipe.pdf", RecipeSheet.fileName("///"))
        assertEquals("x".repeat(60) + ".pdf", RecipeSheet.fileName("x".repeat(100)))
        assertEquals("Recipe.pdf", RecipeSheet.of(Recipe(name = "")).fileName)
    }
}
