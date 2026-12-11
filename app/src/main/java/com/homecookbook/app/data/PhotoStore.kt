package com.homecookbook.app.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.homecookbook.app.domain.PhotoSizing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Recipe photos live in the app's private `photos/` folder as resized JPEGs. */
class PhotoStore(private val context: Context) {
    val dir: File = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    /** Copies a picked or captured photo into the folder, resized and upright. Returns its file name. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val upright = decodeUpright(context.contentResolver, uri, MAX_SIDE)

        val name = "${UUID.randomUUID()}.jpg"
        file(name).outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        upright.recycle()
        name
    }

    fun delete(names: Collection<String>) = names.forEach { file(it).delete() }

    /** A temporary place for the camera app to write into. */
    fun newCameraUri(): Uri {
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        folder.listFiles().orEmpty().forEach { it.delete() }
        val file = File(folder, "capture-${UUID.randomUUID()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private companion object {
        const val MAX_SIDE = 2000
        const val JPEG_QUALITY = 85
    }
}

/** Decodes a picture no longer than [maxSide] on its long side, turned upright by its EXIF orientation. */
internal fun decodeUpright(resolver: ContentResolver, uri: Uri, maxSide: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }

    val options = BitmapFactory.Options().apply {
        inSampleSize = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
    }
    val decoded = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Could not read image")
    val rotation = resolver.openInputStream(uri).use { stream ->
        stream?.let { ExifInterface(it).rotationDegrees } ?: 0
    }
    val target = PhotoSizing.fit(decoded.width, decoded.height, maxSide)
    val matrix = Matrix().apply {
        postScale(target.width.toFloat() / decoded.width, target.height.toFloat() / decoded.height)
        postRotate(rotation.toFloat())
    }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (upright !== decoded) decoded.recycle()
    return upright
}
