package com.gbz.pocketscan

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gbz.pocketscan.data.local.AppDatabase
import com.gbz.pocketscan.data.local.DocumentDao
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.OcrStatus
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.data.repository.SearchQueryBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a device/emulator: `gradle connectedDebugAndroidTest`. Exercises real SQLite + the generated FTS4 table. */
@RunWith(AndroidJUnit4::class)
class DatabaseInstrumentedTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: DocumentDao

    @Before fun setUp() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.documentDao()
    }

    @After fun tearDown() = db.close()

    private fun page(name: String, text: String = "") = PageEntity(
        docId = 0, position = 0, fileName = "$name.jpg", thumbName = "t_$name.jpg",
        width = 10, height = 10, sizeBytes = 100, ocrText = text, ocrStatus = if (text.isEmpty()) OcrStatus.NONE else OcrStatus.DONE
    )

    private suspend fun newDoc(title: String, locked: Boolean = false, vararg pages: PageEntity): Long =
        dao.insertDocumentWithPages(DocumentEntity(title = title, createdAt = 1, updatedAt = 1, isLocked = locked), pages.toList())

    private suspend fun search(q: String) = dao.search(SearchQueryBuilder.build(q)!!).first().map { it.title }

    @Test fun createdDocumentIsSearchableByTitle() = runBlocking {
        newDoc("Electricity bill", false, page("a"))
        assertEquals(listOf("Electricity bill"), search("electr"))
    }

    @Test fun ocrTextBecomesSearchableAndEditsReindex() = runBlocking {
        val id = newDoc("Scan", false, page("a"))
        val pageId = dao.getPages(id).first().pageId
        dao.savePageText(id, pageId, "Total due 1,250 for Ghassan", OcrStatus.DONE)
        assertEquals(listOf("Scan"), search("ghassan"))
        dao.savePageText(id, pageId, "Something else entirely", OcrStatus.DONE)
        assertTrue(search("ghassan").isEmpty())
        assertEquals(listOf("Scan"), search("entirely"))
    }

    @Test fun cnicNumberIsFound() = runBlocking {
        newDoc("ID", false, page("a", "CNIC 35202-1234567-1"))
        assertEquals(listOf("ID"), search("35202-1234567-1"))
    }

    @Test fun renameUpdatesIndex() = runBlocking {
        val id = newDoc("Old name", false, page("a"))
        dao.updateTitle(id, "Brand new", 2)
        assertTrue(search("old").isEmpty())
        assertEquals(listOf("Brand new"), search("brand"))
    }

    @Test fun deletionRemovesIndexRowsAndPages() = runBlocking {
        val id = newDoc("Gone soon", false, page("a"))
        dao.deleteDocuments(listOf(id))
        assertTrue(search("gone").isEmpty())
        assertTrue(dao.getPages(id).isEmpty())
    }

    @Test fun lockedDocumentsNeverAppearInSearchOrNormalLists() = runBlocking {
        newDoc("Secret passport", true, page("a"))
        newDoc("Public passport copy", false, page("b"))
        assertEquals(listOf("Public passport copy"), search("passport"))
        assertEquals(1, dao.observeDocuments(null, false).first().size)
        assertEquals(listOf("Secret passport"), dao.observeDocuments(null, true).first().map { it.title })
    }

    @Test fun pageReorderingPersists() = runBlocking {
        val id = newDoc("Multi", false, page("a"), page("b"), page("c"))
        val ids = dao.getPages(id).map { it.pageId }
        dao.reorderPages(id, listOf(ids[2], ids[0], ids[1]), 5)
        assertEquals(listOf("c.jpg", "a.jpg", "b.jpg"), dao.getPages(id).map { it.fileName })
    }

    @Test fun deletingAPageCompactsPositionsAndStats() = runBlocking {
        val id = newDoc("Multi", false, page("a"), page("b"))
        dao.deletePageAndCompact(id, dao.getPages(id).first().pageId, 9)
        assertEquals(listOf(0), dao.getPages(id).map { it.position })
        assertEquals(1, dao.getDocument(id)!!.pageCount)
    }
}
