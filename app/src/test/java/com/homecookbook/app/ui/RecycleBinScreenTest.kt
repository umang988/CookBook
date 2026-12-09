package com.homecookbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.homecookbook.app.domain.BinnedRecipe
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.bin.RecycleBinScreen
import com.homecookbook.app.ui.bin.RecycleBinUiState
import com.homecookbook.app.ui.detail.DetailScreen
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class RecycleBinScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** 9 Dec 2026 at noon on this machine's clock, so the date reads the same in any time zone. */
    private val ninthDecember = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 9, 12, 0) }.timeInMillis

    /** Taps [text] inside the open dialog (the page may have a button with the same words). */
    private fun tapInDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()

    // --- Recipe page ---

    private fun showRecipe(
        deletedAt: Long? = null,
        onDelete: () -> Unit = {},
        onRestore: () -> Unit = {},
        onDeleteForever: () -> Unit = {},
    ) = compose.setContent {
        CookbookTheme {
            DetailScreen(
                recipe = Recipe(id = 1, name = "Rajma", deletedAt = deletedAt),
                photoFile = { File("none") },
                onBack = {},
                onEdit = {},
                onDelete = onDelete,
                onSetActual = { _, _ -> },
                onRestore = onRestore,
                onDeleteForever = onDeleteForever,
            )
        }
    }

    @Test fun `delete asks before moving to the bin`() {
        var moved = 0
        showRecipe(onDelete = { moved++ })
        compose.onNodeWithContentDescription("Delete recipe").performClick()
        compose.onNodeWithText("Move Rajma to the recycle bin?").assertExists()
        compose.onNodeWithText("You can bring it back from Settings → Recycle bin.").assertExists()
        assertEquals(0, moved)

        tapInDialog("Cancel")
        compose.onNodeWithText("Move Rajma to the recycle bin?").assertDoesNotExist()
        assertEquals(0, moved)

        compose.onNodeWithContentDescription("Delete recipe").performClick()
        tapInDialog("Move to bin")
        assertEquals(1, moved)
    }

    @Test fun `a binned recipe is read-only`() {
        showRecipe(deletedAt = ninthDecember)
        listOf("Edit recipe", "Share recipe", "View PDF", "Delete recipe", "Add to favourites").forEach {
            compose.onNodeWithContentDescription(it).assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("Back").assertExists()
        compose.onNodeWithText("In the recycle bin since 9 Dec 2026").assertExists()
    }

    @Test fun `restore and delete forever on the page ask first`() {
        var restored = 0
        var deleted = 0
        showRecipe(deletedAt = ninthDecember, onRestore = { restored++ }, onDeleteForever = { deleted++ })

        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("Put Rajma back in your recipes?").assertExists()
        assertEquals(0, restored)
        tapInDialog("Restore")
        assertEquals(1, restored)

        compose.onNodeWithText("Delete forever").performClick()
        compose.onNodeWithText("Delete Rajma forever?").assertExists()
        compose.onNodeWithText("This can't be undone.", substring = true).assertExists()
        assertEquals(0, deleted)
        tapInDialog("Delete forever")
        assertEquals(1, deleted)
    }

    // --- Bin screen ---

    private fun showBin(
        recipes: List<BinnedRecipe>,
        onOpenRecipe: (Long) -> Unit = {},
        onRestore: (Long) -> Unit = {},
        onDeleteForever: (Long) -> Unit = {},
    ) = compose.setContent {
        CookbookTheme {
            RecycleBinScreen(
                state = RecycleBinUiState(loading = false, recipes = recipes),
                photoFile = { File("none") },
                onBack = {},
                onOpenRecipe = onOpenRecipe,
                onRestore = onRestore,
                onDeleteForever = onDeleteForever,
            )
        }
    }

    private val two = listOf(
        BinnedRecipe(2, "Upma", null, ninthDecember),
        BinnedRecipe(1, "Rajma", null, ninthDecember - 86_400_000L),
    )

    @Test fun `the bin lists recipes with when they were deleted`() {
        showBin(two)
        compose.onNodeWithText("Recycle bin").assertExists()
        compose.onNodeWithText("Recipes stay here until you delete them forever.").assertExists()
        compose.onNodeWithText("Upma").assertExists()
        compose.onNodeWithText("Deleted 9 Dec 2026").assertExists()
        compose.onNodeWithText("Rajma").assertExists()
        compose.onNodeWithText("Deleted 8 Dec 2026").assertExists()
    }

    @Test fun `an empty bin says so`() {
        showBin(emptyList())
        compose.onNodeWithText("Nothing in the bin.").assertExists()
    }

    @Test fun `restore from the list asks first`() {
        val restored = mutableListOf<Long>()
        showBin(two, onRestore = { restored += it })
        compose.onAllNodesWithText("Restore")[0].performClick()
        compose.onNodeWithText("Put Upma back in your recipes?").assertExists()
        tapInDialog("Cancel")
        assertEquals(emptyList<Long>(), restored)

        compose.onAllNodesWithText("Restore")[0].performClick()
        tapInDialog("Restore")
        assertEquals(listOf(2L), restored)
    }

    @Test fun `delete forever from the list asks first`() {
        val deleted = mutableListOf<Long>()
        showBin(two, onDeleteForever = { deleted += it })
        compose.onAllNodesWithText("Delete forever")[1].performClick()
        compose.onNodeWithText("Delete Rajma forever?").assertExists()
        compose.onNodeWithText("This can't be undone.", substring = true).assertExists()
        assertEquals(emptyList<Long>(), deleted)
        tapInDialog("Delete forever")
        assertEquals(listOf(1L), deleted)
    }

    @Test fun `tapping a recipe opens it`() {
        var opened: Long? = null
        showBin(two, onOpenRecipe = { opened = it })
        compose.onNodeWithText("Upma").performClick()
        assertEquals(2L, opened)
    }

    // --- Settings ---

    private fun showSettings(binCount: Int, onOpenBin: () -> Unit = {}) = compose.setContent {
        CookbookTheme {
            SettingsScreen(
                state = SettingsUiState(binCount = binCount),
                onBack = {},
                onLayout = {},
                onTheme = {},
                onAccent = {},
                onBackUp = {},
                onRestore = {},
                onMessageShown = {},
                onOpenBin = onOpenBin,
            )
        }
    }

    @Test fun `settings shows the bin with its count`() {
        var opened = 0
        showSettings(binCount = 3) { opened++ }
        compose.onNodeWithText("Deleted recipes wait here until you restore them or delete them forever.").assertExists()
        compose.onNodeWithText("Open recycle bin (3)").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test fun `settings with an empty bin shows no count`() {
        showSettings(binCount = 0)
        compose.onNodeWithText("Open recycle bin").assertExists()
    }
}
