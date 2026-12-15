package com.homecookbook.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Builds the database exactly as an older version of the app left it on a phone (from the exported schema),
 * then opens it the way the app does, so Room runs its migrations and checks the result.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    // Not the app's own file: the app seeds cookbook.db in the background as soon as it starts.
    private val DB_NAME = "migration-test.db"
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun createDatabase(version: Int): File {
        val schema = Json.parseToJsonElement(File("schemas/com.homecookbook.app.data.AppDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(DB_NAME).apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.getValue("entities").jsonArray.forEach { entity ->
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                val statements = listOf(entity.jsonObject.getValue("createSql")) +
                    (entity.jsonObject["indices"]?.jsonArray?.map { it.jsonObject.getValue("createSql") } ?: emptyList())
                statements.forEach { db.execSQL(it.jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL(
                "INSERT INTO recipes (id, name, description, servings, weightQty, weightUnit, createdAt, updatedAt) " +
                    "VALUES (1, 'Aloo jeera', '', 3, NULL, NULL, 10, 10)",
            )
            db.version = version
        }
        return file
    }

    @Test fun `version 1 database opens with empty notes and no video link`() = runBlocking {
        createDatabase(1)
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val recipe = RecipeRepository(db).observeRecipe(1).first()!!
            assertEquals("Aloo jeera", recipe.name)
            assertEquals(3, recipe.servings)
            assertEquals("", recipe.notes)
            assertEquals("", recipe.videoUrl)
        } finally {
            db.close()
        }
    }

    @Test fun `version 2 database opens with no video link`() = runBlocking {
        createDatabase(2)
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val recipe = RecipeRepository(db).observeRecipe(1).first()!!
            assertEquals("Aloo jeera", recipe.name)
            assertEquals("", recipe.videoUrl)
        } finally {
            db.close()
        }
    }

    @Test fun `version 3 database opens with no favourites`() = runBlocking {
        createDatabase(3)
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val recipe = RecipeRepository(db).observeRecipe(1).first()!!
            assertEquals("Aloo jeera", recipe.name)
            assertEquals(false, recipe.favourite)
        } finally {
            db.close()
        }
    }

    @Test fun `version 4 database opens with nothing in the bin`() = runBlocking {
        createDatabase(4)
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val repo = RecipeRepository(db)
            assertEquals(null, repo.observeRecipe(1).first()!!.deletedAt)
            assertEquals(listOf("Aloo jeera"), repo.observeSummaries().first().map { it.name })
            assertEquals(emptyList<Any>(), repo.observeBin().first())
        } finally {
            db.close()
        }
    }

    @Test fun `version 5 database opens with no labels`() = runBlocking {
        createDatabase(5)
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val repo = RecipeRepository(db)
            assertEquals(com.homecookbook.app.domain.RecipeLabels(), repo.observeRecipe(1).first()!!.labels)
            assertEquals(listOf("Aloo jeera"), repo.observeSummaries().first().map { it.name })
        } finally {
            db.close()
        }
    }

    @Test fun `version 6 database opens with nothing marked as imported`() = runBlocking {
        val file = createDatabase(6)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("INSERT INTO ingredients (id, name, aliases, category, builtInKey, hidden) VALUES (1, 'Jaggery syrup', '', NULL, NULL, 0)")
        }
        val db = AppDatabase.open(context, DB_NAME)
        try {
            assertEquals(listOf(false), db.backupDao().ingredients().map { it.addedByImport })
        } finally {
            db.close()
        }
    }

    @Test fun `version 7 database opens with no parts`() = runBlocking {
        val file = createDatabase(7)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("INSERT INTO ingredients (id, name, aliases, category, builtInKey, hidden, addedByImport) VALUES (1, 'Potato', '', NULL, NULL, 0, 0)")
            db.execSQL("INSERT INTO recipe_ingredients (id, recipeId, position, ingredientId, plannedQty, plannedUnit, actualQty, actualUnit, note) VALUES (1, 1, 0, 1, 2.0, 'PIECE', NULL, NULL, '')")
        }
        val db = AppDatabase.open(context, DB_NAME)
        try {
            assertEquals("", RecipeRepository(db).observeRecipe(1).first()!!.ingredients.single().part)
        } finally {
            db.close()
        }
    }

    @Test fun `version 8 database opens with nothing optional`() = runBlocking {
        val file = createDatabase(8)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("INSERT INTO ingredients (id, name, aliases, category, builtInKey, hidden, addedByImport) VALUES (1, 'Potato', '', NULL, NULL, 0, 0)")
            db.execSQL("INSERT INTO recipe_ingredients (id, recipeId, position, ingredientId, plannedQty, plannedUnit, actualQty, actualUnit, note, part) VALUES (1, 1, 0, 1, 2.0, 'PIECE', NULL, NULL, '', 'Sauce')")
        }
        val db = AppDatabase.open(context, DB_NAME)
        try {
            val line = RecipeRepository(db).observeRecipe(1).first()!!.ingredients.single()
            assertEquals(false, line.optional)
            assertEquals("Sauce", line.part)
        } finally {
            db.close()
        }
    }
}
