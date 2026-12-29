package com.gbz.pocketscan.domain.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    CRISP_BW("Crisp B&W"),
    MAGIC_COLOR("Magic Color"),
    HIGH_CONTRAST("High Contrast"),
    GRAYSCALE("Grayscale")
}

/**
 * All filters are colour matrices, so the viewer can preview them non-destructively with a Compose
 * ColorFilter and only bake them into the JPEG when the user taps "Apply".
 */
object ImageFilters {

    fun colorMatrix(filter: ScanFilter): ColorMatrix = when (filter) {
        ScanFilter.ORIGINAL -> ColorMatrix()
        ScanFilter.GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
        ScanFilter.HIGH_CONTRAST -> contrast(1.6f, 0f)
        ScanFilter.MAGIC_COLOR -> ColorMatrix().apply {
            setSaturation(1.25f)
            postConcat(contrast(1.25f, 10f))
        }
        ScanFilter.CRISP_BW -> {
            // luminance -> steep contrast curve centred on ~145/255: paper becomes white, ink black.
            val s = 3.2f
            val t = 128f - s * 145f
            ColorMatrix(
                floatArrayOf(
                    s * 0.299f, s * 0.587f, s * 0.114f, 0f, t,
                    s * 0.299f, s * 0.587f, s * 0.114f, 0f, t,
                    s * 0.299f, s * 0.587f, s * 0.114f, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    private fun contrast(scale: Float, brightness: Float): ColorMatrix {
        val t = 128f * (1f - scale) + brightness
        return ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, t,
                0f, scale, 0f, 0f, t,
                0f, 0f, scale, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    /** Returns a new bitmap with the filter applied. [source] is left untouched. */
    fun apply(source: Bitmap, filter: ScanFilter): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix(filter))
        }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
