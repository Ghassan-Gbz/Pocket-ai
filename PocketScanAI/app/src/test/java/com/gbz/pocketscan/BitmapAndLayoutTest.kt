package com.gbz.pocketscan

import com.gbz.pocketscan.data.repository.BitmapLoader
import com.gbz.pocketscan.domain.export.IdCardMerger
import com.gbz.pocketscan.domain.export.IdCardOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BitmapAndLayoutTest {
    @Test fun sampleSizeIsPowerOfTwoAndKeepsEnoughResolution() {
        assertEquals(1, BitmapLoader.calculateInSampleSize(1000, 800, 1200))
        assertEquals(2, BitmapLoader.calculateInSampleSize(4000, 3000, 2000))
        assertEquals(4, BitmapLoader.calculateInSampleSize(8000, 6000, 2000))
        assertEquals(1, BitmapLoader.calculateInSampleSize(0, 0, 100))
    }

    @Test fun scaleToFitOnlyShrinks() {
        assertEquals(1f, BitmapLoader.scaleToFit(800, 600, 1000), 0f)
        assertEquals(0.5f, BitmapLoader.scaleToFit(2000, 1000, 1000), 0.0001f)
    }

    @Test fun idCardLayoutPreservesProportionsAndStaysOnPage() {
        val layout = IdCardMerger.computeLayout(856, 540, 1000, 600, IdCardOptions())
        assertEquals(856f / 540f, layout.front.width / layout.front.height, 0.001f)
        assertEquals(1000f / 600f, layout.back.width / layout.back.height, 0.001f)
        assertTrue(layout.back.top >= layout.front.top + layout.front.height)
        assertTrue(layout.back.top + layout.back.height <= IdCardMerger.PAGE_HEIGHT_MM)
        assertEquals(layout.front.left, (IdCardMerger.PAGE_WIDTH_MM - layout.front.width) / 2f, 0.001f)
    }

    @Test fun tallCardsAreScaledDownToFit() {
        val layout = IdCardMerger.computeLayout(500, 1500, 500, 1500, IdCardOptions(cardWidthFraction = 0.9f, gapMm = 10f))
        assertTrue(layout.front.top >= IdCardMerger.MARGIN_MM - 0.01f)
        assertTrue(layout.back.top + layout.back.height <= IdCardMerger.PAGE_HEIGHT_MM - IdCardMerger.MARGIN_MM + 0.01f)
        assertEquals(500f / 1500f, layout.front.width / layout.front.height, 0.001f)
    }
}
