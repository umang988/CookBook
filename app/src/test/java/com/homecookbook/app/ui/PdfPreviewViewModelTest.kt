package com.homecookbook.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.PdfOpener
import com.homecookbook.app.data.PdfPages
import com.homecookbook.app.data.RecipeExporter
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.ui.pdf.PdfPreviewUiState
import com.homecookbook.app.ui.pdf.PdfPreviewViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PdfPreviewViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private var recipeId = 0L
    private val fakeUri = Uri.parse("content://com.homecookbook.app.fileprovider/share/Aloo%20jeera.pdf")
    private val exports = AtomicInteger()
    private val a4 = 842 / 595f

    /** Stands in for PdfRenderer, which Robolectric can't run. */
    private class FakePages(override val pageCount: Int) : PdfPages {
        var closed = false
        override fun aspect(index: Int) = 842 / 595f
        override fun render(index: Int, widthPx: Int): Bitmap? =
            if (closed) null else Bitmap.createBitmap(widthPx, (widthPx * aspect(index)).toInt(), Bitmap.Config.ARGB_8888)
        override fun close() { closed = true }
    }

    private val pages = FakePages(2)
    private var opened: Uri? = null
    private val opener = PdfOpener { uri -> opened = uri; pages }
    private val exporter = RecipeExporter { exports.incrementAndGet(); fakeUri }

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        recipeId = recipes.save(Recipe(name = "Aloo jeera", steps = listOf("Boil")))
    }

    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private fun PdfPreviewViewModel.awaitState(predicate: (PdfPreviewUiState) -> Boolean): PdfPreviewUiState =
        runBlocking { withTimeout(5_000) { state.first(predicate) } }

    @Test fun `makes the PDF and lists its pages`() {
        val vm = PdfPreviewViewModel(recipeId, recipes, exporter, opener)
        val ready = vm.awaitState { !it.making }
        assertEquals("Aloo jeera", ready.title)
        assertEquals(listOf(a4, a4), ready.aspects)
        assertEquals(fakeUri, opened)
        assertFalse(ready.failed)
    }

    @Test fun `a failed export marks the preview failed`() {
        val vm = PdfPreviewViewModel(recipeId, recipes, { error("disk full") }, opener)
        val done = vm.awaitState { !it.making }
        assertTrue(done.failed)
        assertTrue(done.aspects.isEmpty())
    }

    @Test fun `an unknown recipe fails instead of spinning`() {
        val vm = PdfPreviewViewModel(999L, recipes, exporter, opener)
        val done = vm.awaitState { !it.making }
        assertTrue(done.failed)
        assertEquals(0, exports.get())
    }

    @Test fun `share hands over the file already made`() {
        val vm = PdfPreviewViewModel(recipeId, recipes, exporter, opener)
        vm.awaitState { !it.making }
        vm.share()
        vm.awaitState { it.shareUri == fakeUri }
        assertEquals(1, exports.get())
        vm.shareHandled()
        vm.awaitState { it.shareUri == null }
    }

    @Test fun `share before the PDF is ready does nothing`() {
        val gate = CompletableDeferred<Unit>()
        val vm = PdfPreviewViewModel(recipeId, recipes, { gate.await(); fakeUri }, opener)
        vm.awaitState { it.making }
        vm.share()
        gate.complete(Unit)
        val ready = vm.awaitState { !it.making }
        assertNull(ready.shareUri)
    }

    @Test fun `pages are drawn at the asked width`() {
        val vm = PdfPreviewViewModel(recipeId, recipes, exporter, opener)
        vm.awaitState { !it.making }
        val bitmap = runBlocking { vm.page(1, 300) }
        assertEquals(300, bitmap?.width)
    }

    @Test fun `a page that can't be drawn gives no picture instead of crashing`() {
        val broken = object : PdfPages by pages {
            override fun render(index: Int, widthPx: Int): Bitmap? = throw OutOfMemoryError("no room for the page")
        }
        val vm = PdfPreviewViewModel(recipeId, recipes, exporter) { broken }
        vm.awaitState { !it.making }
        assertNull(runBlocking { vm.page(0, 300) })
    }

    @Test fun `leaving the screen closes the PDF`() {
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { PdfPreviewViewModel(recipeId, recipes, exporter, opener) } }
        val vm = ViewModelProvider(store, factory)[PdfPreviewViewModel::class.java]
        vm.awaitState { !it.making }
        store.clear()
        assertTrue(pages.closed)
        assertNull(runBlocking { vm.page(0, 300) })
    }

    @Test fun `leaving while the PDF is still opening closes it once it opens`() {
        val opening = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val slowOpener = PdfOpener { opening.countDown(); release.await(); pages }
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { PdfPreviewViewModel(recipeId, recipes, exporter, slowOpener) } }
        ViewModelProvider(store, factory)[PdfPreviewViewModel::class.java]
        assertTrue(opening.await(5, java.util.concurrent.TimeUnit.SECONDS))
        store.clear()
        release.countDown()
        val deadline = System.currentTimeMillis() + 5_000
        while (!pages.closed && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertTrue("the PDF opened after the screen left was never closed", pages.closed)
    }
}
