package com.homecookbook.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.collectAsState
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.data.importer.ImportFile
import com.homecookbook.app.data.importer.ImportKeyStore
import com.homecookbook.app.data.importer.ReadOutcome
import com.homecookbook.app.data.importer.RecipeReader
import com.homecookbook.app.ui.importer.AiImportScreen
import com.homecookbook.app.ui.importer.AiImportViewModel
import com.homecookbook.app.ui.settings.SettingsScreen
import com.homecookbook.app.ui.settings.SettingsUiState
import com.homecookbook.app.ui.theme.CookbookTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class AiImportScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeReader(var answer: ImportFailure? = null) : RecipeReader {
        var checked: String? = null
        override suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome =
            ReadOutcome.Failed(ImportFailure.OTHER)
        override suspend fun checkKey(key: String): ImportFailure? { checked = key; return answer }
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var store: ImportKeyStore
    private val reader = FakeReader()

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context.getSharedPreferences("secrets", Context.MODE_PRIVATE).edit().clear().commit()
        store = ImportKeyStore(context)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun show(dark: Boolean = false, change: Boolean = false): AiImportViewModel {
        val vm = AiImportViewModel(store, startEditing = change) { reader }
        compose.setContent {
            CookbookTheme(darkTheme = dark) {
                val state by vm.state.collectAsState()
                AiImportScreen(state, {}, vm::onDraft, vm::save, vm::change, vm::remove, {})
            }
        }
        return vm
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `empty state shows all the copy`() {
        show()
        listOf(
            "AI import",
            "The app sends the photo or PDF you pick to Google's Gemini, which reads the recipe. Nothing is sent until you pick a file.",
            "Get a free key",
            "1. Open aistudio.google.com and sign in with your Google account",
            "2. Tap \"Get API key\", then \"Create API key\"",
            "3. Copy the key and paste it here",
            "Don't add a card or billing: without it the key stays free.",
            "Your key",
            "Open Google AI Studio",
            "Save",
        ).forEach { compose.onNodeWithText(it, ignoreCase = true).assertExists() }
        shot("ai-import-empty")
    }

    @Test fun `Back and the title are on one line`() {
        show()
        compose.waitForIdle()
        val back = compose.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val text = compose.onNodeWithText("AI import").getUnclippedBoundsInRoot()
        val middle = (text.top + text.bottom) / 2
        assertTrue(middle > back.top && middle < back.bottom)
        assertTrue(text.left >= back.right)
    }

    @Test fun `the key is masked until Show is tapped`() {
        show()
        val field = compose.onNodeWithContentDescription("Your key")
        field.performTextInput("AIza123")
        // Compose keeps the raw text in the semantics tree even when masked, so check the Password flag instead.
        field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        compose.onNodeWithText("Show").performClick()
        compose.onNodeWithText("Hide").assertExists()
    }

    @Test fun `a refused key shows the refusal and is not stored`() {
        reader.answer = ImportFailure.KEY_REFUSED
        show()
        compose.onNodeWithContentDescription("Your key").performTextInput("AIzaBad")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Google didn't accept this key. Check it was copied fully.").assertExists()
        assertNull(store.key.value)
    }

    @Test fun `no internet shows its own message`() {
        reader.answer = ImportFailure.NO_INTERNET
        show()
        compose.onNodeWithContentDescription("Your key").performTextInput("AIza123")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText(ImportFailure.NO_INTERNET.message).assertExists()
        assertNull(store.key.value)
    }

    @Test fun `an accepted key is trimmed, stored and shown as saved`() {
        show(dark = true)
        compose.onNodeWithContentDescription("Your key").performTextInput("  AIza123 ")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Key saved").assertExists()
        compose.onNodeWithText("Change").assertExists()
        compose.onNodeWithText("Remove").assertExists()
        assertEquals("AIza123", reader.checked)
        assertEquals("AIza123", store.key.value)
        compose.onAllNodesWithTextCount("AIza123", 0)
        shot("ai-import-saved-dark")
    }

    @Test fun `Change goes back to an empty field`() {
        store.save("AIza123")
        show()
        compose.onNodeWithText("Key saved").assertExists()
        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("Your key").assertExists()
        compose.onNodeWithText("Save").assertExists()
    }

    @Test fun `opened from Settings Change the page is ready for a new key`() {
        store.save("AIza123")
        show(change = true)
        compose.onNodeWithText("Your key").assertExists()
        compose.onNodeWithText("Save").assertExists()
        compose.onNodeWithText("Key saved").assertDoesNotExist()
        assertEquals("AIza123", store.key.value)
    }

    @Test fun `a failure that is not about the key says it could not check`() {
        reader.answer = ImportFailure.OTHER
        show()
        compose.onNodeWithContentDescription("Your key").performTextInput("AIza123")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Couldn't check the key. Try again.").assertExists()
        assertNull(store.key.value)
    }

    @Test fun `invisible characters in a pasted key are dropped before checking and saving`() {
        show()
        compose.onNodeWithContentDescription("Your key").performTextInput("AIza​12-3_ x")
        compose.onNodeWithText("Save").performClick()
        assertEquals("AIza12-3_x", reader.checked)
        assertEquals("AIza12-3_x", store.key.value)
    }

    @Test fun `Remove on the page returns to the empty state`() {
        store.save("AIza123")
        show()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Get a free key", ignoreCase = true).assertExists()
        assertNull(store.key.value)
    }

    @Test fun `settings shows no key, then removing a saved key shows No key yet`() {
        store.save("AIza123")
        compose.setContent {
            CookbookTheme(darkTheme = true) {
                val saved by store.key.map { it != null }.collectAsState(store.key.value != null)
                SettingsScreen(
                    state = SettingsUiState(aiKeySaved = saved),
                    onBack = {}, onLayout = {}, onTheme = {}, onAccent = {}, onBackUp = {}, onRestore = {}, onMessageShown = {},
                    onRemoveAiKey = store::clear,
                )
            }
        }
        compose.onNodeWithText("Reads recipes from photos and PDFs with Google Gemini.").assertExists()
        compose.onNodeWithText("Key saved").assertExists()
        compose.onNodeWithText("Change").assertExists()
        shot("settings-ai-import")
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("No key yet").assertExists()
        compose.onNodeWithText("Set up").assertExists()
        assertNull(store.key.value)
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextCount(text: String, count: Int) {
        val n = onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size
        assertEquals("nodes with \"$text\"", count, n)
    }
}
