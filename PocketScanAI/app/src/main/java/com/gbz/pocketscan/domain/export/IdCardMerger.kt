package com.gbz.pocketscan.domain.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min
import kotlin.math.roundToInt

data class IdCardOptions(
    /** Card width as a fraction of the A4 page width (0.3 .. 0.9). */
    val cardWidthFraction: Float = 0.6f,
    /** Vertical gap between the two cards, in millimetres. */
    val gapMm: Float = 12f,
    val showGuides: Boolean = true
)

data class MmRect(val left: Float, val top: Float, val width: Float, val height: Float)
data class IdCardLayout(val front: MmRect, val back: MmRect)

/** Places the front and back of an ID card on one A4 page without distorting either image. */
object IdCardMerger {
    const val PAGE_WIDTH_MM = 210f
    const val PAGE_HEIGHT_MM = 297f
    const val MARGIN_MM = 12f
    /** 200 dpi A4 export width. */
    const val EXPORT_WIDTH_PX = 1654

    fun computeLayout(frontW: Int, frontH: Int, backW: Int, backH: Int, options: IdCardOptions): IdCardLayout {
        require(frontW > 0 && frontH > 0 && backW > 0 && backH > 0)
        val maxWidth = PAGE_WIDTH_MM - 2 * MARGIN_MM
        var cardW = min(PAGE_WIDTH_MM * options.cardWidthFraction, maxWidth)
        var hFront = cardW * frontH / frontW
        var hBack = cardW * backH / backW
        val gap = options.gapMm.coerceAtLeast(0f)
        val availableH = PAGE_HEIGHT_MM - 2 * MARGIN_MM
        val total = hFront + hBack + gap
        if (total > availableH && availableH > gap) {
            val k = (availableH - gap) / (hFront + hBack)
            cardW *= k; hFront *= k; hBack *= k
        }
        val left = (PAGE_WIDTH_MM - cardW) / 2f
        val top = (PAGE_HEIGHT_MM - (hFront + hBack + gap)) / 2f
        return IdCardLayout(
            front = MmRect(left, top, cardW, hFront),
            back = MmRect(left, top + hFront + gap, cardW, hBack)
        )
    }

    /** Renders the whole A4 page at [widthPx] pixels wide. The same function produces preview and export. */
    fun render(front: Bitmap, back: Bitmap, options: IdCardOptions, widthPx: Int = EXPORT_WIDTH_PX): Bitmap {
        val pxPerMm = widthPx / PAGE_WIDTH_MM
        val heightPx = (PAGE_HEIGHT_MM * pxPerMm).roundToInt()
        val page = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(page)
        canvas.drawColor(Color.WHITE)
        val layout = computeLayout(front.width, front.height, back.width, back.height, options)
        val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(200, 205, 212)
            strokeWidth = (0.35f * pxPerMm).coerceAtLeast(1f)
        }
        fun draw(bitmap: Bitmap, r: MmRect) {
            val dst = RectF(r.left * pxPerMm, r.top * pxPerMm, (r.left + r.width) * pxPerMm, (r.top + r.height) * pxPerMm)
            canvas.drawBitmap(bitmap, null, dst, imagePaint)
            if (options.showGuides) canvas.drawRect(dst, guidePaint)
        }
        draw(front, layout.front)
        draw(back, layout.back)
        return page
    }
}
