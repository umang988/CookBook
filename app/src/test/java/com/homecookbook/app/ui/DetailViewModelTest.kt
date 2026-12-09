package com.homecookbook.app.ui

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.detail.DetailUiState
import com.homecookbook.app.ui.detail.DetailViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DetailViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var photos: PhotoStore
    private var recipeId = 0L
    private val fakeUri = Uri.parse("content://com.homecookbook.app.fileprovider/share/Aloo%20jeera.pdf")
    private val exports = AtomicInteger()

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        photos = PhotoStore(ApplicationProvider.getApplicationContext())
        recipeId = recipes.save(Recipe(name = "Aloo jeera", steps = listOf("Boil")))
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun DetailViewModel.awaitState(predicate: (DetailUiState) -> Boolean): DetailUiState =
        runBlocking { withTimeout(5_000) { state.first(predicate) } }

    @Test fun `share hands over the exported file`() {
        var shared: Recipe? = null
        val vm = DetailViewModel(recipeId, recipes, photos) { recipe -> shared = recipe; exports.incrementAndGet(); fakeUri }
        vm.awaitState { it.recipe != null }
        vm.share()
        vm.awaitState { it.shareUri == fakeUri && !it.sharing }
        assertEquals("Aloo jeera", shared?.name)
        vm.shareHandled()
        vm.awaitState { it.shareUri == null }
    }

    @Test fun `a second share while one is running is ignored`() {
        val gate = CompletableDeferred<Unit>()
        val vm = DetailViewModel(recipeId, recipes, photos) { exports.incrementAndGet(); gate.await(); fakeUri }
        vm.awaitState { it.recipe != null }
        vm.share()
        vm.awaitState { it.sharing }
        vm.share()
        gate.complete(Unit)
        vm.awaitState { it.shareUri == fakeUri }
        assertEquals(1, exports.get())
    }

    @Test fun `a failed export shows a message`() {
        val vm = DetailViewModel(recipeId, recipes, photos) { error("disk full") }
        vm.awaitState { it.recipe != null }
        vm.share()
        val failed = vm.awaitState { it.message != null }
        assertEquals("Couldn't make the PDF", failed.message)
        assertFalse(failed.sharing)
        assertNull(failed.shareUri)
        vm.messageShown()
        vm.awaitState { it.message == null }
    }

    @Test fun `toggleFavourite marks and unmarks the recipe`() {
        val vm = DetailViewModel(recipeId, recipes, photos) { fakeUri }
        vm.awaitState { it.recipe != null }
        vm.toggleFavourite()
        vm.awaitState { it.recipe?.favourite == true }
        vm.toggleFavourite()
        vm.awaitState { it.recipe?.favourite == false }
    }

    @Test fun `recording an actual amount keeps the favourite`() {
        val potato = runBlocking { IngredientRepository(db).addIngredient("Potato") }
        val id = runBlocking {
            recipes.save(Recipe(name = "Aloo", ingredients = listOf(IngredientLine(potato, "Potato", planned = Amount(2.0, MeasureUnit.PIECE)))))
        }
        val vm = DetailViewModel(id, recipes, photos) { fakeUri }
        vm.awaitState { it.recipe != null }
        vm.toggleFavourite()
        vm.awaitState { it.recipe?.favourite == true }
        vm.setActual(0, Amount(340.0, MeasureUnit.GRAM))
        val after = vm.awaitState { it.recipe?.ingredients?.single()?.actual?.qty == 340.0 }
        assertEquals(true, after.recipe?.favourite)
    }

    // --- Recycle bin ---

    @Test fun `moveToBin bins the recipe and leaves the page`() {
        val vm = DetailViewModel(recipeId, recipes, photos) { fakeUri }
        vm.awaitState { it.recipe != null }
        vm.moveToBin()
        vm.awaitState { it.left }
        assertEquals(listOf(recipeId), runBlocking { recipes.observeBin().first().map { it.id } })
    }

    @Test fun `restore brings it back and leaves the page`() {
        runBlocking { recipes.moveToBin(recipeId) }
        val vm = DetailViewModel(recipeId, recipes, photos) { fakeUri }
        vm.awaitState { it.recipe?.inBin == true }
        vm.restore()
        vm.awaitState { it.left }
        assertEquals(listOf(recipeId), runBlocking { recipes.observeSummaries().first().map { it.id } })
        assertEquals(emptyList<Any>(), runBlocking { recipes.observeBin().first() })
    }

    @Test fun `deleteForever removes the recipe and its photo files`() {
        val photo = photos.file("bin-test.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val id = runBlocking {
            recipes.save(Recipe(name = "Upma", photos = listOf("bin-test.jpg"))).also { recipes.moveToBin(it) }
        }
        val vm = DetailViewModel(id, recipes, photos) { fakeUri }
        vm.awaitState { it.recipe?.inBin == true }
        vm.deleteForever()
        vm.awaitState { it.left }
        assertFalse(photo.exists())
        assertNull(runBlocking { recipes.observeRecipe(id).first() })
    }
}
