package com.homecookbook.app.data.importer

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers, per import, the recipe it saved (`import_results.xml`), so that if Android ends the app after the
 * save but before the owner moves on, the restored page shows that recipe instead of importing again.
 * Entries are short-lived; the file is left out of backups.
 */
class ImportResultStore(context: Context) {
    private val prefs = context.getSharedPreferences("import_results", Context.MODE_PRIVATE)

    fun put(importId: String, result: ImportResult.Saved) {
        prefs.edit { putString(importId, "${result.recipeId}\n${result.message}") }
    }

    fun get(importId: String): ImportResult.Saved? {
        val text = prefs.getString(importId, null) ?: return null
        val id = text.substringBefore('\n').toLongOrNull() ?: return null
        return ImportResult.Saved(id, text.substringAfter('\n', ""))
    }

    fun remove(importId: String) {
        prefs.edit { remove(importId) }
    }
}
