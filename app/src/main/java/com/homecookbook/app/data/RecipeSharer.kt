package com.homecookbook.app.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Turns a recipe into a file another app can open; the recipe page uses it for Share. */
fun interface RecipeExporter {
    suspend fun export(recipe: Recipe): Uri
}

/**
 * Writes the recipe's PDF to `cache/share/` (only the latest one is kept) and returns a FileProvider
 * URI for it. [writePdf] and [uriFor] are the real PDF writer and FileProvider in the app.
 */
class RecipeSharer(
    private val context: Context,
    private val photos: PhotoStore,
    private val writePdf: (sheet: RecipeSheet, cover: File?, out: File) -> Int = RecipePdfWriter(context)::write,
    private val uriFor: (File) -> Uri = { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) },
) : RecipeExporter {

    override suspend fun export(recipe: Recipe): Uri = withContext(Dispatchers.IO) {
        val sheet = RecipeSheet.of(recipe)
        val dir = File(context.cacheDir, "share")
        dir.deleteRecursively()
        dir.mkdirs()
        val out = File(dir, sheet.fileName)
        writePdf(sheet, recipe.photos.firstOrNull()?.let(photos::file), out)
        uriFor(out)
    }

    companion object {
        /** Android's share menu for a PDF, with read access for whichever app is picked. */
        fun chooser(uri: Uri, title: String): Intent {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return Intent.createChooser(send, "Share recipe")
        }
    }
}
