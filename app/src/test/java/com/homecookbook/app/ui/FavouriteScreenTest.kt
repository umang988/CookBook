package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.home.HomeFilter
import com.homecookbook.app.ui.home.HomeScreen
import com.homecookbook.app.ui.home.HomeUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class FavouriteScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun showRecipe(favourite: Boolean, onToggleFavourite: () -> Unit = {}) = compose.setContent {
        CookbookTheme {
            DetailScreen(
                recipe = Recipe(id = 1, name = "Rajma", favourite = favourite),
                photoFile = { File("none") },
                onBack = {},
                onEdit = {},
                onDelete = {},
                onSetActual = { _, _ -> },
                onToggleFavourite = onToggleFavourite,
            )
        }
    }

    @Test fun `a recipe that isn't a favourite offers to add it`() {
        showRecipe(favourite = false)
        compose.onNodeWithContentDescription("Add to favourites").assertExists()
        compose.onNodeWithContentDescription("Remove from favourites").assertDoesNotExist()
    }

    @Test fun `a favourite offers to remove it`() {
        showRecipe(favourite = true)
        compose.onNodeWithContentDescription("Remove from favourites").assertExists()
        compose.onNodeWithContentDescription("Add to favourites").assertDoesNotExist()
    }

    @Test fun `tapping the heart toggles the favourite`() {
        var taps = 0
        showRecipe(favourite = false) { taps++ }
        compose.onNodeWithContentDescription("Add to favourites").performClick()
        assertEquals(1, taps)
    }

    // --- Home ---

    private fun summary(id: Long, name: String, favourite: Boolean) =
        RecipeSummary(id, name, "", null, 2, 3, emptyList(), 0, favourite = favourite)

    private fun showHome(
        recipes: List<RecipeSummary>,
        filter: HomeFilter = HomeFilter.ALL,
        layout: RecipeLayout = RecipeLayout.LIST,
        onFilterChange: (HomeFilter) -> Unit = {},
    ) = compose.setContent {
        CookbookTheme {
            HomeScreen(
                state = HomeUiState(loading = false, recipes = recipes, filter = filter, totalCount = 3, layout = layout),
                photoFile = { File("none") },
                onQueryChange = {},
                onFilterChange = onFilterChange,
                onOpenRecipe = {},
                onNewRecipe = {},
                onOpenSettings = {},
            )
        }
    }

    @Test fun `home has All and Favourites tabs`() {
        var picked: HomeFilter? = null
        showHome(listOf(summary(1, "Rajma", favourite = true))) { picked = it }
        compose.onNodeWithText("All").assertExists()
        compose.onNodeWithText("Still perfecting").assertDoesNotExist()
        compose.onNodeWithText("Favourites").performClick()
        assertEquals(HomeFilter.FAVOURITES, picked)
    }

    @Test fun `an empty Favourites tab says how to add one`() {
        showHome(emptyList(), filter = HomeFilter.FAVOURITES)
        compose.onNodeWithText("No favourites yet. Tap the heart on a recipe to keep it here.").assertExists()
    }

    @Test fun `only favourite cards show a heart, in list and grid`() {
        val cards = listOf(summary(1, "Rajma", favourite = true), summary(2, "Upma", favourite = false))
        showHome(cards)
        assertEquals(1, compose.onAllNodesWithContentDescription("Favourite").fetchSemanticsNodes().size)
    }

    @Test fun `grid cards show the heart too`() {
        showHome(listOf(summary(1, "Rajma", favourite = true)), layout = RecipeLayout.GRID)
        compose.onNodeWithContentDescription("Favourite").assertExists()
    }
}
