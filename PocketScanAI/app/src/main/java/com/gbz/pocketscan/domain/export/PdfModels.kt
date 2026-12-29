package com.gbz.pocketscan.domain.export

import kotlin.math.max
import kotlin.math.min

/** Quality presets from the product specification. */
enum class PdfQuality(val label: String, val jpegQuality: Int, val maxDimension: Int) {
    HIGH("High", 92, 2400),
    BALANCED("Balanced", 78, 1800),
    COMPACT("Compact", 55, 1280)
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    FIT_TO_IMAGE("Fit to image", 0, 0)
}

data class PdfRect(val left: Float, val top: Float, val width: Float, val height: Float)
data class PdfPageGeometry(val pageWidth: Int, val pageHeight: Int, val image: PdfRect)

/** Pure geometry helpers, covered by unit tests. */
object PdfGeometry {

    /** Points used for "Fit to image" pages: the image's longest edge is mapped to at most 842 pt. */
    private const val FIT_LONG_EDGE_PT = 842

    fun compute(imageWidth: Int, imageHeight: Int, size: PdfPageSize): PdfPageGeometry {
        require(imageWidth > 0 && imageHeight > 0) { "Image dimensions must be positive" }
        if (size == PdfPageSize.FIT_TO_IMAGE) {
            val scale = FIT_LONG_EDGE_PT.toFloat() / max(imageWidth, imageHeight)
            val w = max(1, (imageWidth * scale).toInt())
            val h = max(1, (imageHeight * scale).toInt())
            return PdfPageGeometry(w, h, PdfRect(0f, 0f, w.toFloat(), h.toFloat()))
        }
        val landscape = imageWidth > imageHeight
        val pageW = if (landscape) size.heightPt else size.widthPt
        val pageH = if (landscape) size.widthPt else size.heightPt
        val scale = min(pageW.toFloat() / imageWidth, pageH.toFloat() / imageHeight)
        val w = imageWidth * scale
        val h = imageHeight * scale
        return PdfPageGeometry(pageW, pageH, PdfRect((pageW - w) / 2f, (pageH - h) / 2f, w, h))
    }

    /** Dimension limit actually applied when decoding a page for the given preset. */
    fun targetDimension(quality: PdfQuality, imageWidth: Int, imageHeight: Int): Int =
        min(quality.maxDimension, max(imageWidth, imageHeight))
}
