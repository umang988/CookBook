package com.homecookbook.app.ui

import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.LabelGroup
import com.homecookbook.app.domain.Meal
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeLabels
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's label filters: Veg / Non-veg, Meal, Course, Main ingredient. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeLabelFilterTest {
    private lateinit var db: AppDatabase
    private lateinit var vm: HomeViewModel

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        val recipes = RecipeRepository(db)
        val dalTadka = recipes.save(
            Recipe(
                name = "Dal tadka",
                labels = RecipeLabels(Diet.VEG, listOf(Meal.LUNCH, Meal.DINNER), listOf(Course.MAIN_COURSE), listOf("Dal & beans")),
            ),
        )
        recipes.save(Recipe(name = "Dal makhani", labels = RecipeLabels(Diet.VEG, listOf(Meal.DINNER), mainIngredients = listOf("Dal & beans"))))
        recipes.save(Recipe(name = "Jeera rice", labels = RecipeLabels(Diet.VEG, listOf(Meal.LUNCH), listOf(Course.SIDE_DISH), listOf("Rice"))))
        recipes.save(Recipe(name = "Egg bhurji", labels = RecipeLabels(Diet.NON_VEG, listOf(Meal.BREAKFAST), listOf(Course.MAIN_COURSE), listOf("Egg"))))
        recipes.save(Recipe(name = "Rajma"))
        recipes.toggleFavourite(dalTadka)
        vm = HomeViewModel(recipes, SettingsStore(ApplicationProvider.getApplicationContext()))
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun awaitState(predicate: (HomeUiState) -> Boolean): HomeUiState =
        runBlocking { withTimeout(5_000) { vm.state.first { !it.loading && predicate(it) } } }

    private fun HomeUiState.names() = recipes.map { it.name }.sorted()
    private fun HomeUiState.chip(group: LabelGroup) = labelChips.single { it.group == group }

    @Test fun `picking a meal shows only recipes with that meal`() {
        vm.onLabelChange(LabelGroup.MEAL, Meal.DINNER.code)
        assertEquals(listOf("Dal makhani", "Dal tadka"), awaitState { !it.labels.isEmpty }.names())
    }

    @Test fun `filters add up across groups`() {
        vm.onLabelChange(LabelGroup.DIET, Diet.VEG.code)
        vm.onLabelChange(LabelGroup.MEAL, Meal.LUNCH.code)
        vm.onLabelChange(LabelGroup.COURSE, Course.SIDE_DISH.code)
        assertEquals(listOf("Jeera rice"), awaitState { it.labels.chosen.size == 3 }.names())
    }

    @Test fun `filters work inside favourites`() {
        vm.onFilterChange(HomeFilter.FAVOURITES)
        vm.onLabelChange(LabelGroup.MEAL, Meal.LUNCH.code)
        assertEquals(listOf("Dal tadka"), awaitState { it.filter == HomeFilter.FAVOURITES && !it.labels.isEmpty }.names())
    }

    @Test fun `menus offer only choices that still have recipes, with counts`() {
        vm.onLabelChange(LabelGroup.MEAL, Meal.DINNER.code)
        val state = awaitState { !it.labels.isEmpty }
        assertEquals(listOf("Main course" to 1), state.chip(LabelGroup.COURSE).choices.map { it.label to it.count })
        assertEquals(listOf("Dal & beans" to 2), state.chip(LabelGroup.MAIN).choices.map { it.label to it.count })
        assertEquals(listOf("Breakfast" to 1, "Lunch" to 2, "Dinner" to 2), state.chip(LabelGroup.MEAL).choices.map { it.label to it.count })
    }

    @Test fun `chips come in the order asked for and name what's chosen`() {
        vm.onLabelChange(LabelGroup.MAIN, "dal & beans")
        val state = awaitState { !it.labels.isEmpty }
        assertEquals(listOf(LabelGroup.DIET, LabelGroup.MEAL, LabelGroup.COURSE, LabelGroup.MAIN), state.labelChips.map { it.group })
        assertEquals("Dal & beans", state.chip(LabelGroup.MAIN).chosenLabel)
        assertNull(state.chip(LabelGroup.MEAL).chosenLabel)
    }

    @Test fun `clearing removes every label filter`() {
        vm.onLabelChange(LabelGroup.MEAL, Meal.DINNER.code)
        vm.onLabelChange(LabelGroup.DIET, Diet.VEG.code)
        awaitState { it.labels.chosen.size == 2 }
        vm.clearLabels()
        assertEquals(5, awaitState { it.labels.isEmpty }.recipes.size)
    }

    @Test fun `search also finds meal, course and main ingredient words`() {
        vm.onQueryChange("breakfast")
        assertEquals(listOf("Egg bhurji"), awaitState { it.query == "breakfast" }.names())
        vm.onQueryChange("side dish")
        assertEquals(listOf("Jeera rice"), awaitState { it.query == "side dish" }.names())
    }

    @Test fun `each recipe carries its veg or non-veg for the card`() {
        val diets = awaitState { true }.recipes.associate { it.name to it.labels.diet }
        assertEquals(Diet.NON_VEG, diets["Egg bhurji"])
        assertNull(diets["Rajma"])
    }
}
