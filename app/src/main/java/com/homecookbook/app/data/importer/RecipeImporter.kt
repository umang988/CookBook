package com.homecookbook.app.data.importer

import android.net.Uri
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.domain.ImportAnswer
import com.homecookbook.app.domain.ImportMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

sealed interface ImportResult {
    data class Saved(val recipeId: Long, val message: String) : ImportResult
    data class Failed(val failure: ImportFailure) : ImportResult
}

/** Load the picked file, have it read, map the answer to a recipe and save it. */
class RecipeImporter(
    private val loader: suspend (Uri) -> ImportFile,
    private val reader: () -> RecipeReader,
    private val recipes: RecipeRepository,
    private val ingredients: IngredientRepository,
) {
    suspend fun import(uri: Uri): ImportResult {
        try {
            val file = loader(uri)
            val options = ingredients.observeOptions().first()
            val states = ingredients.allStates()
            val ingredientNames = options.map { it.name }
            val stateNames = states.map { it.name }

            var reworded = false
            var outcome = reader().read(file, ingredientNames, stateNames, reworded = false)
            if (outcome is ReadOutcome.Recitation) {
                reworded = true
                outcome = reader().read(file, ingredientNames, stateNames, reworded = true)
            }
            val answer: ImportAnswer = when (outcome) {
                is ReadOutcome.Answer -> outcome.answer
                is ReadOutcome.Recitation -> return ImportResult.Failed(ImportFailure.REFUSED)
                is ReadOutcome.Failed -> return ImportResult.Failed(outcome.failure)
            }

            val draft = ImportMapper.map(answer, options, states)
            currentCoroutineContext().ensureActive()
            val saved = recipes.saveImport(draft)
            return ImportResult.Saved(saved.recipeId, message(saved.newIngredients, reworded))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ImportException) {
            return ImportResult.Failed(e.failure)
        } catch (e: OutOfMemoryError) {
            // Loading or encoding a big file ran out of memory: a smaller file is the next step.
            return ImportResult.Failed(ImportFailure.TOO_BIG)
        } catch (e: Exception) {
            return ImportResult.Failed(ImportFailure.OTHER)
        }
    }

    private fun message(newIngredients: List<String>, reworded: Boolean) = buildString {
        append("Read from your file. Check everything before cooking.")
        if (newIngredients.isNotEmpty()) append(" Added to your ingredients: ").append(newIngredients.joinToString(", ")).append('.')
        if (reworded) append(" The steps are in Gemini's own words, because Google wouldn't copy them word for word.")
    }
}
