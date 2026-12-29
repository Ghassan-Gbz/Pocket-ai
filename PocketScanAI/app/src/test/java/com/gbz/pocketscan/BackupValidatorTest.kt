package com.gbz.pocketscan

import com.gbz.pocketscan.data.repository.BackupException
import com.gbz.pocketscan.data.repository.BackupValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupValidatorTest {
    private val validManifest = """
        {"app":"PocketScan AI","formatVersion":1,"folders":[{"id":1,"name":"Receipts","isDefault":true}],
         "documents":[{"id":7,"title":"Lunch","folderId":1,"createdAt":1,"updatedAt":2,"isLocked":false,"notes":"n",
         "pages":[{"file":"p_abc123.jpg","ocrText":"Total 42"}]}]}
    """.trimIndent()

    @Test fun acceptsExpectedEntryNames() {
        assertEquals(7L to "p_abc123.jpg", BackupValidator.parseImageEntry("pages/7/p_abc123.jpg"))
        assertTrue(BackupValidator.isManifest("manifest.json"))
    }

    @Test fun rejectsPathTraversalAndUnexpectedEntries() {
        listOf(
            "../evil.jpg", "pages/../../evil.jpg", "pages/7/../x.jpg", "/etc/passwd", "pages/7/sub/x.jpg",
            "pages/7/x.exe", "pages/abc/x.jpg", "other.txt", "pages/7/.hidden.jpg", "pages\\7\\x.jpg"
        ).forEach { assertNull("should reject $it", BackupValidator.parseImageEntry(it)) }
    }

    @Test fun parsesValidManifest() {
        val m = BackupValidator.parseManifest(validManifest)
        assertEquals(1, m.folders.size)
        assertEquals("Lunch", m.documents[0].title)
        assertEquals("Total 42", m.documents[0].pages[0].ocrText)
        assertNotNull(m.documents[0].folderId)
    }

    private fun assertRejected(json: String) {
        try { BackupValidator.parseManifest(json); fail("manifest should be rejected") } catch (_: BackupException) { }
    }

    @Test fun rejectsForeignOrDamagedManifests() {
        assertRejected("not json")
        assertRejected("""{"app":"Other","formatVersion":1,"documents":[]}""")
        assertRejected("""{"app":"PocketScan AI","formatVersion":99,"documents":[]}""")
        assertRejected("""{"app":"PocketScan AI","formatVersion":1}""")
    }

    @Test fun rejectsUnsafePageFileNames() {
        assertRejected(validManifest.replace("p_abc123.jpg", "../../x.jpg"))
        assertRejected(validManifest.replace("p_abc123.jpg", "x.png"))
    }

    @Test fun rejectsDocumentWithoutPages() {
        assertRejected(validManifest.replace(Regex("\"pages\":\\[.*\\]\\}\\]"), "\"pages\":[]}]"))
    }
}
