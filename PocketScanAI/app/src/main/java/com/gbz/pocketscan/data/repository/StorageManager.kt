package com.gbz.pocketscan.data.repository

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max

/** Result of persisting one page image (full size + thumbnail) in private storage. */
data class SavedPage(
    val fileName: String,
    val thumbName: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

data class StorageUsage(val documentBytes: Long, val thumbnailBytes: Long, val exportBytes: Long)

/** Pure + Android helpers for decoding images at a bounded size. */
object BitmapLoader {

    /** Largest power-of-two sample size that still leaves the longest edge >= [maxDim]. */
    fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0 || maxDim <= 0) return 1
        var sample = 1
        val longest = max(width, height)
        while (longest / (sample * 2) >= maxDim) sample *= 2
        return sample
    }

    /** Scale factor (<= 1) needed so the longest edge is at most [maxDim]. */
    fun scaleToFit(width: Int, height: Int, maxDim: Int): Float {
        val longest = max(width, height)
        return if (longest <= maxDim || longest == 0) 1f else maxDim.toFloat() / longest
    }

    fun decodeFile(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        return limitSize(decoded, maxDim)
    }

    @Throws(IOException::class)
    fun decodeUri(resolver: ContentResolver, uri: Uri, maxDim: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("Cannot open image")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a valid image")

        val orientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Image could not be decoded")
        val oriented = applyOrientation(decoded, orientation)
        return limitSize(oriented, maxDim)
    }

    fun exifMatrix(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { m.setRotate(180f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return null
        }
        return m
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = exifMatrix(orientation) ?: return bitmap
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun limitSize(bitmap: Bitmap, maxDim: Int): Bitmap {
        val scale = scaleToFit(bitmap.width, bitmap.height, maxDim)
        if (scale >= 1f) return bitmap
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}

/** Owns every file the app writes: documents, thumbnails and temporary exports. */
class StorageManager(private val context: Context) {

    private val documentsRoot: File get() = File(context.filesDir, "documents")
    val exportDir: File get() = File(context.cacheDir, "exports")

    companion object {
        const val FULL_MAX_DIM = 3000
        const val FULL_JPEG_QUALITY = 92
        const val THUMB_MAX_DIM = 400
        const val THUMB_JPEG_QUALITY = 80
    }

    fun docDir(docId: Long): File = File(documentsRoot, docId.toString()).also { it.mkdirs() }

    fun pageFile(docId: Long, fileName: String): File = File(File(documentsRoot, docId.toString()), safeName(fileName))

    private fun safeName(name: String): String = File(name).name

    suspend fun decodeUri(uri: Uri, maxDim: Int = FULL_MAX_DIM): Bitmap = withContext(Dispatchers.IO) {
        BitmapLoader.decodeUri(context.contentResolver, uri, maxDim)
    }

    suspend fun decodePage(docId: Long, fileName: String, maxDim: Int): Bitmap? = withContext(Dispatchers.IO) {
        BitmapLoader.decodeFile(pageFile(docId, fileName), maxDim)
    }

    /** Writes [bitmap] as a JPEG page plus a 400px thumbnail. The bitmap is NOT recycled. */
    suspend fun savePage(docId: Long, bitmap: Bitmap): SavedPage = withContext(Dispatchers.IO) {
        val dir = docDir(docId)
        val id = UUID.randomUUID().toString().replace("-", "")
        val fileName = "p_$id.jpg"
        val thumbName = "t_$id.jpg"
        val full = File(dir, fileName)
        val thumb = File(dir, thumbName)
        try {
            writeJpegAtomic(bitmap, full, FULL_JPEG_QUALITY)
            val scale = BitmapLoader.scaleToFit(bitmap.width, bitmap.height, THUMB_MAX_DIM)
            if (scale < 1f) {
                val small = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                try { writeJpegAtomic(small, thumb, THUMB_JPEG_QUALITY) } finally { if (small !== bitmap) small.recycle() }
            } else {
                writeJpegAtomic(bitmap, thumb, THUMB_JPEG_QUALITY)
            }
        } catch (e: IOException) {
            full.delete(); thumb.delete()
            throw e
        }
        SavedPage(fileName, thumbName, bitmap.width, bitmap.height, full.length())
    }

    suspend fun importUri(docId: Long, uri: Uri): SavedPage {
        val bitmap = decodeUri(uri)
        try {
            return savePage(docId, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /** Duplicates an existing page's files into another document (used when merging documents). */
    suspend fun copyPage(srcDocId: Long, fileName: String, thumbName: String, dstDocId: Long): SavedPage? =
        withContext(Dispatchers.IO) {
            val src = pageFile(srcDocId, fileName)
            if (!src.exists()) return@withContext null
            val id = UUID.randomUUID().toString().replace("-", "")
            val dir = docDir(dstDocId)
            val newFull = File(dir, "p_$id.jpg")
            val newThumb = File(dir, "t_$id.jpg")
            src.copyTo(newFull, overwrite = true)
            val srcThumb = pageFile(srcDocId, thumbName)
            if (srcThumb.exists()) srcThumb.copyTo(newThumb, overwrite = true)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(newFull.absolutePath, bounds)
            SavedPage("p_$id.jpg", "t_$id.jpg", bounds.outWidth, bounds.outHeight, newFull.length())
        }

    fun deletePageFiles(docId: Long, vararg names: String) {
        names.forEach { pageFile(docId, it).delete() }
    }

    fun deleteDocumentFiles(docId: Long) {
        File(documentsRoot, docId.toString()).deleteRecursively()
    }

    /** Removes directories (and stray files) that no longer have a database row. Returns the number removed. */
    suspend fun cleanupOrphans(validDocIds: Set<Long>, validFilesByDoc: Map<Long, Set<String>>): Int =
        withContext(Dispatchers.IO) {
            var removed = 0
            documentsRoot.listFiles()?.forEach { dir ->
                val id = dir.name.toLongOrNull()
                if (id == null || id !in validDocIds) {
                    dir.deleteRecursively(); removed++
                } else {
                    val valid = validFilesByDoc[id].orEmpty()
                    dir.listFiles()?.forEach { f ->
                        if (f.name !in valid) { f.delete(); removed++ }
                    }
                }
            }
            removed
        }

    suspend fun usage(): StorageUsage = withContext(Dispatchers.IO) {
        var docs = 0L
        var thumbs = 0L
        documentsRoot.walkTopDown().filter { it.isFile }.forEach {
            if (it.name.startsWith("t_")) thumbs += it.length() else docs += it.length()
        }
        val exports = exportDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        StorageUsage(docs, thumbs, exports)
    }

    suspend fun clearExports() = withContext(Dispatchers.IO) { exportDir.deleteRecursively(); Unit }

    /** Creates a fresh file in the export cache. The caller shares it through FileProvider. */
    fun newExportFile(baseName: String, extension: String): File {
        exportDir.mkdirs()
        val clean = baseName.replace(Regex("[^A-Za-z0-9 _.-]"), "_").trim().ifBlank { "PocketScan" }.take(60)
        return File(exportDir, "$clean.$extension")
    }

    fun freeBytes(): Long = context.filesDir.usableSpace

    private fun writeJpegAtomic(bitmap: Bitmap, target: File, quality: Int) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) throw IOException("Compression failed")
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("Could not finalize file")
        }
    }
}
