package com.homecookbook.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

// Entities double as the backup file's rows (kotlinx.serialization), so the backup always
// matches the database exactly. BackupData.FORMAT_VERSION tracks changes to these shapes.

@Serializable
@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val servings: Int?,
    val weightQty: Double?,
    val weightUnit: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Added in database version 2; older backups have no notes and get "". */
    @ColumnInfo(defaultValue = "") val notes: String = "",
    /** Added in database version 3: a video of the recipe (usually YouTube), as typed. Older backups get "". */
    @ColumnInfo(defaultValue = "") val videoUrl: String = "",
    /** Added in database version 4: marked with the heart on the recipe page. Older backups get false. */
    @ColumnInfo(defaultValue = "0") val favourite: Boolean = false,
    /** Added in database version 5: when the recipe went to the recycle bin; null while it's in the recipe list. */
    @ColumnInfo(defaultValue = "NULL") val deletedAt: Long? = null,
    /** Added in database version 6: "veg" or "non_veg" when picked; null means worked out from the ingredients. */
    @ColumnInfo(defaultValue = "NULL") val diet: String? = null,
    /** Added in database version 6, like [courses] and [mainIngredients]: '|'-separated (see LabelCodec). Older backups get "". */
    @ColumnInfo(defaultValue = "") val meals: String = "",
    @ColumnInfo(defaultValue = "") val courses: String = "",
    @ColumnInfo(defaultValue = "") val mainIngredients: String = "",
)

@Serializable
@Entity(
    tableName = "recipe_photos",
    foreignKeys = [ForeignKey(entity = RecipeEntity::class, parentColumns = ["id"], childColumns = ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId")],
)
data class RecipePhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val fileName: String,
    val position: Int,
)

@Serializable
@Entity(
    tableName = "steps",
    foreignKeys = [ForeignKey(entity = RecipeEntity::class, parentColumns = ["id"], childColumns = ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId")],
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val position: Int,
    val text: String,
)

/** [builtInKey] is set for items from the built-in list (stable across versions), null for the user's own. */
@Serializable
@Entity(tableName = "ingredients", indices = [Index(value = ["builtInKey"], unique = true)])
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Hindi and other names, separated by '|'. */
    val aliases: String,
    val category: String?,
    val builtInKey: String?,
    val hidden: Boolean = false,
    /** Added in database version 7: made by importing a recipe; removed once no recipe line uses it, unless picked by hand. Older backups get false. */
    @ColumnInfo(defaultValue = "0") val addedByImport: Boolean = false,
)

@Serializable
@Entity(tableName = "prep_states", indices = [Index(value = ["builtInKey"], unique = true)])
data class PrepStateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val builtInKey: String?,
)

/** Which prep states are offered for an ingredient, in display order. */
@Serializable
@Entity(
    tableName = "ingredient_states",
    primaryKeys = ["ingredientId", "prepStateId"],
    foreignKeys = [
        ForeignKey(entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PrepStateEntity::class, parentColumns = ["id"], childColumns = ["prepStateId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("prepStateId")],
)
data class IngredientStateEntity(
    val ingredientId: Long,
    val prepStateId: Long,
    val position: Int,
)

@Serializable
@Entity(
    tableName = "recipe_ingredients",
    foreignKeys = [
        ForeignKey(entity = RecipeEntity::class, parentColumns = ["id"], childColumns = ["recipeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"]),
    ],
    indices = [Index("recipeId"), Index("ingredientId")],
)
data class RecipeIngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val position: Int,
    val ingredientId: Long,
    val plannedQty: Double?,
    val plannedUnit: String?,
    val actualQty: Double?,
    val actualUnit: String?,
    val note: String,
    /** Added in database version 8: the part this line is under ("Dough"); "" = none. Older backups get "". */
    @ColumnInfo(defaultValue = "") val part: String = "",
    /** Added in database version 9: the recipe can be made without it. Older backups get false. */
    @ColumnInfo(defaultValue = "0") val optional: Boolean = false,
)

/** The prep states chosen on one recipe line, in the order they were tapped. */
@Serializable
@Entity(
    tableName = "recipe_ingredient_states",
    primaryKeys = ["recipeIngredientId", "position"],
    foreignKeys = [
        ForeignKey(entity = RecipeIngredientEntity::class, parentColumns = ["id"], childColumns = ["recipeIngredientId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PrepStateEntity::class, parentColumns = ["id"], childColumns = ["prepStateId"]),
    ],
    indices = [Index("prepStateId")],
)
data class RecipeIngredientStateEntity(
    val recipeIngredientId: Long,
    val position: Int,
    val prepStateId: Long,
)
