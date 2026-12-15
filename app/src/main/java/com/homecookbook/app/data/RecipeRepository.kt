package com.homecookbook.app.data

import androidx.room.withTransaction
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.BinnedRecipe
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.ImportDraft
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.IngredientTarget
import com.homecookbook.app.domain.IngredientOption
import com.homecookbook.app.domain.LabelCodec
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.NonVegIngredients
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeLabels
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.domain.SavedImport
import com.homecookbook.app.domain.Seed
import com.homecookbook.app.domain.SeedPlanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private const val ALIAS_SEPARATOR = "|"

private fun amountOf(qty: Double?, unitCode: String?) = Amount(qty, MeasureUnit.fromCode(unitCode))

private fun LineRow.nonVeg() = NonVegIngredients.isNonVeg(ingredientCategory, ingredientKey)

private fun RecipeEntity.labels() = RecipeLabels(
    diet = Diet.fromCode(diet),
    meals = LabelCodec.meals(meals),
    courses = LabelCodec.courses(courses),
    mainIngredients = LabelCodec.names(mainIngredients),
)

class RecipeRepository(private val db: AppDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.recipeDao()
    private val ingredientDao = db.ingredientDao()

    fun observeSummaries(): Flow<List<RecipeSummary>> =
        combine(dao.observeRecipes(), dao.observeAllPhotos(), dao.observeAllLines()) { recipes, photos, lines ->
            val coverByRecipe = photos.groupBy { it.recipeId }.mapValues { (_, list) -> list.minBy { it.position }.fileName }
            val linesByRecipe = lines.groupBy { it.recipeId }
            recipes.map { recipe ->
                val recipeLines = linesByRecipe[recipe.id].orEmpty()
                RecipeSummary(
                    id = recipe.id,
                    name = recipe.name,
                    description = recipe.description,
                    coverPhoto = coverByRecipe[recipe.id],
                    servings = recipe.servings,
                    ingredientCount = recipeLines.size,
                    ingredientNames = recipeLines.map { it.ingredientName },
                    updatedAt = recipe.updatedAt,
                    favourite = recipe.favourite,
                    labels = recipe.labels().let { labels ->
                        labels.copy(diet = labels.diet ?: Diet.fromIngredients(recipeLines.map { it.nonVeg() }))
                    },
                )
            }
        }

    fun observeRecipe(id: Long): Flow<Recipe?> =
        combine(
            dao.observeRecipe(id), dao.observePhotos(id), dao.observeSteps(id), dao.observeLines(id), dao.observeLineStates(id),
        ) { recipe, photos, steps, lines, lineStates ->
            recipe ?: return@combine null
            val statesByLine = lineStates.groupBy { it.recipeIngredientId }
            Recipe(
                id = recipe.id,
                name = recipe.name,
                description = recipe.description,
                servings = recipe.servings,
                weight = if (recipe.weightQty == null && recipe.weightUnit == null) null else amountOf(recipe.weightQty, recipe.weightUnit),
                photos = photos.map { it.fileName },
                ingredients = lines.map { line ->
                    IngredientLine(
                        ingredientId = line.ingredientId,
                        ingredientName = line.ingredientName,
                        states = statesByLine[line.id].orEmpty().map { PrepStateRef(it.stateId, it.stateName) },
                        planned = amountOf(line.plannedQty, line.plannedUnit),
                        actual = amountOf(line.actualQty, line.actualUnit),
                        note = line.note,
                        nonVeg = line.nonVeg(),
                        part = line.part,
                        optional = line.optional,
                    )
                },
                steps = steps.map { it.text },
                notes = recipe.notes,
                videoUrl = recipe.videoUrl,
                updatedAt = recipe.updatedAt,
                favourite = recipe.favourite,
                deletedAt = recipe.deletedAt,
                labels = recipe.labels(),
            )
        }

    /** The recycle bin, most recently deleted first, each with its cover photo. */
    fun observeBin(): Flow<List<BinnedRecipe>> =
        combine(dao.observeBinnedRecipes(), dao.observeAllPhotos()) { recipes, photos ->
            val coverByRecipe = photos.groupBy { it.recipeId }.mapValues { (_, list) -> list.minBy { it.position }.fileName }
            recipes.map { BinnedRecipe(it.id, it.name, coverByRecipe[it.id], it.deletedAt ?: 0L) }
        }

    /** Moves the recipe to the recycle bin; everything about it (photos too) stays until it's deleted forever. */
    suspend fun moveToBin(id: Long) = dao.setDeletedAt(id, clock())

    /** Takes the recipe out of the recycle bin, back to its old place in the list. */
    suspend fun restoreFromBin(id: Long) = dao.setDeletedAt(id, null)

    /**
     * Saves the whole recipe, replacing its photos, lines and steps. Returns its id. The favourite flag and the
     * recycle-bin date are kept as stored (only [toggleFavourite], [moveToBin] and [restoreFromBin] change them),
     * so an editor holding an older copy can't undo a heart or pull a recipe out of the bin.
     */
    suspend fun save(recipe: Recipe): Long = db.withTransaction {
        val now = clock()
        val row = RecipeEntity(
            id = recipe.id,
            name = recipe.name,
            description = recipe.description,
            servings = recipe.servings,
            weightQty = recipe.weight?.qty,
            weightUnit = recipe.weight?.unit?.code,
            createdAt = if (recipe.id == 0L) now else dao.createdAt(recipe.id) ?: now,
            updatedAt = now,
            notes = recipe.notes,
            videoUrl = recipe.videoUrl,
            favourite = recipe.id != 0L && dao.favourite(recipe.id) == true,
            deletedAt = if (recipe.id == 0L) null else dao.deletedAt(recipe.id),
            diet = recipe.labels.diet?.code,
            meals = LabelCodec.encode(recipe.labels.meals),
            courses = LabelCodec.encode(recipe.labels.courses),
            mainIngredients = LabelCodec.encodeNames(recipe.labels.mainIngredients),
        )
        val id = if (recipe.id == 0L) {
            dao.insertRecipe(row)
        } else {
            dao.updateRecipe(row)
            dao.deletePhotos(recipe.id)
            dao.deleteSteps(recipe.id)
            dao.deleteLines(recipe.id)
            recipe.id
        }
        dao.insertPhotos(recipe.photos.mapIndexed { i, file -> RecipePhotoEntity(recipeId = id, fileName = file, position = i) })
        dao.insertSteps(recipe.steps.mapIndexed { i, text -> StepEntity(recipeId = id, position = i, text = text) })
        recipe.ingredients.forEachIndexed { i, line ->
            val lineId = dao.insertLine(
                RecipeIngredientEntity(
                    recipeId = id,
                    position = i,
                    ingredientId = line.ingredientId,
                    plannedQty = line.planned.qty,
                    plannedUnit = line.planned.unit?.code,
                    actualQty = line.actual.qty,
                    actualUnit = line.actual.unit?.code,
                    note = line.note,
                    part = line.part,
                    optional = line.optional,
                ),
            )
            dao.insertLineStates(line.states.mapIndexed { p, state -> RecipeIngredientStateEntity(lineId, p, state.id) })
        }
        ingredientDao.deleteUnusedImported()
        id
    }

    /**
     * Saves a recipe read from a file. Names the person's list lacks become ingredients marked as made by the
     * import (a name already on the list, in any letter case, is reused); the states chosen are offered for
     * their ingredients. [SavedImport.newIngredients] lists the names actually added, in line order.
     */
    suspend fun saveImport(draft: ImportDraft): SavedImport = db.withTransaction {
        val created = LinkedHashMap<String, Pair<Long, IngredientEntity>>() // lower-cased name -> id and row
        val newNames = mutableListOf<String>()
        val lines = draft.lines.map { line ->
            val (id, entity) = when (val target = line.target) {
                is IngredientTarget.Existing -> {
                    val option = target.option
                    option.id to IngredientEntity(name = option.name, aliases = "", category = option.category, builtInKey = null)
                }
                is IngredientTarget.New -> {
                    val name = target.name.trim()
                    created.getOrPut(name.lowercase()) {
                        val own = ingredientDao.visibleUserIngredientByName(name)
                        if (own != null) {
                            own.id to own
                        } else {
                            val row = IngredientEntity(name = name, aliases = "", category = null, builtInKey = null, addedByImport = true)
                            newNames += name
                            ingredientDao.insertIngredient(row) to row
                        }
                    }
                }
            }
            line.states.forEach { state -> // IGNORE: a state already offered keeps its place
                ingredientDao.insertIngredientStates(listOf(IngredientStateEntity(id, state.id, ingredientDao.maxStatePosition(id) + 1)))
            }
            val option = (line.target as? IngredientTarget.Existing)?.option
            IngredientLine(
                ingredientId = id,
                ingredientName = option?.name ?: entity.name,
                states = line.states,
                planned = line.planned,
                nonVeg = option?.nonVeg ?: NonVegIngredients.isNonVeg(entity.category, entity.builtInKey),
                part = line.part,
                optional = line.optional,
            )
        }
        val recipeId = save(
            Recipe(
                name = draft.name,
                description = draft.description,
                servings = draft.servings,
                ingredients = lines,
                steps = draft.steps,
                notes = draft.notes,
            ),
        )
        SavedImport(recipeId, newNames)
    }

    /** Main ingredients typed on recipes in the list, each spelling once, for the editor to offer again. */
    suspend fun usedMainIngredients(): List<String> = dao.mainIngredientTexts().flatMap(LabelCodec::names).distinct()

    /** Marks the recipe as a favourite, or unmarks it. */
    suspend fun toggleFavourite(id: Long) = dao.toggleFavourite(id)

    /** The steps of every recipe but [exceptRecipeId] (0: all of them), for the Method hints to learn from. */
    suspend fun stepTexts(exceptRecipeId: Long): List<String> = dao.stepTexts(exceptRecipeId)

    /** Deletes the recipe for good (the bin's Delete forever) and returns the photo file names it used, for the caller to remove. */
    suspend fun delete(id: Long): List<String> = db.withTransaction {
        val files = dao.photoFiles(id)
        dao.deleteRecipe(id)
        ingredientDao.deleteUnusedImported()
        files
    }
}

class IngredientRepository(private val db: AppDatabase) {
    private val dao = db.ingredientDao()

    fun observeOptions(): Flow<List<IngredientOption>> =
        combine(dao.observeVisibleIngredients(), dao.observeOptionStates()) { ingredients, states ->
            val statesByIngredient = states.groupBy { it.ingredientId }
            ingredients.map { ingredient ->
                IngredientOption(
                    id = ingredient.id,
                    name = ingredient.name,
                    aliases = ingredient.aliases.split(ALIAS_SEPARATOR).filter { it.isNotBlank() },
                    category = ingredient.category,
                    states = statesByIngredient[ingredient.id].orEmpty().map { PrepStateRef(it.stateId, it.stateName) },
                    nonVeg = NonVegIngredients.isNonVeg(ingredient.category, ingredient.builtInKey),
                )
            }
        }

    /** The person picked this ingredient by hand, so it is theirs now and the import cleanup leaves it alone. */
    suspend fun adopt(id: Long) = dao.adopt(id)

    suspend fun allStates(): List<PrepStateRef> = dao.allStates().map { PrepStateRef(it.id, it.name) }

    suspend fun addIngredient(name: String, aliases: List<String> = emptyList()): Long =
        dao.insertIngredient(
            IngredientEntity(
                name = name.trim(),
                aliases = aliases.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(ALIAS_SEPARATOR),
                category = null,
                builtInKey = null,
            ),
        )

    /** Adds a prep state (reusing one with the same name) and offers it for [ingredientId]. Returns the state's id. */
    suspend fun addState(ingredientId: Long, name: String): Long = db.withTransaction {
        val clean = name.trim()
        val stateId = dao.stateByName(clean)?.id ?: dao.insertState(PrepStateEntity(name = clean, builtInKey = null))
        dao.insertIngredientStates(listOf(IngredientStateEntity(ingredientId, stateId, dao.maxStatePosition(ingredientId) + 1)))
        stateId
    }

    /** Ingredients used in recipes, those in the most recently changed recipes first. */
    fun observeRecentIngredientIds(limit: Int = 24): Flow<List<Long>> = dao.observeRecentIngredientIds(limit)

    /** Built-in and used ingredients are hidden rather than deleted, so recipes and future seeds stay intact. */
    suspend fun hide(ingredientId: Long) = dao.hide(ingredientId)

    /**
     * Adds whatever the built-in list has that this phone doesn't. Never renames, re-adds or un-hides
     * existing items; the only change to them is taking the newer list's other names ("aubergine" for
     * Brinjal, or a wrong one removed), which people can't edit themselves.
     */
    suspend fun applySeed(seed: Seed): Unit = db.withTransaction {
        syncAliases(seed)
        val stateIdByKey = dao.builtInStates().associate { it.builtInKey!! to it.id }.toMutableMap()
        val plan = SeedPlanner.plan(seed, dao.ingredientKeys().toSet(), stateIdByKey.keys)
        plan.newStates.forEach { state ->
            stateIdByKey[state.key] = dao.stateByName(state.name)?.id
                ?: dao.insertState(PrepStateEntity(name = state.name, builtInKey = state.key))
        }
        plan.newIngredients.forEach { ingredient ->
            if (dao.visibleUserIngredientByName(ingredient.name) != null) return@forEach
            val id = dao.insertIngredient(
                IngredientEntity(
                    name = ingredient.name,
                    aliases = ingredient.aliases.joinToString(ALIAS_SEPARATOR),
                    category = ingredient.category,
                    builtInKey = ingredient.key,
                ),
            )
            dao.insertIngredientStates(
                ingredient.stateKeys.mapIndexedNotNull { i, key -> stateIdByKey[key]?.let { IngredientStateEntity(id, it, i) } },
            )
        }
    }

    /** Built-in items on the phone take the list's current other names, so corrections reach them too. */
    private suspend fun syncAliases(seed: Seed) {
        val seedAliases = seed.ingredients.associate { it.key to it.aliases.joinToString(ALIAS_SEPARATOR) }
        dao.builtInIngredients().forEach { stored ->
            val wanted = seedAliases[stored.builtInKey] ?: return@forEach
            if (stored.aliases != wanted) dao.setAliases(stored.id, wanted)
        }
    }
}
