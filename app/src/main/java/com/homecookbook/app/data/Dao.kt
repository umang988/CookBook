package com.homecookbook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class LineRow(
    val id: Long,
    val recipeId: Long,
    val position: Int,
    val ingredientId: Long,
    val ingredientName: String,
    /** The ingredient's built-in group and key (null for people's own), to tell veg from non-veg. */
    val ingredientCategory: String?,
    val ingredientKey: String?,
    val plannedQty: Double?,
    val plannedUnit: String?,
    val actualQty: Double?,
    val actualUnit: String?,
    val note: String,
    val part: String,
    val optional: Boolean,
)

data class LineStateRow(val recipeIngredientId: Long, val position: Int, val stateId: Long, val stateName: String)

data class OptionStateRow(val ingredientId: Long, val stateId: Long, val stateName: String)

@Dao
interface RecipeDao {
    /** The recipe list: everything not in the recycle bin. */
    @Query("SELECT * FROM recipes WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeRecipes(): Flow<List<RecipeEntity>>

    /** The recycle bin, most recently deleted first. */
    @Query("SELECT * FROM recipes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeBinnedRecipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeRecipe(id: Long): Flow<RecipeEntity?>

    @Query("SELECT * FROM recipe_photos ORDER BY recipeId, position")
    fun observeAllPhotos(): Flow<List<RecipePhotoEntity>>

    @Query("SELECT * FROM recipe_photos WHERE recipeId = :id ORDER BY position")
    fun observePhotos(id: Long): Flow<List<RecipePhotoEntity>>

    @Query("SELECT * FROM steps WHERE recipeId = :id ORDER BY position")
    fun observeSteps(id: Long): Flow<List<StepEntity>>

    /** Every other recipe's steps, for the Method hints; recipes in the recycle bin don't count. */
    @Query(
        """SELECT s.text FROM steps s JOIN recipes r ON r.id = s.recipeId
           WHERE s.recipeId != :id AND r.deletedAt IS NULL ORDER BY s.recipeId, s.position""",
    )
    suspend fun stepTexts(id: Long): List<String>

    @Query(
        """SELECT ri.id, ri.recipeId, ri.position, ri.ingredientId, i.name AS ingredientName,
                  i.category AS ingredientCategory, i.builtInKey AS ingredientKey, ri.plannedQty, ri.plannedUnit, ri.actualQty, ri.actualUnit, ri.note, ri.part, ri.optional
           FROM recipe_ingredients ri JOIN ingredients i ON i.id = ri.ingredientId
           ORDER BY ri.recipeId, ri.position""",
    )
    fun observeAllLines(): Flow<List<LineRow>>

    @Query(
        """SELECT ri.id, ri.recipeId, ri.position, ri.ingredientId, i.name AS ingredientName,
                  i.category AS ingredientCategory, i.builtInKey AS ingredientKey, ri.plannedQty, ri.plannedUnit, ri.actualQty, ri.actualUnit, ri.note, ri.part, ri.optional
           FROM recipe_ingredients ri JOIN ingredients i ON i.id = ri.ingredientId
           WHERE ri.recipeId = :id ORDER BY ri.position""",
    )
    fun observeLines(id: Long): Flow<List<LineRow>>

    @Query(
        """SELECT ris.recipeIngredientId, ris.position, ps.id AS stateId, ps.name AS stateName
           FROM recipe_ingredient_states ris
           JOIN prep_states ps ON ps.id = ris.prepStateId
           JOIN recipe_ingredients ri ON ri.id = ris.recipeIngredientId
           WHERE ri.recipeId = :id ORDER BY ris.recipeIngredientId, ris.position""",
    )
    fun observeLineStates(id: Long): Flow<List<LineStateRow>>

    /** Main-ingredient labels of recipes in the list, still '|'-separated. */
    @Query("SELECT mainIngredients FROM recipes WHERE deletedAt IS NULL AND mainIngredients != ''")
    suspend fun mainIngredientTexts(): List<String>

    @Query("SELECT fileName FROM recipe_photos WHERE recipeId = :id")
    suspend fun photoFiles(id: Long): List<String>

    @Query("SELECT fileName FROM recipe_photos")
    suspend fun allPhotoFiles(): List<String>

    @Query("SELECT createdAt FROM recipes WHERE id = :id")
    suspend fun createdAt(id: Long): Long?

    @Query("SELECT favourite FROM recipes WHERE id = :id")
    suspend fun favourite(id: Long): Boolean?

    /** One statement, so two quick taps always end where they started; updatedAt stays, so the list order doesn't change. */
    @Query("UPDATE recipes SET favourite = NOT favourite WHERE id = :id")
    suspend fun toggleFavourite(id: Long)

    @Query("SELECT deletedAt FROM recipes WHERE id = :id")
    suspend fun deletedAt(id: Long): Long?

    /** Puts the recipe in the recycle bin ([at] = when) or takes it out (null); updatedAt stays, so it returns to its old place. */
    @Query("UPDATE recipes SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: Long, at: Long?)

    @Insert suspend fun insertRecipe(recipe: RecipeEntity): Long
    @Update suspend fun updateRecipe(recipe: RecipeEntity)
    @Query("DELETE FROM recipes WHERE id = :id") suspend fun deleteRecipe(id: Long)

    @Insert suspend fun insertPhotos(photos: List<RecipePhotoEntity>)
    @Query("DELETE FROM recipe_photos WHERE recipeId = :id") suspend fun deletePhotos(id: Long)

    @Insert suspend fun insertSteps(steps: List<StepEntity>)
    @Query("DELETE FROM steps WHERE recipeId = :id") suspend fun deleteSteps(id: Long)

    @Insert suspend fun insertLine(line: RecipeIngredientEntity): Long
    @Insert suspend fun insertLineStates(states: List<RecipeIngredientStateEntity>)
    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :id") suspend fun deleteLines(id: Long)
}

@Dao
interface IngredientDao {
    @Query("SELECT * FROM ingredients WHERE hidden = 0 ORDER BY name COLLATE NOCASE")
    fun observeVisibleIngredients(): Flow<List<IngredientEntity>>

    @Query(
        """SELECT ri.ingredientId FROM recipe_ingredients ri JOIN recipes r ON r.id = ri.recipeId
           GROUP BY ri.ingredientId ORDER BY MAX(r.updatedAt) DESC, MIN(ri.position) ASC LIMIT :limit""",
    )
    fun observeRecentIngredientIds(limit: Int): Flow<List<Long>>

    @Query(
        """SELECT ist.ingredientId, ps.id AS stateId, ps.name AS stateName
           FROM ingredient_states ist JOIN prep_states ps ON ps.id = ist.prepStateId
           ORDER BY ist.ingredientId, ist.position""",
    )
    fun observeOptionStates(): Flow<List<OptionStateRow>>

    @Query("SELECT builtInKey FROM ingredients WHERE builtInKey IS NOT NULL")
    suspend fun ingredientKeys(): List<String>

    @Query("SELECT * FROM prep_states WHERE builtInKey IS NOT NULL")
    suspend fun builtInStates(): List<PrepStateEntity>

    @Query("SELECT * FROM prep_states WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun stateByName(name: String): PrepStateEntity?

    @Query("SELECT * FROM ingredients WHERE builtInKey IS NULL AND hidden = 0 AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun visibleUserIngredientByName(name: String): IngredientEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM ingredient_states WHERE ingredientId = :ingredientId")
    suspend fun maxStatePosition(ingredientId: Long): Int

    @Insert suspend fun insertIngredient(ingredient: IngredientEntity): Long
    @Insert suspend fun insertState(state: PrepStateEntity): Long
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertIngredientStates(links: List<IngredientStateEntity>)

    @Query("UPDATE ingredients SET hidden = 1 WHERE id = :id") suspend fun hide(id: Long)

    /** Import-made ingredients no recipe line uses (recipes in the recycle bin still count). */
    @Query("DELETE FROM ingredients WHERE addedByImport = 1 AND id NOT IN (SELECT ingredientId FROM recipe_ingredients)")
    suspend fun deleteUnusedImported()

    /** Picked by hand: from now on it stays like any ingredient the person added. */
    @Query("UPDATE ingredients SET addedByImport = 0 WHERE id = :id") suspend fun adopt(id: Long)

    @Query("SELECT * FROM prep_states") suspend fun allStates(): List<PrepStateEntity>

    @Query("SELECT * FROM ingredients WHERE builtInKey IS NOT NULL")
    suspend fun builtInIngredients(): List<IngredientEntity>

    @Query("UPDATE ingredients SET aliases = :aliases WHERE id = :id")
    suspend fun setAliases(id: Long, aliases: String)
}

/** Whole-table access for backup and restore. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM recipes") suspend fun recipes(): List<RecipeEntity>
    @Query("SELECT * FROM recipe_photos") suspend fun photos(): List<RecipePhotoEntity>
    @Query("SELECT * FROM steps") suspend fun steps(): List<StepEntity>
    @Query("SELECT * FROM ingredients") suspend fun ingredients(): List<IngredientEntity>
    @Query("SELECT * FROM prep_states") suspend fun prepStates(): List<PrepStateEntity>
    @Query("SELECT * FROM ingredient_states") suspend fun ingredientStates(): List<IngredientStateEntity>
    @Query("SELECT * FROM recipe_ingredients") suspend fun recipeIngredients(): List<RecipeIngredientEntity>
    @Query("SELECT * FROM recipe_ingredient_states") suspend fun recipeIngredientStates(): List<RecipeIngredientStateEntity>

    @Query("DELETE FROM recipe_ingredient_states") suspend fun deleteRecipeIngredientStates()
    @Query("DELETE FROM recipe_ingredients") suspend fun deleteRecipeIngredients()
    @Query("DELETE FROM ingredient_states") suspend fun deleteIngredientStates()
    @Query("DELETE FROM steps") suspend fun deleteSteps()
    @Query("DELETE FROM recipe_photos") suspend fun deletePhotos()
    @Query("DELETE FROM recipes") suspend fun deleteRecipes()
    @Query("DELETE FROM ingredients") suspend fun deleteIngredients()
    @Query("DELETE FROM prep_states") suspend fun deletePrepStates()

    @Insert suspend fun insertRecipes(rows: List<RecipeEntity>)
    @Insert suspend fun insertPhotos(rows: List<RecipePhotoEntity>)
    @Insert suspend fun insertSteps(rows: List<StepEntity>)
    @Insert suspend fun insertIngredients(rows: List<IngredientEntity>)
    @Insert suspend fun insertPrepStates(rows: List<PrepStateEntity>)
    @Insert suspend fun insertIngredientStates(rows: List<IngredientStateEntity>)
    @Insert suspend fun insertRecipeIngredients(rows: List<RecipeIngredientEntity>)
    @Insert suspend fun insertRecipeIngredientStates(rows: List<RecipeIngredientStateEntity>)
}
