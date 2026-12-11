package com.homecookbook.app.data.importer

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The owner's Gemini API key, kept in its own private file (`secrets.xml`), which the backup rules leave out
 * so the key never travels to Google's cloud backup or another phone.
 */
class ImportKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private val _key = MutableStateFlow(prefs.getString(KEY, null)?.trim()?.takeIf { it.isNotEmpty() })
    val key: StateFlow<String?> = _key.asStateFlow()

    /** Keeps [key] cleaned (see [clean]); a blank one clears the stored key. */
    fun save(key: String) {
        val clean = clean(key)
        if (clean.isEmpty()) return clear()
        prefs.edit { putString(KEY, clean) }
        _key.value = clean
    }

    fun clear() {
        prefs.edit { remove(KEY) }
        _key.value = null
    }

    companion object {
        private const val KEY = "gemini_key"

        /** Google keys are letters, digits, "-" and "_"; anything else (spaces, invisible characters) a paste brings is dropped. */
        fun clean(text: String): String = text.filter { it.code in 0x21..0x7E }
    }
}
