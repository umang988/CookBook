package com.homecookbook.app.ui

import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.bin.RecycleBinViewModel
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RecycleBinViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var photos: PhotoStore
    /** Each recipe is binned a second after the last, so the bin's newest-first order is certain. */
    private var now = 1_000L

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db) { now }
        photos = PhotoStore(ApplicationProvider.getApplicationContext())
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun binned(name: String, photo: String? = null): Long = runBlocking {
        now += 1_000L
        recipes.save(Recipe(name = name, photos = listOfNotNull(photo))).also { recipes.moveToBin(it) }
    }

    private fun RecycleBinViewModel.awaitNames(names: List<String>) =
        runBlocking { withTimeout(5_000) { state.first { !it.loading && it.recipes.map { r -> r.name } == names } } }

    @Test fun `restore takes the recipe out of the bin`() {
        val id = binned("Upma")
        binned("Rajma")
        val vm = RecycleBinViewModel(recipes, photos)
        vm.awaitNames(listOf("Rajma", "Upma"))
        vm.restore(id)
        vm.awaitNames(listOf("Rajma"))
        assertEquals(listOf("Upma"), runBlocking { recipes.observeSummaries().first().map { it.name } })
    }

    @Test fun `deleteForever removes it and its photo files`() {
        val photo = photos.file("bin-vm-test.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val id = binned("Upma", "bin-vm-test.jpg")
        val vm = RecycleBinViewModel(recipes, photos)
        vm.awaitNames(listOf("Upma"))
        vm.deleteForever(id)
        vm.awaitNames(emptyList())
        assertNull(runBlocking { recipes.observeRecipe(id).first() })
        assertFalse(photo.exists())
    }
}
