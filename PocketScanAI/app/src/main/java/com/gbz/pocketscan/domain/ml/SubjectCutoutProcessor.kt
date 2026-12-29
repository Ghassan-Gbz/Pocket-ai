package com.gbz.pocketscan.domain.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await

class CutoutUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Background removal through ML Kit Subject Segmentation. The model lives in Google Play services and may need
 * to be downloaded on first use, so availability is always checked first. When segmentation fails
 * an exception is thrown: an artificial cutout is never produced.
 */
class SubjectCutoutProcessor(private val context: Context) {

    private val segmenter by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        )
    }

    suspend fun isModuleAvailable(): Boolean = try {
        ModuleInstall.getClient(context).areModulesAvailable(segmenter).await().areModulesAvailable()
    } catch (e: Exception) {
        throw CutoutUnavailableException("Google Play services is required for background removal on this device.", e)
    }

    /** Requests the optional module and waits (up to [timeoutMs]) until it is usable. */
    suspend fun installModule(timeoutMs: Long = 180_000L): Boolean {
        try {
            val client = ModuleInstall.getClient(context)
            val response = client.installModules(ModuleInstallRequest.newBuilder().addApi(segmenter).build()).await()
            if (response.areModulesAlreadyInstalled()) return true
            var waited = 0L
            while (waited < timeoutMs) {
                delay(2_000)
                waited += 2_000
                if (client.areModulesAvailable(segmenter).await().areModulesAvailable()) return true
            }
            return false
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            throw CutoutUnavailableException("The background-removal module could not be downloaded.", e)
        }
    }

    /** Returns the foreground subject on a transparent background. */
    suspend fun cutout(source: Bitmap): Bitmap {
        val result = segmenter.process(InputImage.fromBitmap(source, 0)).await()
        return result.foregroundBitmap
            ?: throw IllegalStateException("No subject was detected in this image.")
    }

    fun close() {
        segmenter.close()
    }

    companion object {
        /** Composites [foreground] over a solid colour, or returns a copy when [backgroundColor] is null. */
        fun composite(foreground: Bitmap, backgroundColor: Int?): Bitmap {
            val out = Bitmap.createBitmap(foreground.width, foreground.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(backgroundColor ?: Color.TRANSPARENT)
            canvas.drawBitmap(foreground, 0f, 0f, null)
            return out
        }
    }
}
