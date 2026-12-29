package com.gbz.pocketscan.domain.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import android.graphics.Bitmap
import com.gbz.pocketscan.domain.security.VaultSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/** Sharing, saving and printing of exported files. All shared files go through FileProvider with temporary grants. */
class ShareHelper(private val appContext: Context, private val session: VaultSession) {

    private val authority: String get() = "${appContext.packageName}.fileprovider"

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(appContext, authority, file)

    fun shareFile(context: Context, file: File, mime: String, chooserTitle: String = "Share") {
        shareFiles(context, listOf(file), mime, chooserTitle)
    }

    fun shareFiles(context: Context, files: List<File>, mime: String, chooserTitle: String = "Share") {
        require(files.isNotEmpty())
        val uris = files.map { uriFor(it) }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        intent.type = mime
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val clip = ClipData.newRawUri("exports", uris[0])
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        intent.clipData = clip
        launchChooser(context, intent, chooserTitle)
    }

    fun shareText(context: Context, text: String, title: String = "Share text") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        launchChooser(context, intent, title)
    }

    private fun launchChooser(context: Context, intent: Intent, title: String) {
        session.keepUnlockedForExternalAction()
        context.startActivity(Intent.createChooser(intent, title))
    }

    /**
     * Saves into the public Downloads or Pictures collection through MediaStore (API 29+, no permission needed).
     * Returns null on API 24-28 where the caller must use the Storage Access Framework instead.
     */
    suspend fun saveToMediaStore(file: File, displayName: String, mime: String, toDownloads: Boolean): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return withContext(Dispatchers.IO) {
            val resolver = appContext.contentResolver
            val collection = if (toDownloads) MediaStore.Downloads.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (toDownloads) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_PICTURES + "/PocketScan AI"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: throw IOException("Could not create the file")
            try {
                resolver.openOutputStream(uri)?.use { out -> FileInputStream(file).use { it.copyTo(out) } }
                    ?: throw IOException("Could not open the destination")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
    }

    suspend fun copyFileToUri(file: File, uri: Uri) = withContext(Dispatchers.IO) {
        appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            FileInputStream(file).use { it.copyTo(out) }
        } ?: throw IOException("Could not open the destination")
        Unit
    }

    fun printPdf(context: Context, file: File, jobName: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        session.keepUnlockedForExternalAction()
        manager.print(jobName, PdfPrintAdapter(file, jobName), PrintAttributes.Builder().build())
    }

    fun printBitmap(context: Context, bitmap: Bitmap, jobName: String) {
        session.keepUnlockedForExternalAction()
        PrintHelper(context).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap(jobName, bitmap)
    }

    private class PdfPrintAdapter(private val file: File, private val name: String) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?, newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled(); return
            }
            val info = PrintDocumentInfo.Builder(name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?, destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?, callback: WriteResultCallback
        ) {
            try {
                FileInputStream(file).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: IOException) {
                callback.onWriteFailed("The document could not be prepared for printing.")
            }
        }
    }
}
