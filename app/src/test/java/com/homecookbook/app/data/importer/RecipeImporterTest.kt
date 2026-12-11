package com.homecookbook.app.data.importer

import android.net.Uri
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.AnswerIngredient
import com.homecookbook.app.domain.ImportAnswer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipeImporterTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var ingredients: IngredientRepository
    private val uri: Uri = Uri.parse("content://test/file")
    private val file = ImportFile("image/jpeg", byteArrayOf(1, 2, 3))

    private class FakeReader(private val outcomes: List<ReadOutcome>) : RecipeReader {
        val rewordedCalls = mutableListOf<Boolean>()
        val seenIngredients = mutableListOf<List<String>>()
        val seenStates = mutableListOf<List<String>>()
        override suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome {
            rewordedCalls += reworded
            seenIngredients += ingredientNames
            seenStates += stateNames
            return outcomes[rewordedCalls.size - 1]
        }
        override suspend fun checkKey(key: String): ImportFailure? = null
    }

    @Before fun setUp() = runBlocking {
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        ingredients = IngredientRepository(db)
        val potato = ingredients.addIngredient("Potato")
        ingredients.addState(potato, "boiled")
        Unit
    }

    @After fun tearDown() = db.close()

    private fun answer(vararg names: String) = ImportAnswer(
        found = true,
        name = "Cherry cake",
        steps = listOf("Bake."),
        ingredients = names.map { AnswerIngredient(written = "1 $it", name = it, quantity = 1.0, unit = "piece") },
    )

    private fun importer(reader: RecipeReader, loader: suspend (Uri) -> ImportFile = { file }) =
        RecipeImporter(loader, { reader }, recipes, ingredients)

    private suspend fun recipeCount() = recipes.observeSummaries().first().size
    private suspend fun hasIngredient(name: String) = ingredients.observeOptions().first().any { it.name == name }

    @Test fun `successful import saves and explains`() = runBlocking {
        val reader = FakeReader(listOf(ReadOutcome.Answer(answer("Kirsch", "Potato"))))

        val result = importer(reader).import(uri)

        result as ImportResult.Saved
        assertEquals("Read from your file. Check everything before cooking. Added to your ingredients: Kirsch.", result.message)
        assertEquals("Cherry cake", recipes.observeRecipe(result.recipeId).first()?.name)
        assertEquals(listOf(false), reader.rewordedCalls)
        assertTrue("Potato" in reader.seenIngredients.single())
        assertEquals(listOf("boiled"), reader.seenStates.single())
    }

    @Test fun `running out of memory while loading is too big`() = runBlocking {
        val result = importer(FakeReader(emptyList()), loader = { throw OutOfMemoryError() }).import(uri)
        assertEquals(ImportResult.Failed(ImportFailure.TOO_BIG), result)
        assertEquals(0, recipeCount())
    }

    @Test fun `recitation then success says the steps were reworded`() = runBlocking {
        val reader = FakeReader(listOf(ReadOutcome.Recitation, ReadOutcome.Answer(answer("Potato"))))

        val result = importer(reader).import(uri)

        result as ImportResult.Saved
        assertEquals(listOf(false, true), reader.rewordedCalls)
        assertEquals(
            "Read from your file. Check everything before cooking. The steps are in Gemini's own words, because Google wouldn't copy them word for word.",
            result.message,
        )
    }

    @Test fun `recitation twice is refused`() = runBlocking {
        val reader = FakeReader(listOf(ReadOutcome.Recitation, ReadOutcome.Recitation))

        assertEquals(ImportResult.Failed(ImportFailure.REFUSED), importer(reader).import(uri))
        assertEquals(0, recipeCount())
    }

    @Test fun `recitation then limit fails with the limit message`() = runBlocking {
        val reader = FakeReader(listOf(ReadOutcome.Recitation, ReadOutcome.Failed(ImportFailure.LIMIT)))

        assertEquals(ImportResult.Failed(ImportFailure.LIMIT), importer(reader).import(uri))
        assertEquals(0, recipeCount())
        assertFalse(hasIngredient("Kirsch"))
    }

    @Test fun `cancelled import saves nothing`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val reader = object : RecipeReader {
            override suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    return ReadOutcome.Answer(answer("Kirsch")) // a reader that answers anyway
                }
            }
            override suspend fun checkKey(key: String): ImportFailure? = null
        }
        var returned: ImportResult? = null
        val job = async(start = CoroutineStart.UNDISPATCHED) { importer(reader).import(uri).also { returned = it } }
        started.await()

        job.cancel()

        try {
            job.await()
            fail("expected a CancellationException")
        } catch (e: CancellationException) {
            // expected
        }
        assertEquals("import must not return a result once cancelled", null, returned)
        assertEquals(0, recipeCount())
        assertFalse(hasIngredient("Kirsch"))
    }

    @Test fun `loader failure is passed on`() = runBlocking {
        val reader = FakeReader(emptyList())

        val result = importer(reader) { throw ImportException(ImportFailure.TOO_BIG) }.import(uri)

        assertEquals(ImportResult.Failed(ImportFailure.TOO_BIG), result)
        assertTrue(reader.rewordedCalls.isEmpty())
    }
}
