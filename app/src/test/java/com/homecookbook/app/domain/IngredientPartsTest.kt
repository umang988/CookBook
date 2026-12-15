package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientPartsTest {
    private fun l(name: String, part: String = "") = IngredientLine(name.hashCode().toLong(), name, part = part)

    private fun names(rows: List<IngredientRow>) = rows.map {
        when (it) {
            is IngredientRow.Title -> "#" + it.part + if (it.empty) "(empty)" else ""
            is IngredientRow.Line -> it.line.ingredientName
        }
    }

    private fun line(name: String) = IngredientRow.Line(0, l(name))
    private fun title(part: String) = IngredientRow.Title(part)

    @Test fun `quick picks are the agreed list in order`() {
        assertEquals(
            listOf("Dough", "Sauce", "Toppings", "Filling", "Gravy", "Marinade", "Tadka", "Batter", "Garnish"),
            IngredientParts.suggestions,
        )
    }

    @Test fun `cleanName tidies what was typed`() {
        assertEquals("Dough", IngredientParts.cleanName("  for the dough: "))
        assertEquals("Pizza sauce", IngredientParts.cleanName("pizza   sauce"))
        assertEquals("Sauce", IngredientParts.cleanName("For Sauce"))
        assertNull(IngredientParts.cleanName("   "))
        assertNull(IngredientParts.cleanName(":"))
        assertEquals(40, IngredientParts.cleanName("a".repeat(60))!!.length)
    }

    @Test fun `rows of lines without parts have no titles`() {
        assertEquals(listOf("Tomato", "Salt"), names(IngredientParts.rows(listOf(l("Tomato"), l("Salt")), emptyList())))
    }

    @Test fun `a title wherever the part changes`() {
        val lines = listOf(l("Tomato", "Sauce"), l("Garlic", "Sauce"), l("Maida", "Dough"))
        assertEquals(listOf("#Sauce", "Tomato", "Garlic", "#Dough", "Maida"), names(IngredientParts.rows(lines, emptyList())))
        val mixed = listOf(l("Salt"), l("Tomato", "Sauce"))
        assertEquals(listOf("Salt", "#Sauce", "Tomato"), names(IngredientParts.rows(mixed, emptyList())))
    }

    @Test fun `an empty part shows at its place`() {
        val rows = IngredientParts.rows(listOf(l("Tomato", "Sauce")), listOf(EmptyPart("Toppings", 1)))
        assertEquals(listOf("#Sauce", "Tomato", "#Toppings(empty)"), names(rows))
    }

    @Test fun `fromRows gives each line the nearest title above`() {
        val (lines, empty) = IngredientParts.fromRows(listOf(line("Salt"), title("Sauce"), line("Tomato")))
        assertEquals(listOf("", "Sauce"), lines.map { it.part })
        assertEquals(emptyList<EmptyPart>(), empty)
    }

    @Test fun `a title with nothing under it becomes an empty part`() {
        val (lines, empty) = IngredientParts.fromRows(
            listOf(title("A"), line("x"), title("B"), title("C"), line("y")),
        )
        assertEquals(listOf(EmptyPart("B", 1)), empty)
        assertEquals(listOf("A", "C"), lines.map { it.part })
    }

    @Test fun `round trip keeps rows`() {
        val shapes = listOf(
            IngredientParts.rows(listOf(l("Tomato", "Sauce"), l("Maida", "Dough")), emptyList()),
            IngredientParts.rows(listOf(l("Tomato"), l("Salt")), emptyList()),
            IngredientParts.rows(listOf(l("Tomato", "Sauce")), listOf(EmptyPart("Toppings", 1))),
            IngredientParts.rows(listOf(l("Tomato", "Sauce")), listOf(EmptyPart("Sauce", 0))),
        )
        for (r in shapes) {
            val (lines, empty) = IngredientParts.fromRows(r)
            assertEquals(names(r), names(IngredientParts.rows(lines, empty)))
        }
    }

    @Test fun `dragging the only line out of a middle part leaves it empty, not gone`() {
        val rows = IngredientParts.rows(listOf(l("Tomato", "Sauce"), l("Maida", "Dough"), l("Cheese", "Top")), emptyList())
        val (lines, empty) = IngredientParts.fromRows(rows.moved(3, 2))
        assertEquals(
            listOf("#Sauce", "Tomato", "Maida", "#Dough(empty)", "#Top", "Cheese"),
            names(IngredientParts.rows(lines, empty)),
        )
    }

    @Test fun `a part added twice keeps both titles, the line under the second`() {
        // Add part Sauce twice, then pick Tomato: the new line goes under the last title.
        val added = listOf(IngredientRow.Title("Sauce", empty = true), IngredientRow.Title("Sauce", empty = true), line("Tomato"))
        val (lines, empty) = IngredientParts.fromRows(added)
        val rows = IngredientParts.rows(lines, empty)
        assertEquals(listOf("#Sauce(empty)", "#Sauce", "Tomato"), names(rows))
        val (again, emptyAgain) = IngredientParts.fromRows(rows)
        assertEquals(names(rows), names(IngredientParts.rows(again, emptyAgain)))
    }

    @Test fun `numbers restart in each run, so separate parts with the same name count apart`() {
        assertEquals(listOf(1, 1, 1), IngredientParts.numbers(listOf("Sauce", "Dough", "Sauce")))
        assertEquals(listOf(1, 2, 1, 1, 2), IngredientParts.numbers(listOf("Sauce", "Sauce", "Dough", "Sauce", "Sauce")))
        assertEquals(listOf(1, 2, 1, 2), IngredientParts.numbers(listOf("", "", "Sauce", "Sauce")))
    }

    @Test fun `without parts the numbers run 1 to N`() {
        assertEquals(listOf(1, 2, 3, 4), IngredientParts.numbers(listOf("", "", "", "")))
        assertEquals(emptyList<Int>(), IngredientParts.numbers(emptyList()))
    }

    @Test fun `runs groups neighbours with the same part`() {
        assertEquals(
            listOf(PartRun("", 0..1), PartRun("Sauce", 2..3), PartRun("Dough", 4..4), PartRun("Sauce", 5..5)),
            IngredientParts.runs(listOf("", "", "Sauce", "Sauce", "Dough", "Sauce")),
        )
        assertEquals(emptyList<PartRun>(), IngredientParts.runs(emptyList()))
    }
}
