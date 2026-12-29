package com.gbz.pocketscan

import com.gbz.pocketscan.domain.export.PdfGeometry
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfGeometryTest {
    @Test fun portraitImageOnA4KeepsAspectRatio() {
        val g = PdfGeometry.compute(1000, 2000, PdfPageSize.A4)
        assertEquals(595, g.pageWidth); assertEquals(842, g.pageHeight)
        assertEquals(0.5f, g.image.width / g.image.height, 0.001f)
        assertTrue(g.image.width <= 595f && g.image.height <= 842f + 0.01f)
    }

    @Test fun landscapeImageRotatesLetterPage() {
        val g = PdfGeometry.compute(3000, 1000, PdfPageSize.LETTER)
        assertEquals(792, g.pageWidth); assertEquals(612, g.pageHeight)
        assertEquals(3f, g.image.width / g.image.height, 0.001f)
    }

    @Test fun imageIsCentred() {
        val g = PdfGeometry.compute(1000, 1000, PdfPageSize.A4)
        assertEquals((595f - g.image.width) / 2f, g.image.left, 0.01f)
        assertEquals((842f - g.image.height) / 2f, g.image.top, 0.01f)
    }

    @Test fun fitToImageFillsThePage() {
        val g = PdfGeometry.compute(2000, 1000, PdfPageSize.FIT_TO_IMAGE)
        assertEquals(g.pageWidth.toFloat(), g.image.width, 0.001f)
        assertEquals(0f, g.image.left, 0f)
        assertEquals(842, g.pageWidth)
        assertEquals(421, g.pageHeight)
    }

    @Test fun presetsMatchSpecification() {
        assertEquals(92, PdfQuality.HIGH.jpegQuality); assertEquals(2400, PdfQuality.HIGH.maxDimension)
        assertEquals(78, PdfQuality.BALANCED.jpegQuality); assertEquals(1800, PdfQuality.BALANCED.maxDimension)
        assertEquals(55, PdfQuality.COMPACT.jpegQuality); assertEquals(1280, PdfQuality.COMPACT.maxDimension)
    }

    @Test fun targetDimensionNeverUpscales() {
        assertEquals(800, PdfGeometry.targetDimension(PdfQuality.HIGH, 600, 800))
        assertEquals(1280, PdfGeometry.targetDimension(PdfQuality.COMPACT, 4000, 3000))
    }
}
