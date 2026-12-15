package com.homecookbook.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RecipeEntity::class, RecipePhotoEntity::class, StepEntity::class,
        IngredientEntity::class, PrepStateEntity::class, IngredientStateEntity::class,
        RecipeIngredientEntity::class, RecipeIngredientStateEntity::class,
    ],
    version = 9,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // 2: recipes.notes
        AutoMigration(from = 2, to = 3), // 3: recipes.videoUrl
        AutoMigration(from = 3, to = 4), // 4: recipes.favourite
        AutoMigration(from = 4, to = 5), // 5: recipes.deletedAt (recycle bin)
        AutoMigration(from = 5, to = 6), // 6: recipes.diet, meals, courses, mainIngredients (labels)
        AutoMigration(from = 6, to = 7), // 7: ingredients.addedByImport
        AutoMigration(from = 7, to = 8), // 8: recipe_ingredients.part
        AutoMigration(from = 8, to = 9), // 9: recipe_ingredients.optional
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao
    abstract fun ingredientDao(): IngredientDao
    abstract fun backupDao(): BackupDao

    companion object {
        fun open(context: Context, name: String = "cookbook.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name).build()
    }
}
