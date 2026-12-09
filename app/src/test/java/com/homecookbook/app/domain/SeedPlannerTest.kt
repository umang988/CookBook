package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedPlannerTest {
    private val seed = Seed(
        version = 1,
        states = listOf(
            SeedState("boiled", "boiled"), SeedState("peeled", "peeled"),
            SeedState("chopped", "chopped"), SeedState("mashed", "mashed"),
            SeedState("ground", "ground"),
        ),
        categories = listOf(
            SeedCategory("vegetable", "Vegetables", listOf("peeled", "chopped", "boiled")),
            SeedCategory("spice", "Spices", listOf("ground")),
        ),
        ingredients = listOf(
            SeedIngredient("potato", "Potato", listOf("aloo"), "vegetable", extraStates = listOf("mashed", "boiled")),
            SeedIngredient("cumin", "Cumin seeds", listOf("jeera"), "spice"),
            SeedIngredient("salt", "Salt", emptyList(), "spice", states = emptyList()),
        ),
    )

    @Test fun `on an empty phone everything is planned`() {
        val plan = SeedPlanner.plan(seed, existingIngredientKeys = emptySet(), existingStateKeys = emptySet())
        assertEquals(listOf("boiled", "peeled", "chopped", "mashed", "ground"), plan.newStates.map { it.key })
        assertEquals(listOf("potato", "cumin", "salt"), plan.newIngredients.map { it.key })
    }

    @Test fun `ingredient states are its category states then its extras without repeats`() {
        val plan = SeedPlanner.plan(seed, emptySet(), emptySet())
        assertEquals(listOf("peeled", "chopped", "boiled", "mashed"), plan.newIngredients.first().stateKeys)
    }

    @Test fun `an explicit state list replaces the category states`() {
        val plan = SeedPlanner.plan(seed, emptySet(), emptySet())
        assertEquals(emptyList<String>(), plan.newIngredients.single { it.key == "salt" }.stateKeys)
    }

    @Test fun `items already on the phone are left alone`() {
        val plan = SeedPlanner.plan(seed, existingIngredientKeys = setOf("potato"), existingStateKeys = setOf("boiled", "ground"))
        assertEquals(listOf("peeled", "chopped", "mashed"), plan.newStates.map { it.key })
        assertEquals(listOf("cumin", "salt"), plan.newIngredients.map { it.key })
    }

    @Test fun `seed problems are reported`() {
        val broken = seed.copy(
            ingredients = seed.ingredients + SeedIngredient("x", "X", emptyList(), "nope", extraStates = listOf("fried")) +
                SeedIngredient("potato", "Potato again", emptyList(), "vegetable"),
        )
        val problems = SeedPlanner.problems(broken)
        assertTrue(problems.toString(), problems.any { "nope" in it })
        assertTrue(problems.toString(), problems.any { "fried" in it })
        assertTrue(problems.toString(), problems.any { "potato" in it })
        assertEquals(emptyList<String>(), SeedPlanner.problems(seed))
    }

    private fun withItems(vararg items: SeedIngredient) =
        seed.copy(categories = seed.categories + SeedCategory("fruit", "Fruits", emptyList()), ingredients = items.toList())

    @Test fun `a name that is another item's name or other name is a problem`() {
        val problems = SeedPlanner.problems(
            withItems(
                SeedIngredient("brinjal", "Brinjal", listOf("eggplant", "aubergine", "baingan"), "vegetable"),
                SeedIngredient("eggplant", "Eggplant", emptyList(), "vegetable"),
                SeedIngredient("aubergine", "AUBERGINE", emptyList(), "vegetable"),
                SeedIngredient("jalapeno_a", "Jalapeño", emptyList(), "vegetable"),
                SeedIngredient("jalapeno_b", "jalapeno", emptyList(), "vegetable"),
            ),
        )
        assertTrue(problems.toString(), "'Eggplant' (eggplant) is also the name or other name of brinjal" in problems)
        assertTrue(problems.toString(), "'AUBERGINE' (aubergine) is also the name or other name of brinjal" in problems)
        assertTrue(problems.toString(), problems.any { it.startsWith("'jalapeno' (jalapeno_b)") || it.startsWith("'Jalapeño' (jalapeno_a)") })
    }

    @Test fun `two items sharing an other name is not a problem`() {
        val problems = SeedPlanner.problems(
            withItems(
                SeedIngredient("mustard_seeds", "Mustard seeds", listOf("sarson", "rai"), "vegetable"),
                SeedIngredient("mustard_greens", "Mustard greens", listOf("sarson"), "vegetable"),
                SeedIngredient("paneer", "Paneer", listOf("Paneer", "cottage cheese"), "vegetable"),
            ),
        )
        assertEquals(emptyList<String>(), problems)
    }
}
