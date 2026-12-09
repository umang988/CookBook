package com.homecookbook.app.data

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.domain.Accent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `layout starts as a list`() {
        assertEquals(RecipeLayout.LIST, SettingsStore(context).recipeLayout.value)
    }

    @Test fun `chosen layout is kept for next launch`() {
        val store = SettingsStore(context)
        store.setRecipeLayout(RecipeLayout.GRID)
        assertEquals(RecipeLayout.GRID, store.recipeLayout.value)
        assertEquals(RecipeLayout.GRID, SettingsStore(context).recipeLayout.value)
    }

    @Test fun `theme starts as auto, following the phone`() {
        assertEquals(ThemeChoice.AUTO, SettingsStore(context).theme.value)
    }

    @Test fun `chosen theme is kept for next launch`() {
        val store = SettingsStore(context)
        store.setTheme(ThemeChoice.DARK)
        assertEquals(ThemeChoice.DARK, store.theme.value)
        assertEquals(ThemeChoice.DARK, SettingsStore(context).theme.value)
    }

    @Test fun `an unknown stored theme falls back to auto`() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit { putString("theme", "SEPIA") }
        assertEquals(ThemeChoice.AUTO, SettingsStore(context).theme.value)
    }

    @Test fun `auto follows the phone, light and dark ignore it`() {
        assertTrue(ThemeChoice.AUTO.isDark(phoneIsDark = true))
        assertFalse(ThemeChoice.AUTO.isDark(phoneIsDark = false))
        assertFalse(ThemeChoice.LIGHT.isDark(phoneIsDark = true))
        assertTrue(ThemeChoice.DARK.isDark(phoneIsDark = false))
    }

    @Test fun `colour starts as green`() {
        assertEquals(Accent.GREEN, SettingsStore(context).accent.value)
    }

    @Test fun `chosen colour is kept for next launch`() {
        val store = SettingsStore(context)
        store.setAccent(Accent.PLUM)
        assertEquals(Accent.PLUM, store.accent.value)
        assertEquals(Accent.PLUM, SettingsStore(context).accent.value)
    }

    @Test fun `an unknown stored colour falls back to green`() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit { putString("accent", "ORANGE") }
        assertEquals(Accent.GREEN, SettingsStore(context).accent.value)
    }

    @Test fun `an unknown stored value falls back to list`() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit { putString("recipe_layout", "TABLE") }
        assertEquals(RecipeLayout.LIST, SettingsStore(context).recipeLayout.value)
    }
}
