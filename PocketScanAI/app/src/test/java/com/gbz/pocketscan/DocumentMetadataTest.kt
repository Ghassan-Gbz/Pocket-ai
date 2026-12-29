package com.gbz.pocketscan

import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.OcrStatus
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.data.repository.ThemeMode
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentMetadataTest {
    @Test fun newDocumentsAreUnlockedAndUnfiled() {
        val doc = DocumentEntity(title = "t", createdAt = 1, updatedAt = 1)
        assertFalse(doc.isLocked); assertEquals(null, doc.folderId); assertEquals(0, doc.pageCount); assertEquals("", doc.ocrText)
    }

    @Test fun newPagesStartWithoutOcr() {
        val page = PageEntity(docId = 1, position = 0, fileName = "p.jpg", thumbName = "t.jpg", width = 1, height = 1, sizeBytes = 1)
        assertEquals(OcrStatus.NONE, page.ocrStatus)
    }

    @Test fun defaultSettingsMatchSpecification() {
        val s = AppSettings()
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertTrue(s.autoOcr)
        assertEquals(PdfQuality.BALANCED, s.pdfQuality)
        assertEquals(PdfPageSize.A4, s.pdfPageSize)
        assertFalse(s.hasPin)
    }
}
