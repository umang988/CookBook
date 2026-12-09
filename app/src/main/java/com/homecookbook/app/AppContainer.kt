package com.homecookbook.app

import android.content.Context
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.BackupManager
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.PdfOpener
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipePdfWriter
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.RecipeSharer
import com.homecookbook.app.data.RendererPdfPages
import com.homecookbook.app.data.SettingsStore
import com.homecookbook.app.domain.PhraseBook
import com.homecookbook.app.domain.SeedParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hand-wired app dependencies; one instance lives in [CookbookApp]. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database = AppDatabase.open(appContext)
    val recipes = RecipeRepository(database)
    val ingredients = IngredientRepository(database)
    val photos = PhotoStore(appContext)
    val settings = SettingsStore(appContext)
    val backup = BackupManager(database, photos.dir)
    val sharer = RecipeSharer(appContext, photos, RecipePdfWriter(appContext) { settings.accent.value }::write)
    val contentResolver = appContext.contentResolver!!
    val pdfOpener = PdfOpener { uri ->
        RendererPdfPages(requireNotNull(contentResolver.openFileDescriptor(uri, "r")) { "Can't open $uri" })
    }

    /** Adds any built-in ingredients this phone is missing (all of them on first launch). */
    fun seedIngredients() {
        appScope.launch { applyBuiltInIngredients() }
    }

    /** Adds the built-in ingredients the database lacks, e.g. after restoring a backup made by an older version. */
    suspend fun applyBuiltInIngredients() {
        val text = withContext(Dispatchers.IO) {
            appContext.assets.open("seed/ingredients.json").bufferedReader().use { it.readText() }
        }
        ingredients.applySeed(SeedParser.parse(text))
    }

    /** The built-in Method hints (assets/hints/phrases.txt). */
    suspend fun builtInPhrases(): List<String> = withContext(Dispatchers.IO) {
        PhraseBook.parse(appContext.assets.open("hints/phrases.txt").bufferedReader().use { it.readText() })
    }
}
