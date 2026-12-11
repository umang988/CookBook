package com.homecookbook.app.data.importer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportFileLoaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val loader = ImportFileLoader(ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver)

    private fun load(file: File): ImportFile = runBlocking { loader.load(Uri.fromFile(file)) }

    private fun failureOf(file: File): ImportFailure {
        try {
            load(file)
        } catch (e: ImportException) {
            return e.failure
        }
        fail("expected an ImportException")
        error("unreachable")
    }

    @Test fun `photo is shrunk and turned upright`() {
        val photo = temp.newFile("photo.jpg")
        val bitmap = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        ExifInterface(photo.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val result = load(photo)

        assertEquals("image/jpeg", result.mimeType)
        val decoded = BitmapFactory.decodeByteArray(result.bytes, 0, result.bytes.size)
        assertEquals(2304, decoded.width)
        assertEquals(3072, decoded.height)
    }

    @Test fun `pdf is sent as it is`() {
        val bytes = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".toByteArray()
        val pdf = temp.newFile("recipe.pdf").apply { writeBytes(bytes) }

        val result = load(pdf)

        assertEquals("application/pdf", result.mimeType)
        assertArrayEquals(bytes, result.bytes)
    }

    @Test fun `too big and unreadable files fail`() {
        val big = temp.newFile("big.pdf").apply {
            outputStream().use { out ->
                out.write("%PDF-1.4\n".toByteArray())
                out.write(ByteArray(15 * 1024 * 1024))
            }
        }
        assertEquals(ImportFailure.TOO_BIG, failureOf(big))

        val noise = temp.newFile("noise.bin").apply { writeBytes(ByteArray(2000) { (it * 31 % 251).toByte() }) }
        assertEquals(ImportFailure.UNREADABLE_FILE, failureOf(noise))

        assertEquals(ImportFailure.UNREADABLE_FILE, failureOf(File(temp.root, "missing.jpg")))
    }
}
