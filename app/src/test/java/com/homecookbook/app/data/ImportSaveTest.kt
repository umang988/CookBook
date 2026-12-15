package com.homecookbook.app.data

import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.ImportDraft
import com.homecookbook.app.domain.ImportLine
import com.homecookbook.app.domain.IngredientOption
import com.homecookbook.app.domain.IngredientTarget
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImportSaveTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var ingredients: IngredientRepository
    private lateinit var sugar: IngredientOption
    private lateinit var slicedState: PrepStateRef

    @Before fun setUp() = runBlocking {
        db = inMemoryDb()
        recipes = RecipeRepository(db) { 42L }
        ingredients = IngredientRepository(db)
        val dao = db.ingredientDao()
        dao.insertIngredient(IngredientEntity(name = "Potato", aliases = "", category = "vegetable", builtInKey = "potato"))
        dao.insertIngredient(IngredientEntity(name = "Sugar", aliases = "", category = "pantry", builtInKey = "sugar"))
        val sliced = dao.insertState(PrepStateEntity(name = "sliced", builtInKey = "sliced"))
        slicedState = PrepStateRef(sliced, "sliced")
        sugar = ingredients.observeOptions().first().first { it.name == "Sugar" }
    }

    @After fun tearDown() = db.close()

    private fun draft(vararg lines: ImportLine) = ImportDraft("Cake", "", 4, listOf("Mix."), "", lines.toList())
    private fun line(target: IngredientTarget, states: List<PrepStateRef> = emptyList(), qty: Double = 1.0, part: String = "") =
        ImportLine(target, states, Amount(qty, MeasureUnit.CUP), part)
    private fun new(name: String) = IngredientTarget.New(name)

    private suspend fun rows() = db.backupDao().ingredients()
    private suspend fun row(name: String) = rows().filter { it.name == name }

    private suspend fun importKirsch() = recipes.saveImport(
        draft(line(IngredientTarget.Existing(sugar), qty = 0.5), line(new("Kirsch"))),
    )

    @Test fun `import creates marked ingredients and the recipe`() = runBlocking {
        val saved = importKirsch()
        val recipe = recipes.observeRecipe(saved.recipeId).first()!!
        assertEquals(listOf("Sugar", "Kirsch"), recipe.ingredients.map { it.ingredientName })
        assertEquals(Amount(0.5, MeasureUnit.CUP), recipe.ingredients[0].planned)
        assertTrue(row("Kirsch").single().addedByImport)
        assertFalse(row("Sugar").single().addedByImport)
        assertEquals(listOf("Kirsch"), saved.newIngredients)
    }

    @Test fun `an imported recipe keeps its parts`() = runBlocking {
        val saved = recipes.saveImport(
            draft(
                line(new("Flour"), part = "Dough"),
                line(IngredientTarget.Existing(sugar), part = "Dough"),
                line(new("Tomato"), part = "Sauce"),
                line(new("Salt")),
            ),
        )
        assertEquals(listOf("Dough", "Dough", "Sauce", ""), recipes.observeRecipe(saved.recipeId).first()!!.ingredients.map { it.part })
    }

    @Test fun `an imported recipe keeps optional lines`() = runBlocking {
        val saved = recipes.saveImport(draft(line(new("Cashews")).copy(optional = true), line(new("Salt"))))
        assertEquals(listOf(true, false), recipes.observeRecipe(saved.recipeId).first()!!.ingredients.map { it.optional })
    }

    @Test fun `import reuses own and repeated names`() = runBlocking {
        ingredients.addIngredient("Jaggery syrup")
        val saved = recipes.saveImport(draft(line(new("jaggery syrup")), line(new("Kirsch")), line(new("kirsch"))))
        assertEquals(1, row("Jaggery syrup").size)
        assertFalse(row("Jaggery syrup").single().addedByImport)
        assertEquals(1, rows().count { it.name.equals("kirsch", ignoreCase = true) })
        assertEquals(listOf("Kirsch"), saved.newIngredients)
        assertEquals(3, recipes.observeRecipe(saved.recipeId).first()!!.ingredients.size)
    }

    @Test fun `states chosen on import are offered for the ingredient`() = runBlocking {
        val saved = recipes.saveImport(draft(line(IngredientTarget.Existing(sugar), listOf(slicedState))))
        assertTrue(ingredients.observeOptions().first().first { it.name == "Sugar" }.states.any { it.name == "sliced" })
        assertEquals(listOf("sliced"), recipes.observeRecipe(saved.recipeId).first()!!.ingredients.single().states.map { it.name })
    }

    @Test fun `unused import-made ingredient goes after the line is removed`() = runBlocking {
        val saved = importKirsch()
        val recipe = recipes.observeRecipe(saved.recipeId).first()!!
        recipes.save(recipe.copy(ingredients = emptyList()))
        assertTrue(row("Kirsch").isEmpty())
        assertEquals(1, row("Sugar").size)
    }

    @Test fun `binned recipe keeps its import-made ingredients, delete forever removes them`() = runBlocking {
        val saved = importKirsch()
        recipes.moveToBin(saved.recipeId)
        assertEquals(1, row("Kirsch").size)
        recipes.delete(saved.recipeId)
        assertTrue(row("Kirsch").isEmpty())
    }

    @Test fun `adopted ingredient stays`() = runBlocking {
        val saved = importKirsch()
        ingredients.adopt(row("Kirsch").single().id)
        val recipe = recipes.observeRecipe(saved.recipeId).first()!!
        recipes.save(recipe.copy(ingredients = emptyList()))
        assertEquals(1, row("Kirsch").size)
    }

    @Test fun `hand-added ingredients are never removed`() = runBlocking {
        ingredients.addIngredient("Ghee rice")
        importKirsch()
        assertEquals(1, row("Ghee rice").size)
    }
}
