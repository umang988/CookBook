package com.homecookbook.app.data

import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.Seed
import com.homecookbook.app.domain.SeedCategory
import com.homecookbook.app.domain.SeedIngredient
import com.homecookbook.app.domain.SeedParser
import com.homecookbook.app.domain.SeedState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IngredientRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: IngredientRepository

    private val seed = Seed(
        version = 1,
        states = listOf(SeedState("boiled", "boiled"), SeedState("peeled", "peeled"), SeedState("ground", "ground")),
        categories = listOf(
            SeedCategory("vegetable", "Vegetables", listOf("peeled", "boiled")),
            SeedCategory("spice", "Spices", listOf("ground")),
        ),
        ingredients = listOf(
            SeedIngredient("potato", "Potato", listOf("aloo"), "vegetable"),
            SeedIngredient("cumin", "Cumin seeds", listOf("jeera"), "spice"),
        ),
    )

    @Before fun setUp() { db = inMemoryDb(); repo = IngredientRepository(db) }
    @After fun tearDown() = db.close()

    @Test fun `seeding fills the picker with names, aliases and states`() = runBlocking {
        repo.applySeed(seed)
        val options = repo.observeOptions().first()
        assertEquals(listOf("Cumin seeds", "Potato"), options.map { it.name })
        val potato = options.single { it.name == "Potato" }
        assertEquals(listOf("aloo"), potato.aliases)
        assertEquals("vegetable", potato.category)
        assertEquals(listOf("peeled", "boiled"), potato.states.map { it.name })
    }

    @Test fun `seeding twice adds nothing new`() = runBlocking {
        repo.applySeed(seed)
        repo.applySeed(seed)
        assertEquals(2, repo.observeOptions().first().size)
    }

    @Test fun `a hidden built-in ingredient stays hidden after seeding again`() = runBlocking {
        repo.applySeed(seed)
        val potato = repo.observeOptions().first().single { it.name == "Potato" }
        repo.hide(potato.id)
        repo.applySeed(seed)
        assertEquals(listOf("Cumin seeds"), repo.observeOptions().first().map { it.name })
    }

    @Test fun `a newer seed adds only the new items and reuses existing states`() = runBlocking {
        repo.applySeed(seed)
        val newer = seed.copy(
            version = 2,
            ingredients = seed.ingredients + SeedIngredient("carrot", "Carrot", listOf("gajar"), "vegetable"),
        )
        repo.applySeed(newer)
        val carrot = repo.observeOptions().first().single { it.name == "Carrot" }
        val potato = repo.observeOptions().first().single { it.name == "Potato" }
        assertEquals(potato.states, carrot.states)
    }

    @Test fun `recent ingredients come from the newest recipes first, without repeats`() = runBlocking {
        var now = 1L
        val recipes = RecipeRepository(db) { now }
        val potato = repo.addIngredient("Potato")
        val onion = repo.addIngredient("Onion")
        val cumin = repo.addIngredient("Cumin seeds")
        fun line(id: Long, name: String) = IngredientLine(id, name)
        recipes.save(Recipe(name = "A", ingredients = listOf(line(potato, "Potato"), line(onion, "Onion"))))
        now = 2L
        recipes.save(Recipe(name = "B", ingredients = listOf(line(onion, "Onion"), line(cumin, "Cumin seeds"))))
        assertEquals(listOf(onion, cumin, potato), repo.observeRecentIngredientIds().first())
        assertEquals(listOf(onion), repo.observeRecentIngredientIds(limit = 1).first())
    }

    @Test fun `user ingredients and states join the picker`() = runBlocking {
        repo.applySeed(seed)
        val id = repo.addIngredient("Kokum butter", listOf("kokum"))
        repo.addState(id, "melted")
        val potato = repo.observeOptions().first().single { it.name == "Potato" }
        val reused = repo.addState(potato.id, "Boiled")
        val options = repo.observeOptions().first()
        assertEquals(listOf("melted"), options.single { it.id == id }.states.map { it.name })
        assertEquals(listOf("peeled", "boiled"), options.single { it.id == potato.id }.states.map { it.name })
        assertEquals(potato.states.single { it.name == "boiled" }.id, reused)
    }

    @Test fun `upgrading from the Indian list adds only the new items`() = runBlocking {
        val asset = SeedParser.parse(File("src/main/assets/seed/ingredients.json").readText())
        val indianKeys = File("../tools/seed/batches/01_indian_core.txt").readLines()
            .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.substringBefore('|') }.toSet()
        val old = asset.copy(ingredients = asset.ingredients.filter { it.key in indianKeys })
        val new = asset.copy(ingredients = asset.ingredients + SeedIngredient("zz_test_herb", "Zz test herb", category = "herb"))
        repo.applySeed(old)
        val before = repo.observeOptions().first()
        repo.hide(before.single { it.name == "Okra" }.id)
        val potato = before.single { it.name == "Potato" }
        repo.addState(potato.id, "my way")
        repo.addIngredient("Zz test herb")

        repo.applySeed(new)

        val after = repo.observeOptions().first()
        assertEquals(new.ingredients.size - 1, after.size)
        assertEquals(1, after.count { it.name == "Zz test herb" })
        assertEquals(null, after.single { it.name == "Zz test herb" }.category)
        assertEquals(0, after.count { it.name == "Okra" })
        assertEquals("my way", after.single { it.id == potato.id }.states.last().name)
    }

    @Test fun `a newer seed's other names reach built-in items already on the phone`() = runBlocking {
        repo.applySeed(seed)
        val mine = repo.addIngredient("Kokum butter", listOf("kokum"))
        fun potatoWith(vararg aliases: String) = seed.copy(
            ingredients = listOf(
                SeedIngredient("potato", "Potatoes", aliases.toList(), "vegetable"),
                SeedIngredient("cumin", "Cumin seeds", listOf("jeera"), "spice"),
            ),
        )
        repo.applySeed(potatoWith("aloo", "batata", "spud"))
        var options = repo.observeOptions().first()
        val potato = options.single { it.aliases.contains("aloo") }
        assertEquals("Potato", potato.name)
        assertEquals(listOf("aloo", "batata", "spud"), potato.aliases)

        // A wrong other name corrected in a later release must leave the phone too.
        repo.applySeed(potatoWith("aloo", "batata"))
        options = repo.observeOptions().first()
        assertEquals(listOf("aloo", "batata"), options.single { it.id == potato.id }.aliases)
        assertEquals(listOf("jeera"), options.single { it.name == "Cumin seeds" }.aliases)
        assertEquals(listOf("kokum"), options.single { it.id == mine }.aliases)
    }
}
