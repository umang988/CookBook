package com.homecookbook.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.R
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSheet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * The real PDF drawing is covered by RecipePdfWriterTest; here a stand-in writes the file. FileProvider
 * itself can't run on a Windows JVM (it matches roots with "/"), so the URI comes from a stand-in too and
 * the provider's configuration is checked on its own; the real URI is checked on a phone.
 */
@RunWith(RobolectricTestRunner::class)
class RecipeSharerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val photos = PhotoStore(context)
    private class Written(val sheet: RecipeSheet, val cover: File?, val out: File)
    private val written = mutableListOf<Written>()
    private val sharer = RecipeSharer(
        context,
        photos,
        writePdf = { sheet, cover, out ->
            written += Written(sheet, cover, out)
            out.writeText("%PDF-stand-in")
            1
        },
        uriFor = Uri::fromFile,
    )

    private fun export(recipe: Recipe): Uri = runBlocking { sharer.export(recipe) }

    @Test fun `the PDF goes in the share folder under the recipe's name`() {
        val uri = export(Recipe(name = "Aloo jeera"))
        val made = written.single()
        assertEquals(File(context.cacheDir, "share/Aloo jeera.pdf"), made.out)
        assertEquals("Aloo jeera", made.sheet.title)
        assertNull(made.cover)
        assertEquals(Uri.fromFile(made.out), uri)
    }

    @Test fun `the share folder is one the FileProvider serves`() {
        val roots = mutableListOf<Pair<String, String?>>()
        context.resources.getXml(R.xml.file_paths).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG) roots += xml.name to xml.getAttributeValue(null, "path")
            }
        }
        assertTrue(roots.toString(), "cache-path" to "share/" in roots)
    }

    @Test fun `the first photo is the cover`() {
        export(Recipe(name = "Dal", photos = listOf("a.jpg", "b.jpg")))
        assertEquals(photos.file("a.jpg"), written.single().cover)
    }

    @Test fun `an earlier shared file is cleared`() {
        export(Recipe(name = "Dal"))
        export(Recipe(name = "Aloo jeera"))
        assertEquals(listOf("Aloo jeera.pdf"), File(context.cacheDir, "share").list()!!.toList())
    }

    @Test fun `the share menu gets a readable PDF`() {
        val uri = Uri.parse("content://${context.packageName}.fileprovider/share/Aloo%20jeera.pdf")
        val chooser = RecipeSharer.chooser(uri, "Aloo jeera")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Share recipe", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE))
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/pdf", send.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("Aloo jeera", send.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(uri, send.clipData!!.getItemAt(0).uri)
        assertNotEquals(0, send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
