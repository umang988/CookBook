package com.homecookbook.app.data

import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.Meal
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeLabels
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipeRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var ingredients: IngredientRepository
    private var now = 1_000L

    private var potato = 0L
    private var salt = 0L
    private lateinit var boiled: PrepStateRef
    private lateinit var peeled: PrepStateRef

    @Before fun setUp() = runBlocking {
        db = inMemoryDb()
        recipes = RecipeRepository(db) { now }
        ingredients = IngredientRepository(db)
        potato = ingredients.addIngredient("Potato", listOf("aloo"))
        salt = ingredients.addIngredient("Salt")
        boiled = PrepStateRef(ingredients.addState(potato, "boiled"), "boiled")
        peeled = PrepStateRef(ingredients.addState(potato, "peeled"), "peeled")
    }

    @After fun tearDown() = db.close()

    private fun alooRecipe() = Recipe(
        name = "Aloo jeera",
        description = "Quick dry potatoes",
        servings = 2,
        weight = Amount(450.0, MeasureUnit.GRAM),
        photos = listOf("a.jpg", "b.jpg"),
        ingredients = listOf(
            IngredientLine(potato, "Potato", listOf(peeled, boiled), Amount(2.0, MeasureUnit.PIECE), Amount(340.0, MeasureUnit.GRAM)),
            IngredientLine(salt, "Salt", planned = Amount(null, MeasureUnit.TO_TASTE)),
        ),
        steps = listOf("Boil the potatoes.", "Temper the jeera."),
    )

    @Test fun `a saved recipe comes back exactly, with states in the order they were tapped`() = runBlocking {
        val id = recipes.save(alooRecipe())
        val loaded = recipes.observeRecipe(id).first()!!
        assertEquals(alooRecipe().copy(id = id, updatedAt = 1_000L), loaded)
        assertEquals("peeled, boiled", loaded.ingredients[0].stateText)
    }

    @Test fun `parts are saved and read back in order`() = runBlocking {
        val maida = ingredients.addIngredient("Maida")
        val id = recipes.save(
            Recipe(
                name = "Pizza",
                ingredients = listOf(
                    IngredientLine(salt, "Salt"),
                    IngredientLine(potato, "Potato", part = "Sauce"),
                    IngredientLine(maida, "Maida", part = "Dough"),
                ),
            ),
        )
        val lines = recipes.observeRecipe(id).first()!!.ingredients
        assertEquals(listOf("", "Sauce", "Dough"), lines.map { it.part })
        assertEquals(listOf("Salt", "Potato", "Maida"), lines.map { it.ingredientName })
    }

    @Test fun `optional is saved and read back per line`() = runBlocking {
        val cashews = ingredients.addIngredient("Cashews")
        val id = recipes.save(
            Recipe(
                name = "Kheer",
                ingredients = listOf(IngredientLine(salt, "Salt"), IngredientLine(cashews, "Cashews", part = "Topping", optional = true)),
            ),
        )
        val lines = recipes.observeRecipe(id).first()!!.ingredients
        assertEquals(listOf(false, true), lines.map { it.optional })
        assertEquals(listOf("", "Topping"), lines.map { it.part })
    }

    @Test fun `notes are saved and loaded`() = runBlocking {
        val id = recipes.save(Recipe(name = "Dal", notes = "Less salt"))
        assertEquals("Less salt", recipes.observeRecipe(id).first()!!.notes)
    }

    @Test fun `the video link is saved and loaded`() = runBlocking {
        val id = recipes.save(Recipe(name = "Chole", videoUrl = "https://youtu.be/abc123"))
        assertEquals("https://youtu.be/abc123", recipes.observeRecipe(id).first()!!.videoUrl)
    }

    @Test fun `a recipe without a name is shown as untitled`() = runBlocking {
        val id = recipes.save(Recipe(name = " "))
        assertEquals("Untitled recipe", recipes.observeRecipe(id).first()!!.displayName)
        assertEquals("Untitled recipe", recipes.observeSummaries().first().single().displayName)
    }

    @Test fun `saving again replaces lines steps and photos`() = runBlocking {
        val id = recipes.save(alooRecipe())
        now = 2_000L
        val edited = alooRecipe().copy(
            id = id,
            photos = listOf("b.jpg"),
            ingredients = alooRecipe().ingredients.take(1),
            steps = listOf("Just boil."),
        )
        recipes.save(edited)
        assertEquals(edited.copy(updatedAt = 2_000L), recipes.observeRecipe(id).first())
    }

    @Test fun `summaries show cover photo, counts and ingredient names, newest first`() = runBlocking {
        val first = recipes.save(alooRecipe())
        now = 5_000L
        val second = recipes.save(Recipe(name = "Plain salt", ingredients = listOf(IngredientLine(salt, "Salt"))))
        val summaries = recipes.observeSummaries().first()
        assertEquals(listOf(second, first), summaries.map { it.id })
        val aloo = summaries[1]
        assertEquals("a.jpg", aloo.coverPhoto)
        assertEquals(2, aloo.ingredientCount)
        assertEquals(listOf("Potato", "Salt"), aloo.ingredientNames)
        assertNull(summaries[0].coverPhoto)
    }

    @Test fun `deleting a recipe removes it and hands back its photo files`() = runBlocking {
        val id = recipes.save(alooRecipe())
        assertEquals(setOf("a.jpg", "b.jpg"), recipes.delete(id).toSet())
        assertNull(recipes.observeRecipe(id).first())
        assertEquals(emptyList<Any>(), recipes.observeSummaries().first())
    }

    @Test fun `step texts leave out one recipe`() = runBlocking {
        val a = recipes.save(Recipe(name = "A", steps = listOf("A1", "A2")))
        recipes.save(Recipe(name = "B", steps = listOf("B1")))
        assertEquals(listOf("B1"), recipes.stepTexts(exceptRecipeId = a))
        assertEquals(listOf("A1", "A2", "B1"), recipes.stepTexts(exceptRecipeId = 0))
    }

    @Test fun `toggling marks a favourite without changing when it was updated`() = runBlocking {
        val id = recipes.save(alooRecipe())
        now = 5_000L
        recipes.toggleFavourite(id)
        val loaded = recipes.observeRecipe(id).first()!!
        assertEquals(true, loaded.favourite)
        assertEquals(1_000L, loaded.updatedAt)
        assertEquals(true, recipes.observeSummaries().first().single().favourite)
    }

    @Test fun `toggling twice returns to not favourite`() = runBlocking {
        val id = recipes.save(alooRecipe())
        recipes.toggleFavourite(id)
        recipes.toggleFavourite(id)
        assertEquals(false, recipes.observeRecipe(id).first()!!.favourite)
    }

    @Test fun `save keeps the favourite flag`() = runBlocking {
        val id = recipes.save(alooRecipe())
        recipes.toggleFavourite(id)
        val loaded = recipes.observeRecipe(id).first()!!
        recipes.save(loaded.copy(name = "Aloo jeera dry", favourite = false))
        val saved = recipes.observeRecipe(id).first()!!
        assertEquals("Aloo jeera dry", saved.name)
        assertEquals(true, saved.favourite)
        val other = recipes.save(alooRecipe().copy(favourite = true))
        assertEquals(false, recipes.observeRecipe(other).first()!!.favourite)
    }

    // --- Recycle bin ---

    @Test fun `moving to the bin hides the recipe and keeps everything`() = runBlocking {
        val id = recipes.save(alooRecipe())
        now = 5_000L
        recipes.moveToBin(id)
        assertEquals(emptyList<Any>(), recipes.observeSummaries().first())
        val binned = recipes.observeBin().first().single()
        assertEquals(id, binned.id)
        assertEquals("Aloo jeera", binned.name)
        assertEquals("a.jpg", binned.coverPhoto)
        assertEquals(5_000L, binned.deletedAt)
        val loaded = recipes.observeRecipe(id).first()!!
        assertEquals(alooRecipe().steps, loaded.steps)
        assertEquals(alooRecipe().photos, loaded.photos)
        assertEquals(5_000L, loaded.deletedAt)
        assertEquals(1_000L, loaded.updatedAt)
    }

    @Test fun `restoring from the bin puts it back unchanged`() = runBlocking {
        val id = recipes.save(alooRecipe())
        recipes.toggleFavourite(id)
        now = 5_000L
        recipes.moveToBin(id)
        now = 9_000L
        recipes.restoreFromBin(id)
        val summary = recipes.observeSummaries().first().single()
        assertEquals(id, summary.id)
        assertEquals(true, summary.favourite)
        assertEquals(1_000L, summary.updatedAt)
        assertEquals(alooRecipe().copy(id = id, updatedAt = 1_000L, favourite = true), recipes.observeRecipe(id).first())
        assertEquals(emptyList<Any>(), recipes.observeBin().first())
    }

    @Test fun `the bin lists the most recently deleted first`() = runBlocking {
        val a = recipes.save(Recipe(name = "A"))
        val b = recipes.save(Recipe(name = "B"))
        now = 2_000L
        recipes.moveToBin(a)
        now = 3_000L
        recipes.moveToBin(b)
        assertEquals(listOf("B", "A"), recipes.observeBin().first().map { it.name })
    }

    @Test fun `save keeps the bin state`() = runBlocking {
        val id = recipes.save(alooRecipe())
        now = 5_000L
        recipes.moveToBin(id)
        val loaded = recipes.observeRecipe(id).first()!!
        recipes.save(loaded.copy(name = "Aloo jeera dry", deletedAt = null))
        assertEquals(5_000L, recipes.observeRecipe(id).first()!!.deletedAt)
        assertEquals(listOf("Aloo jeera dry"), recipes.observeBin().first().map { it.name })

        val other = recipes.save(Recipe(name = "Upma"))
        recipes.save(recipes.observeRecipe(other).first()!!.copy(deletedAt = 123L))
        assertNull(recipes.observeRecipe(other).first()!!.deletedAt)
        assertEquals(listOf("Upma"), recipes.observeSummaries().first().map { it.name })
    }

    @Test fun `binned recipes don't feed the Method hints`() = runBlocking {
        val a = recipes.save(Recipe(name = "A", steps = listOf("A1")))
        recipes.save(Recipe(name = "B", steps = listOf("B1")))
        recipes.moveToBin(a)
        assertEquals(listOf("B1"), recipes.stepTexts(exceptRecipeId = 0))
    }

    // --- labels

    private suspend fun chicken(): Long = db.ingredientDao().insertIngredient(
        IngredientEntity(name = "Chicken", aliases = "", category = "meat", builtInKey = "chicken"),
    )

    @Test fun `labels are saved and come back`() = runBlocking {
        val labels = RecipeLabels(
            diet = Diet.NON_VEG,
            meals = listOf(Meal.BREAKFAST, Meal.SNACK),
            courses = listOf(Course.MAIN_COURSE),
            mainIngredients = listOf("Paneer", "Soya chunks"),
        )
        val id = recipes.save(alooRecipe().copy(labels = labels))
        assertEquals(labels, recipes.observeRecipe(id).first()!!.labels)
        assertEquals(labels, recipes.observeSummaries().first().single().labels)
    }

    @Test fun `with no pick, a chicken line makes the recipe non-veg`() = runBlocking {
        val id = recipes.save(Recipe(name = "Chicken curry", ingredients = listOf(IngredientLine(chicken(), "Chicken"), IngredientLine(salt, "Salt"))))
        val loaded = recipes.observeRecipe(id).first()!!
        assertNull(loaded.labels.diet)
        assertTrue(loaded.ingredients[0].nonVeg)
        assertEquals(Diet.NON_VEG, loaded.shownDiet)
        assertEquals(Diet.NON_VEG, recipes.observeSummaries().first().single().labels.diet)
    }

    @Test fun `with no pick, veg ingredients make it veg and no ingredients make it neither`() = runBlocking {
        recipes.save(alooRecipe())
        recipes.save(Recipe(name = "Empty"))
        val diets = recipes.observeSummaries().first().associate { it.name to it.labels.diet }
        assertEquals(mapOf("Aloo jeera" to Diet.VEG, "Empty" to null), diets)
    }

    @Test fun `a picked diet wins over the ingredients`() = runBlocking {
        val id = recipes.save(
            Recipe(name = "Mock chicken", ingredients = listOf(IngredientLine(chicken(), "Chicken")), labels = RecipeLabels(diet = Diet.VEG)),
        )
        assertEquals(Diet.VEG, recipes.observeRecipe(id).first()!!.shownDiet)
        assertEquals(Diet.VEG, recipes.observeSummaries().first().single().labels.diet)
    }

    @Test fun `main ingredients in use are offered, not those only in binned recipes`() = runBlocking {
        recipes.save(Recipe(name = "A", labels = RecipeLabels(mainIngredients = listOf("Paneer", "Soya chunks"))))
        val b = recipes.save(Recipe(name = "B", labels = RecipeLabels(mainIngredients = listOf("Mushroom"))))
        recipes.save(Recipe(name = "C", labels = RecipeLabels(mainIngredients = listOf("Paneer"))))
        recipes.moveToBin(b)
        assertEquals(setOf("Paneer", "Soya chunks"), recipes.usedMainIngredients().toSet())
    }

    @Test fun `ingredient options know which are non-veg`() = runBlocking {
        val id = chicken()
        val options = ingredients.observeOptions().first().associate { it.id to it.nonVeg }
        assertEquals(true, options[id])
        assertEquals(false, options[potato])
    }
}
