package com.homecookbook.app.ui

import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.home.HomeFilter
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.home.HomeViewModel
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var vm: HomeViewModel

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        val dalTadka = recipes.save(Recipe(name = "Dal tadka"))
        recipes.save(Recipe(name = "Dal makhani"))
        recipes.save(Recipe(name = "Jeera rice"))
        val rajma = recipes.save(Recipe(name = "Rajma"))
        recipes.toggleFavourite(dalTadka)
        recipes.toggleFavourite(rajma)
        vm = HomeViewModel(recipes, SettingsStore(ApplicationProvider.getApplicationContext()))
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun awaitState(predicate: (HomeUiState) -> Boolean): HomeUiState =
        runBlocking { withTimeout(5_000) { vm.state.first { !it.loading && predicate(it) } } }

    private fun HomeUiState.names() = recipes.map { it.name }.sorted()

    @Test fun `the favourites filter shows only favourites`() {
        vm.onFilterChange(HomeFilter.FAVOURITES)
        val state = awaitState { it.filter == HomeFilter.FAVOURITES }
        assertEquals(listOf("Dal tadka", "Rajma"), state.names())
    }

    @Test fun `search inside favourites only finds favourites`() {
        vm.onFilterChange(HomeFilter.FAVOURITES)
        vm.onQueryChange("dal")
        val state = awaitState { it.filter == HomeFilter.FAVOURITES && it.query == "dal" }
        assertEquals(listOf("Dal tadka"), state.names())
    }

    @Test fun `totals still count every recipe`() {
        vm.onFilterChange(HomeFilter.FAVOURITES)
        val state = awaitState { it.filter == HomeFilter.FAVOURITES }
        assertEquals(4, state.totalCount)
    }

    @Test fun `all shows every recipe`() {
        val state = awaitState { it.filter == HomeFilter.ALL }
        assertEquals(4, state.recipes.size)
    }
}
