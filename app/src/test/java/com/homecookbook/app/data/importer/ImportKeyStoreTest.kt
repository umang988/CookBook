package com.homecookbook.app.data.importer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class ImportKeyStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `key is trimmed and kept`() {
        ImportKeyStore(context).save("  AIza123 \n")
        val again = ImportKeyStore(context)
        assertEquals("AIza123", again.key.value)
    }

    @Test fun `characters outside printable ASCII are dropped`() {
        ImportKeyStore(context).save("AIza​1-2_ x yé	")
        assertEquals("AIza1-2_xy", ImportKeyStore(context).key.value)
        assertEquals("AIza1-2_xy", ImportKeyStore.clean(" AIza1-2_xy "))
    }

    @Test fun `blank clears`() {
        val store = ImportKeyStore(context)
        store.save("AIza123")
        store.save("   ")
        assertNull(store.key.value)
        assertNull(ImportKeyStore(context).key.value)
    }

    @Test fun `clear forgets the key`() {
        val store = ImportKeyStore(context)
        store.save("AIza123")
        store.clear()
        assertNull(ImportKeyStore(context).key.value)
    }

    @Test fun `key file is left out of backups`() {
        // Gradle runs unit tests from the app module directory.
        val xml = File("src/main/res/xml")
        for (name in listOf("data_extraction_rules.xml", "backup_rules.xml")) {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(xml, name))
            val excludes = doc.getElementsByTagName("exclude")
            val sections = if (name == "backup_rules.xml") listOf(doc.documentElement)
            else listOf("cloud-backup", "device-transfer").map { doc.getElementsByTagName(it).item(0) }
            for (section in sections) {
                for (file in listOf("secrets.xml", "import_results.xml")) {
                    val found = (0 until excludes.length).map { excludes.item(it) }.any {
                        it.parentNode == section && it.attributes.getNamedItem("domain").nodeValue == "sharedpref" &&
                            it.attributes.getNamedItem("path").nodeValue == file
                    }
                    assertTrue("$name: ${section.nodeName} should exclude $file", found)
                }
            }
        }
    }
}
