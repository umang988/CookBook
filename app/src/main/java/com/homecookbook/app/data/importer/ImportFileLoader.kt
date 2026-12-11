package com.homecookbook.app.data.importer

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.homecookbook.app.data.decodeUpright
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImportException(val failure: ImportFailure) : Exception(failure.message)

/** Turns a picked file into something to send: a PDF as it is, or a picture shrunk and turned upright. */
class ImportFileLoader(private val resolver: ContentResolver) {

    suspend fun load(uri: Uri): ImportFile = withContext(Dispatchers.IO) {
        val head = try {
            resolver.openInputStream(uri)?.use { it.readUpTo(PDF_MAGIC.size) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } ?: throw ImportException(ImportFailure.UNREADABLE_FILE)

        if (head.contentEquals(PDF_MAGIC)) {
            ImportFile("application/pdf", checkedSize(readCapped(uri)))
        } else {
            val bitmap = try {
                decodeUpright(resolver, uri, MAX_SIDE)
            } catch (e: Exception) {
                throw ImportException(ImportFailure.UNREADABLE_FILE)
            }
            val out = ByteArrayOutputStream()
            try {
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            } finally {
                bitmap.recycle()
            }
            ImportFile("image/jpeg", checkedSize(out.toByteArray()))
        }
    }

    /** Reads at most the limit plus one byte, enough to tell whether the file is too big. */
    private fun readCapped(uri: Uri): ByteArray {
        val stream = try {
            resolver.openInputStream(uri)
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } ?: throw ImportException(ImportFailure.UNREADABLE_FILE)
        return try {
            stream.use { it.readUpTo(MAX_BYTES + 1) }
        } catch (e: IOException) {
            throw ImportException(ImportFailure.UNREADABLE_FILE)
        }
    }

    private fun checkedSize(bytes: ByteArray): ByteArray {
        if (bytes.size > MAX_BYTES) throw ImportException(ImportFailure.TOO_BIG)
        return bytes
    }

    private companion object {
        const val MAX_SIDE = 3072
        const val JPEG_QUALITY = 85
        const val MAX_BYTES = 14 * 1024 * 1024
        val PDF_MAGIC = "%PDF".toByteArray(Charsets.US_ASCII)
    }
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs API 33). */
private fun InputStream.readUpTo(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
