package com.homecookbook.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupException(message: String) : Exception(message)

data class BackupSummary(val recipes: Int, val photos: Int)

/** Just enough of backup.json to decide whether we can read the rest. */
@Serializable
private data class BackupHeader(val app: String = "", val formatVersion: Int = 0)

@Serializable
data class BackupData(
    val app: String = APP_ID,
    val formatVersion: Int = FORMAT_VERSION,
    val exportedAt: Long,
    val recipes: List<RecipeEntity> = emptyList(),
    val photos: List<RecipePhotoEntity> = emptyList(),
    val steps: List<StepEntity> = emptyList(),
    val ingredients: List<IngredientEntity> = emptyList(),
    val prepStates: List<PrepStateEntity> = emptyList(),
    val ingredientStates: List<IngredientStateEntity> = emptyList(),
    val recipeIngredients: List<RecipeIngredientEntity> = emptyList(),
    val recipeIngredientStates: List<RecipeIngredientStateEntity> = emptyList(),
) {
    companion object {
        const val APP_ID = "cookbook"
        /** Bump when the entities change shape, and teach [BackupManager.restore] to read older versions. */
        // 2: recipes.notes, 3: recipes.videoUrl, 4: recipes.favourite, 5: recipes.deletedAt (recycle bin; the bin
        // is backed up too), 6: recipes.diet/meals/courses/mainIngredients (labels), 7: ingredients.addedByImport, 8: recipe_ingredients.part,
        // 9: recipe_ingredients.optional. Older files read fine: missing fields take their defaults ("", false, not in
        // the bin, no labels).
        const val FORMAT_VERSION = 9
    }
}

/**
 * One zip holds everything: `backup.json` (every table) plus `photos/<file>`.
 * Restore checks the whole file before touching anything, then replaces all data on the phone.
 */
class BackupManager(
    private val db: AppDatabase,
    private val photoDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.backupDao()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun export(out: OutputStream): BackupSummary = withContext(Dispatchers.IO) {
        val data = db.withTransaction {
            BackupData(
                exportedAt = clock(),
                recipes = dao.recipes(),
                photos = dao.photos(),
                steps = dao.steps(),
                ingredients = dao.ingredients(),
                prepStates = dao.prepStates(),
                ingredientStates = dao.ingredientStates(),
                recipeIngredients = dao.recipeIngredients(),
                recipeIngredientStates = dao.recipeIngredientStates(),
            )
        }
        var photoCount = 0
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BACKUP_JSON))
            zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
            zip.closeEntry()
            data.photos.map { it.fileName }.distinct().forEach { name ->
                val file = File(photoDir, name)
                if (isSafeName(name) && file.isFile) {
                    zip.putNextEntry(ZipEntry(PHOTO_PREFIX + name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    photoCount++
                }
            }
        }
        BackupSummary(data.recipes.size, photoCount)
    }

    suspend fun restore(input: InputStream): BackupSummary = withContext(Dispatchers.IO) {
        val staging = File(photoDir.parentFile, "restore-staging").apply { deleteRecursively(); mkdirs() }
        try {
            val text = unpack(input, staging) ?: throw BackupException(NOT_A_BACKUP)
            val data = decode(text)
            val stagedPhotos = staging.list().orEmpty().toSet()
            val photos = data.photos.filter { it.fileName in stagedPhotos }

            db.withTransaction {
                dao.deleteRecipeIngredientStates()
                dao.deleteRecipeIngredients()
                dao.deleteIngredientStates()
                dao.deleteSteps()
                dao.deletePhotos()
                dao.deleteRecipes()
                dao.deleteIngredients()
                dao.deletePrepStates()

                dao.insertPrepStates(data.prepStates)
                dao.insertIngredients(data.ingredients)
                dao.insertIngredientStates(data.ingredientStates)
                dao.insertRecipes(data.recipes)
                dao.insertPhotos(photos)
                dao.insertSteps(data.steps)
                dao.insertRecipeIngredients(data.recipeIngredients)
                dao.insertRecipeIngredientStates(data.recipeIngredientStates)
                db.ingredientDao().deleteUnusedImported()
            }

            photoDir.mkdirs()
            photoDir.listFiles().orEmpty().forEach { it.delete() }
            staging.listFiles().orEmpty().forEach { file ->
                val target = File(photoDir, file.name)
                if (!file.renameTo(target)) file.copyTo(target, overwrite = true)
            }
            BackupSummary(data.recipes.size, photos.map { it.fileName }.distinct().size)
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Extracts photos into [staging] and returns backup.json's text, or null if there is none. */
    private fun unpack(input: InputStream, staging: File): String? {
        var text: String? = null
        try {
            ZipInputStream(input).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val name = entry.name
                    when {
                        entry.isDirectory -> Unit
                        name == BACKUP_JSON -> text = zip.readBytes().decodeToString()
                        name.startsWith(PHOTO_PREFIX) && isSafeName(name.removePrefix(PHOTO_PREFIX)) ->
                            File(staging, name.removePrefix(PHOTO_PREFIX)).outputStream().use { zip.copyTo(it) }
                        else -> Unit // anything else, including paths trying to leave the folder, is skipped
                    }
                }
            }
        } catch (e: ZipException) {
            throw BackupException(NOT_A_BACKUP)
        }
        return text
    }

    private fun decode(text: String): BackupData {
        val header = try {
            json.decodeFromString(BackupHeader.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupException(NOT_A_BACKUP)
        }
        if (header.app != BackupData.APP_ID) throw BackupException(NOT_A_BACKUP)
        if (header.formatVersion > BackupData.FORMAT_VERSION) {
            throw BackupException("This backup was made by a newer version of Cookbook. Update the app, then try again.")
        }
        return try {
            json.decodeFromString(BackupData.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupException("This backup file is damaged and can't be read.")
        }
    }

    private fun isSafeName(name: String) = name.matches(SAFE_NAME) && name != "." && name != ".."

    private companion object {
        const val BACKUP_JSON = "backup.json"
        const val PHOTO_PREFIX = "photos/"
        const val NOT_A_BACKUP = "This file isn't a Cookbook backup."
        val SAFE_NAME = Regex("[A-Za-z0-9._-]+")
    }
}
