package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OptionalIngredientTest {
    private val boiled = PrepStateRef(1, "boiled")
    private val peeled = PrepStateRef(2, "peeled")

    private fun detail(optional: Boolean, vararg states: PrepStateRef) =
        IngredientLine(1, "Potato", states.toList(), optional = optional).detailText

    @Test fun `the grey line says the prep words, then optional`() {
        assertEquals("boiled, peeled · optional", detail(true, boiled, peeled))
        assertEquals("optional", detail(true))
        assertEquals("boiled, peeled", detail(false, boiled, peeled))
        assertEquals("", detail(false))
    }

    @Test fun `an optional egg still makes the recipe non-veg`() {
        val recipe = Recipe(
            ingredients = listOf(IngredientLine(1, "Paneer"), IngredientLine(2, "Egg", nonVeg = true, optional = true)),
        )
        assertEquals(Diet.NON_VEG, recipe.autoDiet)
    }
}
