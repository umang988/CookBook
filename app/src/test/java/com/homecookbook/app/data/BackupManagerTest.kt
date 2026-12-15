package com.homecookbook.app.data

import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    /** One phone: its database, photo folder and the pieces that use them. */
    private inner class Phone {
        val db = inMemoryDb()
        val photos: File = tmp.newFolder()
        val recipes = RecipeRepository(db) { 42L }
        val ingredients = IngredientRepository(db)
        val backup = BackupManager(db, photos) { 99L }
    }

    private lateinit var phone: Phone
    private lateinit var newPhone: Phone
    private val photoBytes = byteArrayOf(1, 2, 3, 4, 5)

    @Before fun setUp() { phone = Phone(); newPhone = Phone() }
    @After fun tearDown() { phone.db.close(); newPhone.db.close() }

    private suspend fun Phone.addAlooRecipe(name: String = "Aloo jeera"): Long {
        val potato = ingredients.addIngredient("Potato", listOf("aloo"))
        val boiled = PrepStateRef(ingredients.addState(potato, "boiled"), "boiled")
        File(photos, "aloo.jpg").writeBytes(photoBytes)
        return recipes.save(
            Recipe(
                name = name,
                photos = listOf("aloo.jpg"),
                ingredients = listOf(IngredientLine(potato, "Potato", listOf(boiled), Amount(2.0, MeasureUnit.PIECE))),
                steps = listOf("Boil."),
            ),
        )
    }

    private suspend fun Phone.exportBytes(): ByteArray = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()

    @Test fun `a backup restored on a new phone brings back recipes, ingredients and photos`() = runBlocking {
        val id = phone.addAlooRecipe()
        val summary = newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))

        assertEquals(BackupSummary(recipes = 1, photos = 1), summary)
        assertEquals(phone.recipes.observeRecipe(id).first(), newPhone.recipes.observeRecipe(id).first())
        assertEquals(phone.ingredients.observeOptions().first(), newPhone.ingredients.observeOptions().first())
        assertArrayEquals(photoBytes, File(newPhone.photos, "aloo.jpg").readBytes())
    }

    @Test fun `restoring replaces what was on the phone`() = runBlocking {
        phone.addAlooRecipe("From backup")
        newPhone.addAlooRecipe("Already here")
        File(newPhone.photos, "old.jpg").writeBytes(photoBytes)

        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))

        assertEquals(listOf("From backup"), newPhone.recipes.observeSummaries().first().map { it.name })
        assertFalse(File(newPhone.photos, "old.jpg").exists())
    }

    @Test fun `a file that is not a backup is refused and nothing changes`() = runBlocking {
        newPhone.addAlooRecipe("Keep me")
        val notBackup = zipOf("notes.txt" to "hello".toByteArray())
        try {
            newPhone.backup.restore(ByteArrayInputStream(notBackup))
            fail("expected BackupException")
        } catch (e: BackupException) {
            assertTrue(e.message!!, "isn't a Cookbook backup" in e.message!!)
        }
        assertEquals(listOf("Keep me"), newPhone.recipes.observeSummaries().first().map { it.name })
        assertTrue(File(newPhone.photos, "aloo.jpg").exists())
    }

    @Test fun `a backup from a newer version of the app is refused`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":999,"exportedAt":1}"""
        try {
            newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
            fail("expected BackupException")
        } catch (e: BackupException) {
            assertTrue(e.message!!, "newer version" in e.message!!)
        }
    }

    @Test fun `notes survive a backup round trip`() = runBlocking {
        val id = phone.recipes.save(Recipe(name = "Dal", notes = "Soak overnight"))
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals("Soak overnight", newPhone.recipes.observeRecipe(id).first()!!.notes)
    }

    @Test fun `a version 1 backup without notes still restores`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":1,"exportedAt":1,"recipes":[""" +
            """{"id":7,"name":"Old dal","description":"","servings":2,"weightQty":null,"weightUnit":null,"createdAt":1,"updatedAt":1}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        val restored = newPhone.recipes.observeRecipe(7).first()!!
        assertEquals("Old dal", restored.name)
        assertEquals("", restored.notes)
        assertEquals("", restored.videoUrl)
    }

    @Test fun `the video link survives a backup round trip`() = runBlocking {
        val id = phone.recipes.save(Recipe(name = "Chole", videoUrl = "https://youtu.be/abc123"))
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals("https://youtu.be/abc123", newPhone.recipes.observeRecipe(id).first()!!.videoUrl)
    }

    @Test fun `a version 2 backup without a video link still restores`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":2,"exportedAt":1,"recipes":[""" +
            """{"id":7,"name":"Dal","description":"","servings":2,"weightQty":null,"weightUnit":null,""" +
            """"createdAt":1,"updatedAt":1,"notes":"Soak overnight"}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        val restored = newPhone.recipes.observeRecipe(7).first()!!
        assertEquals("Soak overnight", restored.notes)
        assertEquals("", restored.videoUrl)
    }

    @Test fun `favourites survive a backup round trip`() = runBlocking {
        val id = phone.recipes.save(Recipe(name = "Rajma"))
        phone.recipes.toggleFavourite(id)
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertTrue(newPhone.recipes.observeRecipe(id).first()!!.favourite)
    }

    @Test fun `a version 3 backup without favourites still restores`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":3,"exportedAt":1,"recipes":[""" +
            """{"id":7,"name":"Dal","description":"","servings":2,"weightQty":null,"weightUnit":null,""" +
            """"createdAt":1,"updatedAt":1,"notes":"Soak overnight","videoUrl":"https://youtu.be/abc123"}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        val restored = newPhone.recipes.observeRecipe(7).first()!!
        assertEquals("https://youtu.be/abc123", restored.videoUrl)
        assertFalse(restored.favourite)
    }

    @Test fun `the recycle bin survives a backup round trip`() = runBlocking {
        val id = phone.addAlooRecipe()
        phone.recipes.moveToBin(id)
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals(emptyList<Any>(), newPhone.recipes.observeSummaries().first())
        assertEquals(listOf("Aloo jeera"), newPhone.recipes.observeBin().first().map { it.name })
        assertEquals(42L, newPhone.recipes.observeRecipe(id).first()!!.deletedAt)
        assertArrayEquals(photoBytes, File(newPhone.photos, "aloo.jpg").readBytes())
    }

    @Test fun `a version 4 backup restores with nothing in the bin`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":4,"exportedAt":1,"recipes":[""" +
            """{"id":7,"name":"Dal","description":"","servings":2,"weightQty":null,"weightUnit":null,""" +
            """"createdAt":1,"updatedAt":1,"notes":"","videoUrl":"","favourite":true}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals(listOf("Dal"), newPhone.recipes.observeSummaries().first().map { it.name })
        assertTrue(newPhone.recipes.observeRecipe(7).first()!!.favourite)
        assertEquals(emptyList<Any>(), newPhone.recipes.observeBin().first())
    }

    @Test fun `labels survive a backup`() = runBlocking {
        val id = phone.addAlooRecipe()
        val labels = com.homecookbook.app.domain.RecipeLabels(
            diet = com.homecookbook.app.domain.Diet.VEG,
            meals = listOf(com.homecookbook.app.domain.Meal.DINNER),
            courses = listOf(com.homecookbook.app.domain.Course.SIDE_DISH),
            mainIngredients = listOf("Vegetables", "Soya chunks"),
        )
        phone.recipes.save(phone.recipes.observeRecipe(id).first()!!.copy(labels = labels))
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals(labels, newPhone.recipes.observeRecipe(id).first()!!.labels)
    }

    @Test fun `a version 5 backup restores with no labels`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":5,"exportedAt":1,"recipes":[""" +
            """{"id":7,"name":"Dal","description":"","servings":2,"weightQty":null,"weightUnit":null,""" +
            """"createdAt":1,"updatedAt":1,"notes":"","videoUrl":"","favourite":false,"deletedAt":null}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals(com.homecookbook.app.domain.RecipeLabels(), newPhone.recipes.observeRecipe(7).first()!!.labels)
    }

    @Test fun `import marks survive a backup round trip`() = runBlocking {
        val kirsch = phone.ingredients.addIngredient("Kirsch")
        val unused = phone.ingredients.addIngredient("Unused")
        phone.recipes.save(Recipe(name = "Cake", ingredients = listOf(IngredientLine(kirsch, "Kirsch"))))
        phone.db.openHelper.writableDatabase.execSQL("UPDATE ingredients SET addedByImport = 1 WHERE id IN ($kirsch, $unused)")
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        val restored = newPhone.db.backupDao().ingredients()
        assertEquals(listOf("Kirsch"), restored.map { it.name })
        assertTrue(restored.single().addedByImport)
    }

    @Test fun `a version 6 backup restores with nothing marked`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":6,"exportedAt":1,"ingredients":[""" +
            """{"id":3,"name":"Kirsch","aliases":"","category":null,"builtInKey":null,"hidden":false}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals(listOf(false), newPhone.db.backupDao().ingredients().map { it.addedByImport })
    }

    @Test fun `parts survive a backup and restore`() = runBlocking {
        val maida = phone.ingredients.addIngredient("Maida")
        val id = phone.recipes.save(
            Recipe(name = "Pizza", ingredients = listOf(IngredientLine(maida, "Maida", part = "Dough"), IngredientLine(maida, "Maida"))),
        )
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals(listOf("Dough", ""), newPhone.recipes.observeRecipe(id).first()!!.ingredients.map { it.part })
    }

    @Test fun `a format 7 backup restores with no parts`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":7,"exportedAt":1,""" +
            """"ingredients":[{"id":3,"name":"Maida","aliases":"","category":null,"builtInKey":null,"hidden":false}],""" +
            """"recipes":[{"id":5,"name":"Pizza","description":"","servings":1,"weightQty":null,"weightUnit":null,"createdAt":1,"updatedAt":1}],""" +
            """"recipeIngredients":[{"id":9,"recipeId":5,"position":0,"ingredientId":3,"plannedQty":null,"plannedUnit":null,"actualQty":null,"actualUnit":null,"note":""}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals("", newPhone.recipes.observeRecipe(5).first()!!.ingredients.single().part)
    }

    @Test fun `optional survives a backup round trip`() = runBlocking {
        val maida = phone.ingredients.addIngredient("Maida")
        val id = phone.recipes.save(
            Recipe(name = "Pizza", ingredients = listOf(IngredientLine(maida, "Maida"), IngredientLine(maida, "Maida", optional = true))),
        )
        newPhone.backup.restore(ByteArrayInputStream(phone.exportBytes()))
        assertEquals(listOf(false, true), newPhone.recipes.observeRecipe(id).first()!!.ingredients.map { it.optional })
    }

    @Test fun `a version 8 backup restores with nothing optional`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":8,"exportedAt":1,""" +
            """"ingredients":[{"id":3,"name":"Maida","aliases":"","category":null,"builtInKey":null,"hidden":false}],""" +
            """"recipes":[{"id":5,"name":"Pizza","description":"","servings":1,"weightQty":null,"weightUnit":null,"createdAt":1,"updatedAt":1}],""" +
            """"recipeIngredients":[{"id":9,"recipeId":5,"position":0,"ingredientId":3,"plannedQty":null,"plannedUnit":null,"actualQty":null,"actualUnit":null,"note":"","part":"Dough"}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals(false, newPhone.recipes.observeRecipe(5).first()!!.ingredients.single().optional)
    }

    @Test fun `a version 7 backup restores with nothing optional`() = runBlocking {
        val json = """{"app":"cookbook","formatVersion":7,"exportedAt":1,""" +
            """"ingredients":[{"id":3,"name":"Maida","aliases":"","category":null,"builtInKey":null,"hidden":false}],""" +
            """"recipes":[{"id":5,"name":"Pizza","description":"","servings":1,"weightQty":null,"weightUnit":null,"createdAt":1,"updatedAt":1}],""" +
            """"recipeIngredients":[{"id":9,"recipeId":5,"position":0,"ingredientId":3,"plannedQty":null,"plannedUnit":null,"actualQty":null,"actualUnit":null,"note":""}]}"""
        newPhone.backup.restore(ByteArrayInputStream(zipOf("backup.json" to json.toByteArray())))
        assertEquals(false, newPhone.recipes.observeRecipe(5).first()!!.ingredients.single().optional)
    }

    @Test fun `photo entries that try to escape the photo folder are ignored`() = runBlocking {
        phone.addAlooRecipe()
        val good = phone.exportBytes()
        val evil = appendEntry(good, "photos/../../evil.jpg", photoBytes)
        newPhone.backup.restore(ByteArrayInputStream(evil))
        assertFalse(File(newPhone.photos.parentFile, "evil.jpg").exists())
        assertFalse(File(newPhone.photos.parentFile!!.parentFile, "evil.jpg").exists())
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
        }
        return out.toByteArray()
    }

    private fun appendEntry(zipBytes: ByteArray, name: String, bytes: ByteArray): ByteArray {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        java.util.zip.ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entries += it.name to zip.readBytes() }
        }
        return zipOf(*(entries + (name to bytes)).toTypedArray())
    }
}
