package com.homecookbook.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.importer.ImportResultStore
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.data.importer.ImportFile
import com.homecookbook.app.data.importer.ReadOutcome
import com.homecookbook.app.data.importer.RecipeImporter
import com.homecookbook.app.data.importer.RecipeReader
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.AnswerIngredient
import com.homecookbook.app.domain.ImportAnswer
import com.homecookbook.app.ui.importer.ImportUiState
import com.homecookbook.app.ui.importer.ImportViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ImportViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private val uri: Uri = Uri.parse("content://test/one")

    /** Answers from [outcomes] in turn; when [gate] is set, waits for it first. */
    private class FakeReader(private val outcomes: MutableList<ReadOutcome>, val gate: CompletableDeferred<Unit>? = null) : RecipeReader {
        var calls = 0
        override suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome {
            calls++
            gate?.await()
            return outcomes.removeAt(0)
        }
        override suspend fun checkKey(key: String): ImportFailure? = null
    }

    private val answer = ImportAnswer(
        found = true,
        name = "Cherry cake",
        steps = listOf("Bake."),
        ingredients = listOf(AnswerIngredient(written = "1 Potato", name = "Potato", quantity = 1.0, unit = "piece")),
    )

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        runBlocking { IngredientRepository(db).addIngredient("Potato") }
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private val results = ImportResultStore(ApplicationProvider.getApplicationContext<Context>())

    private fun vm(reader: RecipeReader, handle: SavedStateHandle = SavedStateHandle()) = ImportViewModel(
        handle,
        uri,
        RecipeImporter({ ImportFile("image/jpeg", byteArrayOf(1)) }, { reader }, recipes, IngredientRepository(db)),
        results,
    )

    private fun ImportViewModel.await(predicate: (ImportUiState) -> Boolean) =
        runBlocking { withTimeout(5_000) { state.first(predicate) } }

    private fun recipeCount() = runBlocking { recipes.observeSummaries().first().size }

    @Test fun `starts reading, then is done with the message`() {
        val gate = CompletableDeferred<Unit>()
        val model = vm(FakeReader(mutableListOf(ReadOutcome.Answer(answer)), gate))
        assertEquals(ImportUiState.Reading, model.state.value)
        gate.complete(Unit)
        val done = model.await { it is ImportUiState.Done } as ImportUiState.Done
        assertTrue(done.message.startsWith("Read from your file."))
        assertEquals(1, recipeCount())
    }

    @Test fun `cancel during reading saves no recipe`() {
        val gate = CompletableDeferred<Unit>()
        val reader = FakeReader(mutableListOf(ReadOutcome.Answer(answer)), gate)
        val model = vm(reader)
        model.cancel()
        gate.complete(Unit)
        assertEquals(ImportUiState.Reading, model.state.value)
        assertEquals(0, recipeCount())
    }

    @Test fun `a failure is shown`() {
        val model = vm(FakeReader(mutableListOf(ReadOutcome.Failed(ImportFailure.LIMIT))))
        assertEquals(ImportUiState.Failed(ImportFailure.LIMIT), model.await { it !is ImportUiState.Reading })
    }

    @Test fun `retry reads again`() {
        val reader = FakeReader(mutableListOf(ReadOutcome.Failed(ImportFailure.LIMIT), ReadOutcome.Answer(answer)))
        val model = vm(reader)
        model.await { it is ImportUiState.Failed }
        model.retry()
        model.await { it is ImportUiState.Done }
        assertEquals(2, reader.calls)
    }

    @Test fun `retryWith changes the file being read`() {
        val model = vm(FakeReader(mutableListOf(ReadOutcome.Failed(ImportFailure.NO_RECIPE), ReadOutcome.Answer(answer))))
        model.await { it is ImportUiState.Failed }
        val other = Uri.parse("content://test/two")
        model.retryWith(other)
        assertEquals(other, model.uri.value)
        model.await { it is ImportUiState.Done }
    }

    @Test fun `a restored page for an import that already saved shows Done and reads nothing`() {
        val first = vm(FakeReader(mutableListOf(ReadOutcome.Answer(answer))))
        val done = first.await { it is ImportUiState.Done } as ImportUiState.Done

        val counting = FakeReader(mutableListOf(ReadOutcome.Answer(answer)))
        val restored = vm(counting, SavedStateHandle(mapOf("importId" to first.importId)))

        val again = restored.state.value as ImportUiState.Done
        assertEquals(done.recipeId, again.recipeId)
        assertEquals(done.message, again.message)
        assertEquals(0, counting.calls)
        assertEquals(1, recipeCount())
    }

    @Test fun `the saved note is gone once the page is cleared`() {
        val store = ViewModelStore()
        val owner = ViewModelProvider(store, viewModelFactory {
            initializer { vm(FakeReader(mutableListOf(ReadOutcome.Answer(answer)))) }
        })[ImportViewModel::class.java]
        owner.await { it is ImportUiState.Done }
        assertTrue(results.get(owner.importId) != null)
        store.clear()
        assertEquals(null, results.get(owner.importId))
    }

    @Test fun `done is handled once`() {
        val model = vm(FakeReader(mutableListOf(ReadOutcome.Answer(answer))))
        model.await { it is ImportUiState.Done }
        model.doneHandled()
        assertTrue((model.state.value as ImportUiState.Done).handled)
    }

    @Test fun `the file chosen later is the one a restored page uses`() {
        val handle = SavedStateHandle()
        val model = vm(FakeReader(mutableListOf(ReadOutcome.Failed(ImportFailure.NO_RECIPE), ReadOutcome.Failed(ImportFailure.NO_RECIPE))), handle)
        model.await { it is ImportUiState.Failed }
        val other = Uri.parse("content://test/two")
        model.retryWith(other)
        val restored = vm(FakeReader(mutableListOf(ReadOutcome.Failed(ImportFailure.NO_RECIPE))), handle)
        assertEquals(other, restored.uri.value)
    }
}
