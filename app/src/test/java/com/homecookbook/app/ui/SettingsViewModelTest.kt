package com.homecookbook.app.ui

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.BackupManager
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Seed
import com.homecookbook.app.domain.SeedCategory
import com.homecookbook.app.domain.SeedIngredient
import com.homecookbook.app.domain.SeedState
import com.homecookbook.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Restoring a backup made before new built-in ingredients shipped must not leave them missing. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var ingredients: IngredientRepository
    private lateinit var backup: BackupManager

    private fun seedOf(vararg names: String) = Seed(
        version = 1,
        states = listOf(SeedState("boiled", "boiled")),
        categories = listOf(SeedCategory("vegetable", "Vegetables", listOf("boiled"))),
        ingredients = names.map { SeedIngredient(it.lowercase(), it, category = "vegetable") },
    )

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        ingredients = IngredientRepository(db)
        backup = BackupManager(db, tmp.newFolder("photos"))
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun settingsWith(afterRestore: suspend () -> Unit) =
        SettingsViewModel(backup, SettingsStore(context), context.contentResolver, afterRestore = afterRestore)

    private fun SettingsViewModel.awaitMessage(): String =
        runBlocking { withTimeout(5_000) { state.first { it.message != null }.message!! } }

    @Test fun `a restore is followed by the built-in list`() {
        val file = tmp.newFile("old-backup.zip")
        runBlocking {
            ingredients.applySeed(seedOf("Potato", "Onion"))
            file.outputStream().use { backup.export(it) }
        }
        val vm = settingsWith(afterRestore = { ingredients.applySeed(seedOf("Potato", "Onion", "Zucchini")) })

        vm.restoreFrom(Uri.fromFile(file))

        assertEquals("Restored 0 recipes and 0 photos.", vm.awaitMessage())
        val names = runBlocking { ingredients.observeOptions().first().map { it.name } }
        assertEquals(listOf("Onion", "Potato", "Zucchini"), names)
    }

    @Test fun `a failed restore does not re-apply the list`() {
        val file = tmp.newFile("notes.txt").apply { writeText("not a backup") }
        var calls = 0
        val vm = settingsWith(afterRestore = { calls++ })

        vm.restoreFrom(Uri.fromFile(file))

        assertEquals("This file isn't a Cookbook backup.", vm.awaitMessage())
        assertEquals(0, calls)
    }

    @Test fun `the bin count comes from the bin`() {
        val vm = SettingsViewModel(backup, SettingsStore(context), context.contentResolver, binCount = flowOf(2))
        assertEquals(2, runBlocking { withTimeout(5_000) { vm.state.first { it.binCount == 2 }.binCount } })
    }
}
