package com.gbz.pocketscan.domain.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.util.Log
import com.gbz.pocketscan.data.repository.BitmapLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * @property failedPages 1-based numbers of pages that could not be rendered. They are NOT in the PDF,
 * and the UI reports them to the user instead of silently producing a misleading file.
 */
data class PdfResult(val file: File, val sizeBytes: Long, val pageCount: Int, val failedPages: List<Int>)

class PdfExporter {

    companion object {
        private const val TAG = "PdfExporter"
        fun formatSize(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /** Builds a PDF page by page (one decoded bitmap in memory at a time). */
    suspend fun export(
        pageFiles: List<File>,
        quality: PdfQuality,
        pageSize: PdfPageSize,
        output: File,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): PdfResult = withContext(Dispatchers.IO) {
        require(pageFiles.isNotEmpty()) { "No pages to export" }
        output.parentFile?.mkdirs()
        val tmp = File(output.parentFile, output.name + ".tmp")
        val failed = mutableListOf<Int>()
        val document = PdfDocument()
        var written = 0
        try {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            pageFiles.forEachIndexed { index, file ->
                coroutineContext.ensureActive()
                var bitmap: Bitmap? = null
                try {
                    bitmap = loadForPdf(file, quality)
                    val geo = PdfGeometry.compute(bitmap.width, bitmap.height, pageSize)
                    val page = document.startPage(PdfDocument.PageInfo.Builder(geo.pageWidth, geo.pageHeight, written + 1).create())
                    val r = geo.image
                    page.canvas.drawBitmap(bitmap, null, RectF(r.left, r.top, r.left + r.width, r.top + r.height), paint)
                    document.finishPage(page)
                    written++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed += index + 1
                    Log.w(TAG, "PDF page ${index + 1} failed", e)
                } finally {
                    bitmap?.recycle()
                }
                onProgress(index + 1, pageFiles.size)
            }
            if (written == 0) throw IOException("None of the pages could be rendered.")
            FileOutputStream(tmp).use { out ->
                document.writeTo(out)
                out.flush()
                out.fd.sync()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        } finally {
            document.close()
        }
        if (output.exists()) output.delete()
        if (!tmp.renameTo(output)) { tmp.delete(); throw IOException("Could not save the PDF.") }
        PdfResult(output, output.length(), written, failed)
    }

    /** Decodes at the preset's maximum dimension, then applies the preset's JPEG quality. */
    private fun loadForPdf(file: File, quality: PdfQuality): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) throw IOException("Unreadable page image")
        val dim = PdfGeometry.targetDimension(quality, bounds.outWidth, bounds.outHeight)
        val decoded = BitmapLoader.decodeFile(file, dim) ?: throw IOException("Unreadable page image")
        val bytes = ByteArrayOutputStream().use { out ->
            decoded.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, out)
            out.toByteArray()
        }
        decoded.recycle()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Compression failed")
    }
}
