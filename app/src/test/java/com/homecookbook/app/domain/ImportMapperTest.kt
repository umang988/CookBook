package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportMapperTest {
    private val softened = PrepStateRef(1, "softened")
    private val sliced = PrepStateRef(2, "sliced")
    private val pitted = PrepStateRef(3, "pitted")
    private val beaten = PrepStateRef(4, "beaten")
    private val states = listOf(softened, sliced, pitted, beaten)

    private fun option(id: Long, name: String, vararg aliases: String) =
        IngredientOption(id, name, aliases.toList(), null, states)

    private val flour = option(1, "Refined flour", "maida", "all-purpose flour")
    private val sugar = option(2, "Sugar", "white sugar")
    private val butter = option(3, "Butter")
    private val egg = option(4, "Egg", "eggs")
    private val plum = option(5, "Plum", "plums")
    private val zest = option(6, "Lemon zest")
    private val baking = option(7, "Baking powder")
    private val brown = option(8, "Brown sugar")
    private val options = listOf(flour, sugar, butter, egg, plum, zest, baking, brown)

    private fun map(answer: ImportAnswer) = ImportMapper.map(answer, options, states)
    private fun ing(vararg lines: AnswerIngredient) = ImportAnswer(found = true, name = "Cake", ingredients = lines.toList())

    @Test
    fun `plum cake answer becomes the expected draft`() {
        val steps = listOf("Preheat.", "Cream butter and sugar.", "Add eggs.", "Fold in flour.", "Top with plums and bake.")
        val answer = ImportAnswer(
            found = true, name = "Plum Cake", description = "A tart cake.", servings = 14, steps = steps,
            notes = "Keeps 3 days.",
            ingredients = listOf(
                AnswerIngredient(written = "2 cups maida", name = "all-purpose flour", listName = "Refined flour", quantity = 2.0, unit = "cup"),
                AnswerIngredient(written = "1 cup white sugar", name = "white sugar", quantity = 1.0, unit = "cup"),
                AnswerIngredient(written = "100 g butter, softened", name = "butter", listName = "Butter", quantity = 100.0, unit = "g", prep = listOf("softened")),
                AnswerIngredient(written = "3 eggs", name = "eggs", quantity = 3.0, unit = "pcs"),
                AnswerIngredient(written = "1 1/4 cups plums, pitted and sliced", name = "plums", quantity = 1.25, unit = "cup", prep = listOf("pitted", "sliced")),
                AnswerIngredient(written = "1 tsp lemon zest", name = "lemon zest", quantity = 1.0, unit = "tsp"),
                AnswerIngredient(written = "1 tsp baking powder", name = "baking powder", quantity = 1.0, unit = "tsp"),
            ),
        )
        val draft = map(answer)
        assertEquals(7, draft.lines.size)
        assertEquals(
            listOf(flour, sugar, butter, egg, plum, zest, baking).map { IngredientTarget.Existing(it) },
            draft.lines.map { it.target },
        )
        assertEquals(Amount(3.0, MeasureUnit.PIECE), draft.lines[3].planned)
        assertEquals(Amount(1.25, MeasureUnit.CUP), draft.lines[4].planned)
        assertEquals(listOf(pitted, sliced), draft.lines[4].states)
        assertEquals(listOf(softened), draft.lines[2].states)
        assertEquals("Keeps 3 days.", draft.notes)
        assertEquals(14, draft.servings)
        assertEquals(steps, draft.steps)
        assertEquals("Plum Cake", draft.name)
        assertEquals("A tart cake.", draft.description)
    }

    @Test
    fun `units the app lacks go to the notes block`() {
        val draft = map(ing(AnswerIngredient(written = "2 sticks butter, cold", name = "butter", listName = "Butter", quantity = 2.0, unit = "stick", extra = "cold")))
        assertEquals(IngredientTarget.Existing(butter), draft.lines[0].target)
        assertEquals(Amount.NONE, draft.lines[0].planned)
        assertTrue(draft.notes.endsWith("Ingredients as written in the file:\n• 2 sticks butter, cold"))
    }

    @Test
    fun `a different name than written is listed`() {
        val draft = map(
            ing(
                AnswerIngredient(written = "unsalted butter", name = "unsalted butter", listName = "Butter"),
                AnswerIngredient(written = "plums", name = "plums"),
            ),
        )
        assertEquals(IngredientTarget.Existing(butter), draft.lines[0].target)
        assertEquals(IngredientTarget.Existing(plum), draft.lines[1].target)
        assertEquals("${ImportMapper.NOTES_HEADING}\n• unsalted butter", draft.notes)
    }

    @Test
    fun `list pick that isn't on the list falls back to the written name`() {
        val draft = map(ing(AnswerIngredient(written = "plum jam", name = "plum jam", listName = "Plum jam")))
        assertEquals(IngredientTarget.New("Plum jam"), draft.lines[0].target)
    }

    @Test
    fun `parts come from the answer, cleaned`() {
        val sixty = "a".repeat(60)
        val parts = listOf("", "For the sauce:", "  pizza  dough ", sixty)
        val draft = map(ing(*parts.map { AnswerIngredient(written = "1 cup sugar", name = "sugar", quantity = 1.0, unit = "cup", part = it) }.toTypedArray()))
        assertEquals(listOf("", "Sauce", "Pizza dough", "A" + "a".repeat(39)), draft.lines.map { it.part })
    }

    private fun cashews(optional: Boolean = false, extra: String = "") = map(
        ing(AnswerIngredient(written = "50 g cashews (optional)", name = "cashews", quantity = 50.0, unit = "g", extra = extra, optional = optional)),
    )

    @Test
    fun `optional comes from the answer`() {
        assertEquals(true, cashews(optional = true).lines.single().optional)
        assertEquals("", cashews(optional = true).notes)
    }

    @Test
    fun `a line that says optional but was not flagged goes to the notes`() {
        val draft = cashews()
        assertEquals(false, draft.lines.single().optional)
        assertEquals("${ImportMapper.NOTES_HEADING}\n• 50 g cashews (optional)", draft.notes)
    }

    @Test
    fun `optional left in the name is taken out and marks the line`() {
        for (name in listOf("butter (optional)", "Butter, optional", "optional: butter", "optional butter")) {
            val draft = map(ing(AnswerIngredient(written = "10 g butter (optional)", name = name, quantity = 10.0, unit = "g")))
            assertEquals(name, IngredientTarget.Existing(butter), draft.lines.single().target)
            assertEquals(name, true, draft.lines.single().optional)
            assertEquals(name, "", draft.notes)
        }
        val new = map(ing(AnswerIngredient(written = "50 g cashews (optional)", name = "cashews (optional)", quantity = 50.0, unit = "g", optional = true)))
        assertEquals(IngredientTarget.New("Cashews"), new.lines.single().target)
    }

    @Test
    fun `optional left in extra still marks the line and adds no note`() {
        for (extra in listOf("(optional)", "Optional", "optional:", " - optional")) {
            val draft = cashews(extra = extra)
            assertEquals(extra, true, draft.lines.single().optional)
            assertEquals(extra, "", draft.notes)
        }
    }

    @Test
    fun `optional with other extra words is marked and still listed`() {
        val draft = cashews(extra = "optional, or use almonds")
        assertEquals(true, draft.lines.single().optional)
        assertEquals("${ImportMapper.NOTES_HEADING}\n• 50 g cashews (optional)", draft.notes)
    }

    @Test
    fun `an optional extra amount does not make the ingredient optional`() {
        val draft = map(
            ing(AnswerIngredient(written = "100 g butter, plus optional extra for greasing", name = "butter", quantity = 100.0, unit = "g", extra = "plus optional extra for greasing")),
        )
        assertEquals(false, draft.lines.single().optional)
        assertEquals("${ImportMapper.NOTES_HEADING}\n• 100 g butter, plus optional extra for greasing", draft.notes)
    }

    private fun partsOf(vararg parts: String) =
        map(ing(*parts.map { AnswerIngredient(written = "1 cup sugar", name = "sugar", quantity = 1.0, unit = "cup", part = it) }.toTypedArray()))
            .lines.map { it.part }

    @Test
    fun `a line with no part after a heading stays under that heading`() {
        // Each line's part is the nearest heading above it; lines before the first heading have none.
        assertEquals(listOf("", "Sauce", "Sauce", "Dough", "Dough"), partsOf("", "Sauce", "", "Dough", ""))
    }

    @Test
    fun `a heading in capitals reads as a sentence`() {
        assertEquals(listOf("Sauce", "Pizza dough", "Gravy", "BBQ sauce"), partsOf("  SAUCE ", "PIZZA DOUGH", "FOR THE GRAVY:", "BBQ sauce"))
    }

    @Test
    fun `headings no longer copy the whole list into notes`() {
        val clean = AnswerIngredient(written = "2 cups maida", name = "maida", quantity = 2.0, unit = "cup", part = "Dough")
        assertEquals("", map(ing(clean)).notes)
        val odd = AnswerIngredient(written = "2-3 limes", name = "limes", quantity = 2.0, unit = "pcs", part = "Topping", extra = "2-3")
        val notes = map(ing(clean, odd)).notes
        assertEquals("${ImportMapper.NOTES_HEADING}\n• 2-3 limes", notes)
    }

    @Test
    fun `blank name, odd servings and empty steps are cleaned`() {
        val base = ImportAnswer(found = true, name = "  ", steps = listOf("", " Mix. "))
        val draft = map(base)
        assertEquals(ImportMapper.UNTITLED, draft.name)
        assertEquals(listOf("Mix."), draft.steps)
        assertEquals(null, draft.servings)
        assertEquals(null, map(base.copy(servings = 140)).servings)
        assertEquals(99, map(base.copy(servings = 99)).servings)
    }

    @Test
    fun `to taste and unknown prep words`() {
        val draft = map(ing(AnswerIngredient(written = "salt to taste, freshly ground", name = "salt", unit = "to_taste", prep = listOf("to taste", "freshly ground"))))
        assertEquals(Amount(null, MeasureUnit.TO_TASTE), draft.lines[0].planned)
        assertEquals(emptyList<PrepStateRef>(), draft.lines[0].states)
        assertEquals(IngredientTarget.New("Salt"), draft.lines[0].target)
        assertTrue(draft.notes.contains("• salt to taste, freshly ground"))
    }

    @Test
    fun `notes and block are joined by a blank line`() {
        val draft = map(ing(AnswerIngredient(written = "a pinch of mace", name = "mace", quantity = 1.0, unit = "dash")).copy(notes = " Serve warm. "))
        assertEquals("Serve warm.\n\n${ImportMapper.NOTES_HEADING}\n• a pinch of mace", draft.notes)
    }

    // ---- final fix wave ----

    private val onion = option(20, "Onion")
    private val tomato = option(21, "Tomato")
    private val berry = option(22, "Berry")
    private val plain = listOf(onion, tomato, berry, butter)

    private fun mapPlain(vararg lines: AnswerIngredient) = ImportMapper.map(ing(*lines), plain, states)

    @Test
    fun `plural names are the same ingredient and are not listed`() {
        val d = mapPlain(
            AnswerIngredient(written = "2 onions", name = "onions", quantity = 2.0, unit = "pcs"),
            AnswerIngredient(written = "3 Tomatoes", name = "Tomatoes", quantity = 3.0, unit = "pcs"),
            AnswerIngredient(written = "1 cup berries", name = "berries", quantity = 1.0, unit = "cup"),
            AnswerIngredient(written = "1 Onions", name = "Onions", quantity = 1.0, unit = "pcs"),
        )
        assertEquals(listOf(onion, tomato, berry, onion).map { IngredientTarget.Existing(it) }, d.lines.map { it.target })
        assertEquals("", d.notes)
    }

    @Test
    fun `listName with a plural written name is not listed`() {
        val d = mapPlain(AnswerIngredient(written = "2 onions", name = "onions", listName = "Onion", quantity = 2.0, unit = "pcs"))
        assertEquals(IngredientTarget.Existing(onion), d.lines[0].target)
        assertEquals("", d.notes)
    }

    @Test
    fun `a singular listed name matches a plural pick`() {
        val d = ImportMapper.map(
            ing(AnswerIngredient(written = "1 berry", name = "berry", listName = "Berries", quantity = 1.0, unit = "pcs")),
            listOf(option(23, "Berries")), states,
        )
        assertEquals("", d.notes)
    }

    @Test
    fun `a different describing word is still listed`() {
        val d = mapPlain(AnswerIngredient(written = "100 g unsalted butter", name = "unsalted butter", listName = "Butter", quantity = 100.0, unit = "g"))
        assertTrue(d.notes.contains("• 100 g unsalted butter"))
    }

    @Test
    fun `a numeric range in the written text is listed even with a quantity`() {
        for (w in listOf("2-3 green chillies", "1–2 green chillies", "2 to 3 green chillies", "२-३ green chillies")) {
            val d = mapPlain(AnswerIngredient(written = w, name = "green chillies", quantity = 2.0, unit = "pcs"))
            assertTrue(w, d.notes.contains("• $w"))
        }
        val plainLine = mapPlain(AnswerIngredient(written = "2 green chillies", name = "green chillies", quantity = 2.0, unit = "pcs"))
        assertEquals("", plainLine.notes)
    }

    @Test
    fun `to taste with a number is listed`() {
        val d = mapPlain(AnswerIngredient(written = "2 pinches salt, to taste", name = "salt", quantity = 2.0, unit = "to_taste"))
        assertTrue(d.notes.contains("• 2 pinches salt, to taste"))
        val bare = mapPlain(AnswerIngredient(written = "salt to taste", name = "salt", unit = "to_taste"))
        assertEquals("", bare.notes)
    }
}
