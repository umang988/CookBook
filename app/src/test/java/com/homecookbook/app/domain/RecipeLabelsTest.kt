package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeLabelsTest {
    // --- how labels are stored

    @Test fun `meals are stored in list order without repeats`() {
        assertEquals("breakfast|dinner", LabelCodec.encode(listOf(Meal.DINNER, Meal.BREAKFAST, Meal.DINNER)))
    }

    @Test fun `stored meals and courses read back, unknown words dropped`() {
        assertEquals(listOf(Meal.LUNCH, Meal.SNACK), LabelCodec.meals("snack|brunch|lunch"))
        assertEquals(listOf(Course.MAIN_COURSE), LabelCodec.courses("main_course"))
        assertEquals(emptyList<Meal>(), LabelCodec.meals(""))
    }

    @Test fun `main ingredient names are stored as typed, blanks dropped`() {
        assertEquals("Paneer|Soya chunks", LabelCodec.encodeNames(listOf("Paneer", " ", "Soya chunks")))
        assertEquals(listOf("Paneer", "Soya chunks"), LabelCodec.names("Paneer||Soya chunks"))
        assertEquals(emptyList<String>(), LabelCodec.names(""))
    }

    @Test fun `diet codes read back`() {
        assertEquals(Diet.NON_VEG, Diet.fromCode("non_veg"))
        assertNull(Diet.fromCode(null))
        assertNull(Diet.fromCode("vegan"))
    }

    // --- veg or non-veg from the ingredients

    @Test fun `a recipe with no ingredients is neither`() {
        assertNull(Diet.fromIngredients(emptyList()))
    }

    @Test fun `only veg ingredients make it veg, one non-veg makes it non-veg`() {
        assertEquals(Diet.VEG, Diet.fromIngredients(listOf(false, false)))
        assertEquals(Diet.NON_VEG, Diet.fromIngredients(listOf(false, true)))
    }

    @Test fun `meat, fish and egg are non-veg`() {
        assertTrue(NonVegIngredients.isNonVeg(category = "meat", builtInKey = "chicken_breast"))
        assertTrue(NonVegIngredients.isNonVeg(category = "seafood", builtInKey = "prawns"))
        assertTrue(NonVegIngredients.isNonVeg(category = "egg", builtInKey = "egg"))
    }

    @Test fun `non-veg items filed under other groups are non-veg too`() {
        assertTrue(NonVegIngredients.isNonVeg(category = "sauce", builtInKey = "fish_sauce"))
        assertTrue(NonVegIngredients.isNonVeg(category = "baking", builtInKey = "gelatin"))
        assertTrue(NonVegIngredients.isNonVeg(category = "pantry", builtInKey = "chicken_stock"))
        assertTrue(NonVegIngredients.isNonVeg(category = "pasta_noodle", builtInKey = "egg_noodles"))
    }

    @Test fun `fats, sauces, pastes and baked goods made with meat, fish or egg are non-veg`() {
        val keys = listOf(
            "duck_fat", "hollandaise", "bearnaise", "tartare_sauce", "thousand_island", "salad_cream", "taramasalata",
            "thai_red_curry_paste", "tom_yum_paste", "laksa_paste", "sacha_sauce", "kimchi", "furikake",
            "ladyfingers", "sponge_cake", "brioche", "challah", "jelly_crystals", "collagen", "pelmeni", "spaetzle",
        )
        assertEquals(emptyList<String>(), keys.filterNot { NonVegIngredients.isNonVeg(category = "sauce", builtInKey = it) })
    }

    @Test fun `every non-veg key is a real built-in ingredient`() {
        val seedKeys = SeedParser.parse(java.io.File("src/main/assets/seed/ingredients.json").readText()).ingredients.map { it.key }.toSet()
        assertEquals(emptyList<String>(), NonVegIngredients.builtInKeys.filterNot { it in seedKeys })
    }

    @Test fun `veg items and people's own ingredients are veg`() {
        assertFalse(NonVegIngredients.isNonVeg(category = "dairy", builtInKey = "ghee"))
        assertFalse(NonVegIngredients.isNonVeg(category = "ground_spice", builtInKey = "chicken_masala"))
        assertFalse(NonVegIngredients.isNonVeg(category = "sauce", builtInKey = "eggless_mayo"))
        assertFalse(NonVegIngredients.isNonVeg(category = null, builtInKey = null))
    }

    // --- main ingredients

    @Test fun `a typed main ingredient takes the spelling already in use`() {
        val known = listOf("Paneer", "Soya chunks")
        assertEquals("Paneer", MainIngredients.clean("  paneer ", known))
        assertEquals("Soya chunks", MainIngredients.clean("SOYA CHUNKS", known))
        assertEquals("Mushroom", MainIngredients.clean("Mushroom", known))
    }

    @Test fun `a blank main ingredient is nothing, and the separator can't sneak in`() {
        assertNull(MainIngredients.clean("   ", emptyList()))
        assertEquals("Corn peas", MainIngredients.clean("Corn|peas", emptyList()))
    }

    @Test fun `built-in main ingredients come first, then people's own A to Z`() {
        val offered = MainIngredients.offered(listOf("soya chunks", "Paneer", "Mushroom", "paneer"))
        assertEquals(MainIngredients.builtIn, offered.take(MainIngredients.builtIn.size))
        assertEquals(listOf("Mushroom", "soya chunks"), offered.drop(MainIngredients.builtIn.size))
    }

    // --- shown text

    @Test fun `labels read as meal, course, main ingredient`() {
        val labels = RecipeLabels(
            diet = Diet.VEG,
            meals = listOf(Meal.BREAKFAST, Meal.LUNCH),
            courses = listOf(Course.MAIN_COURSE),
            mainIngredients = listOf("Paneer"),
        )
        assertEquals("Breakfast, Lunch · Main course · Paneer", labels.text())
        assertEquals("", RecipeLabels(diet = Diet.VEG).text())
    }

    // --- filtering

    private val poha = RecipeLabels(Diet.VEG, listOf(Meal.BREAKFAST), listOf(Course.MAIN_COURSE), listOf("Rice"))
    private val paneerTikka = RecipeLabels(Diet.VEG, listOf(Meal.DINNER), listOf(Course.STARTER), listOf("Paneer"))
    private val eggCurry = RecipeLabels(Diet.NON_VEG, listOf(Meal.LUNCH, Meal.DINNER), listOf(Course.MAIN_COURSE), listOf("Egg"))
    private val unlabelled = RecipeLabels()
    private val all = listOf(poha, paneerTikka, eggCurry, unlabelled)

    @Test fun `no filter lets everything through`() {
        assertTrue(all.all { LabelFilter().matches(it) })
    }

    @Test fun `a meal filter finds recipes with that meal among others`() {
        val dinner = LabelFilter().with(LabelGroup.MEAL, Meal.DINNER.code)
        assertEquals(listOf(paneerTikka, eggCurry), all.filter(dinner::matches))
    }

    @Test fun `filters in different groups all have to match`() {
        val filter = LabelFilter()
            .with(LabelGroup.DIET, Diet.VEG.code)
            .with(LabelGroup.MEAL, Meal.DINNER.code)
        assertEquals(listOf(paneerTikka), all.filter(filter::matches))
    }

    @Test fun `main ingredient filter ignores letter case`() {
        val filter = LabelFilter().with(LabelGroup.MAIN, "paneer")
        assertTrue(filter.matches(paneerTikka))
    }

    @Test fun `choosing nothing in a group clears it`() {
        val filter = LabelFilter().with(LabelGroup.MEAL, Meal.DINNER.code).with(LabelGroup.MEAL, null)
        assertTrue(filter.isEmpty)
    }

    @Test fun `each group offers only choices that still have recipes, with counts`() {
        val choices = LabelFilter().with(LabelGroup.DIET, Diet.VEG.code).choices(all)
        // Veg is chosen: meals and courses count only the two veg recipes.
        assertEquals(listOf("Breakfast" to 1, "Dinner" to 1), choices.getValue(LabelGroup.MEAL).map { it.label to it.count })
        assertEquals(listOf("Starter" to 1, "Main course" to 1), choices.getValue(LabelGroup.COURSE).map { it.label to it.count })
        // The diet group itself ignores its own choice, so Non-veg is still offered.
        assertEquals(listOf("Veg" to 2, "Non-veg" to 1), choices.getValue(LabelGroup.DIET).map { it.label to it.count })
    }

    @Test fun `built-in main ingredients are offered in list order`() {
        val main = LabelFilter().choices(all).getValue(LabelGroup.MAIN)
        assertEquals(listOf("Paneer", "Egg", "Rice"), main.map { it.label })
    }

    @Test fun `the chosen choice stays offered even when nothing matches it any more`() {
        val filter = LabelFilter()
            .with(LabelGroup.MEAL, Meal.BREAKFAST.code)
            .with(LabelGroup.COURSE, Course.STARTER.code)
        val meals = filter.choices(all).getValue(LabelGroup.MEAL)
        assertEquals(listOf("Breakfast" to 0, "Dinner" to 1), meals.map { it.label to it.count })
    }

    @Test fun `the chosen label is named for the chip`() {
        val filter = LabelFilter().with(LabelGroup.MAIN, "paneer")
        assertEquals("Paneer", filter.chosenLabel(LabelGroup.MAIN, all))
        assertNull(filter.chosenLabel(LabelGroup.MEAL, all))
    }

    @Test fun `a chosen main ingredient missing from the shown recipes keeps its spelling`() {
        val mushroomCurry = RecipeLabels(mainIngredients = listOf("Mushroom"))
        val filter = LabelFilter().with(LabelGroup.MAIN, "mushroom")
        val main = filter.choices(listOf(poha), known = listOf(poha, mushroomCurry)).getValue(LabelGroup.MAIN)
        assertEquals("Mushroom" to 0, main.single { it.key == "mushroom" }.let { it.label to it.count })
    }

    @Test fun `a chosen main ingredient no recipe has any more still reads as a name`() {
        assertEquals("Soya chunks", LabelFilter().with(LabelGroup.MAIN, "soya chunks").chosenLabel(LabelGroup.MAIN, emptyList()))
    }
}
