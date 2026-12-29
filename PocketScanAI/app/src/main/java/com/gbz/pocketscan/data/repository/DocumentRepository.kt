package com.gbz.pocketscan.data.repository

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.gbz.pocketscan.data.local.AppDatabase
import com.gbz.pocketscan.data.local.DocumentDao
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.data.local.FolderCount
import com.gbz.pocketscan.data.local.FolderEntity
import com.gbz.pocketscan.data.local.OcrStatus
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.domain.export.ScanFilter
import com.gbz.pocketscan.domain.export.ImageFilters
import com.gbz.pocketscan.domain.ml.OcrProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface PageSource {
    data class FromUri(val uri: Uri) : PageSource
    data class FromBitmap(val bitmap: Bitmap) : PageSource
}

data class ImportResult(val docId: Long, val imported: Int, val failed: Int)

class DocumentRepository(
    private val db: AppDatabase,
    private val storage: StorageManager,
    private val ocr: OcrProcessor,
    private val prefs: PreferencesRepository,
    private val appScope: CoroutineScope
) {
    private val dao: DocumentDao = db.documentDao()
    private val ocrMutex = Mutex()

    companion object {
        private const val TAG = "DocumentRepository"
        const val OCR_MAX_DIM = 2400
        val DEFAULT_FOLDERS = listOf("Receipts", "Notes & Study", "IDs & CNIC", "Bills", "Personal")
        const val IDS_FOLDER = "IDs & CNIC"

        fun defaultTitle(): String =
            "Scan " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    }

    // ------------------------------------------------------------- start-up

    suspend fun initialize() {
        DEFAULT_FOLDERS.forEachIndexed { index, name ->
            dao.insertFolderIgnore(
                FolderEntity(name = name, isDefault = true, sortOrder = index, createdAt = System.currentTimeMillis())
            )
        }
        dao.resetStaleOcr()
        dao.deleteEmptyDocuments() // leftovers of an import interrupted by process death
        val ids = dao.getAllDocumentIds().toSet()
        val files = ids.associateWith { id -> dao.getPages(id).flatMap { listOf(it.fileName, it.thumbName) }.toSet() }
        storage.cleanupOrphans(ids, files)
    }

    // -------------------------------------------------------------- queries

    fun observeFolders(): Flow<List<FolderEntity>> = dao.observeFolders()
    fun observeFolderCounts(): Flow<List<FolderCount>> = dao.observeFolderCounts()
    fun observeUnlockedCount(): Flow<Int> = dao.observeUnlockedCount()
    fun observeDocuments(folderId: Long?, locked: Boolean): Flow<List<DocumentListItem>> =
        dao.observeDocuments(folderId, locked)

    fun search(input: String): Flow<List<DocumentListItem>> {
        val match = SearchQueryBuilder.build(input) ?: return flowOf(emptyList())
        return dao.search(match)
    }

    fun observeDocument(docId: Long): Flow<DocumentEntity?> = dao.observeDocument(docId)
    fun observePages(docId: Long): Flow<List<PageEntity>> = dao.observePages(docId)
    suspend fun getDocument(docId: Long): DocumentEntity? = dao.getDocument(docId)
    suspend fun getPages(docId: Long): List<PageEntity> = dao.getPages(docId)
    suspend fun getFolders(): List<FolderEntity> = dao.getFolders()
    suspend fun idsFolderId(): Long? = dao.getFolderByName(IDS_FOLDER)?.folderId

    // -------------------------------------------------------------- folders

    /** Returns an error message, or null on success. */
    suspend fun createFolder(name: String): String? {
        val existing = dao.getFolders().map { it.name }
        FolderRules.validate(name, existing)?.let { return it }
        val order = (dao.getFolders().maxOfOrNull { it.sortOrder } ?: 0) + 1
        dao.insertFolderIgnore(FolderEntity(name = name.trim(), sortOrder = order, createdAt = System.currentTimeMillis()))
        return null
    }

    suspend fun renameFolder(folderId: Long, name: String): String? {
        val folders = dao.getFolders()
        val current = folders.firstOrNull { it.folderId == folderId } ?: return "Folder not found"
        if (current.isDefault) return "Default folders cannot be renamed"
        FolderRules.validate(name, folders.map { it.name }, ignore = current.name)?.let { return it }
        dao.renameFolder(folderId, name.trim())
        return null
    }

    suspend fun deleteFolder(folderId: Long): String? {
        val current = dao.getFolders().firstOrNull { it.folderId == folderId } ?: return "Folder not found"
        if (current.isDefault) return "Default folders cannot be deleted"
        dao.deleteFolder(folderId) // documents are kept: their folder becomes "none" (shown under All)
        return null
    }

    // ------------------------------------------------------------ documents

    /**
     * Creates a document from images. Every source is copied into private storage immediately
     * so no temporary scanner / picker URI is needed afterwards. Page order follows [sources].
     */
    suspend fun createDocument(
        sources: List<PageSource>,
        title: String? = null,
        folderId: Long? = null,
        locked: Boolean = false
    ): ImportResult = withContext(Dispatchers.IO) {
        require(sources.isNotEmpty()) { "No pages to import" }
        val now = System.currentTimeMillis()
        val docId = dao.insertDocument(
            DocumentEntity(
                title = title?.trim()?.ifBlank { null } ?: defaultTitle(),
                folderId = folderId, createdAt = now, updatedAt = now, isLocked = locked
            )
        )
        val (pages, failed) = savePages(docId, sources)
        if (pages.isEmpty()) {
            dao.deleteDocuments(listOf(docId))
            storage.deleteDocumentFiles(docId)
            throw IllegalStateException("None of the selected images could be read.")
        }
        dao.appendPages(docId, pages, System.currentTimeMillis())
        if (prefs.settings.first().autoOcr) enqueueOcr(docId)
        ImportResult(docId, pages.size, failed)
    }

    suspend fun addPages(docId: Long, sources: List<PageSource>): ImportResult = withContext(Dispatchers.IO) {
        val (pages, failed) = savePages(docId, sources)
        if (pages.isEmpty()) throw IllegalStateException("None of the selected images could be read.")
        dao.appendPages(docId, pages, System.currentTimeMillis())
        if (prefs.settings.first().autoOcr) enqueueOcr(docId)
        ImportResult(docId, pages.size, failed)
    }

    private suspend fun savePages(docId: Long, sources: List<PageSource>): Pair<List<PageEntity>, Int> {
        val pages = mutableListOf<PageEntity>()
        var failed = 0
        for (source in sources) {
            try {
                val saved = when (source) {
                    is PageSource.FromUri -> storage.importUri(docId, source.uri)
                    is PageSource.FromBitmap -> storage.savePage(docId, source.bitmap)
                }
                pages += saved.toEntity(docId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
                Log.w(TAG, "Page import failed", e)
            }
        }
        return pages to failed
    }

    private fun SavedPage.toEntity(docId: Long, position: Int = 0, text: String = "", status: Int = OcrStatus.NONE) =
        PageEntity(
            docId = docId, position = position, fileName = fileName, thumbName = thumbName,
            width = width, height = height, sizeBytes = sizeBytes, ocrText = text, ocrStatus = status
        )

    suspend fun renameDocument(docId: Long, title: String) {
        val clean = title.trim()
        if (clean.isNotEmpty()) dao.updateTitle(docId, clean.take(120), System.currentTimeMillis())
    }

    suspend fun updateNotes(docId: Long, notes: String) = dao.updateNotes(docId, notes.take(2000), System.currentTimeMillis())

    suspend fun moveDocuments(ids: List<Long>, folderId: Long?) {
        if (ids.isNotEmpty()) dao.updateFolder(ids, folderId, System.currentTimeMillis())
    }

    suspend fun setLocked(ids: List<Long>, locked: Boolean) {
        if (ids.isNotEmpty()) dao.setLocked(ids, locked, System.currentTimeMillis())
    }

    suspend fun deleteDocuments(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        dao.deleteDocuments(ids) // pages cascade, FTS rows are removed by Room's triggers
        ids.forEach { storage.deleteDocumentFiles(it) }
    }

    /** Copies all pages of [ids] (in the given order) into a new document. */
    suspend fun mergeDocuments(ids: List<Long>, title: String?, folderId: Long?): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val newId = dao.insertDocument(
            DocumentEntity(title = title?.ifBlank { null } ?: "Merged " + defaultTitle().removePrefix("Scan "),
                folderId = folderId, createdAt = now, updatedAt = now)
        )
        val newPages = mutableListOf<PageEntity>()
        for (id in ids) {
            for (page in dao.getPages(id)) {
                val copy = storage.copyPage(id, page.fileName, page.thumbName, newId) ?: continue
                newPages += copy.toEntity(newId, text = page.ocrText, status = page.ocrStatus.takeIf { it == OcrStatus.DONE } ?: OcrStatus.NONE)
            }
        }
        if (newPages.isEmpty()) {
            dao.deleteDocuments(listOf(newId)); storage.deleteDocumentFiles(newId)
            throw IllegalStateException("The selected documents have no readable pages.")
        }
        dao.appendPages(newId, newPages, System.currentTimeMillis())
        newId
    }

    // ---------------------------------------------------------------- pages

    /** @return true when the last page was removed and the whole document was deleted. */
    suspend fun deletePage(docId: Long, pageId: Long): Boolean = withContext(Dispatchers.IO) {
        val page = dao.getPage(pageId) ?: return@withContext false
        dao.deletePageAndCompact(docId, pageId, System.currentTimeMillis())
        storage.deletePageFiles(docId, page.fileName, page.thumbName)
        if (dao.getPages(docId).isEmpty()) {
            dao.deleteDocuments(listOf(docId)); storage.deleteDocumentFiles(docId); true
        } else false
    }

    suspend fun reorderPages(docId: Long, orderedPageIds: List<Long>) =
        dao.reorderPages(docId, orderedPageIds, System.currentTimeMillis())

    suspend fun rotatePage(docId: Long, pageId: Long, degrees: Float) = rewritePage(docId, pageId) {
        BitmapLoader.rotate(it, degrees)
    }

    suspend fun applyFilter(docId: Long, pageId: Long, filter: ScanFilter) {
        if (filter == ScanFilter.ORIGINAL) return
        rewritePage(docId, pageId) { ImageFilters.apply(it, filter) }
    }

    /** Decodes the page, transforms it, writes new full-size + thumbnail files, swaps DB row, deletes old files. */
    private suspend fun rewritePage(docId: Long, pageId: Long, transform: (Bitmap) -> Bitmap) =
        withContext(Dispatchers.IO) {
            val page = dao.getPage(pageId) ?: throw IllegalStateException("Page not found")
            val source = storage.decodePage(docId, page.fileName, StorageManager.FULL_MAX_DIM)
                ?: throw IllegalStateException("The page image is missing or damaged.")
            val result = transform(source)
            try {
                val saved = storage.savePage(docId, result)
                dao.replacePageFiles(
                    docId, pageId, saved.fileName, saved.thumbName,
                    saved.width, saved.height, saved.sizeBytes, System.currentTimeMillis()
                )
                storage.deletePageFiles(docId, page.fileName, page.thumbName)
            } finally {
                result.recycle()
                if (result !== source) source.recycle()
            }
        }

    // ------------------------------------------------------------------ OCR

    suspend fun savePageText(docId: Long, pageId: Long, text: String) =
        dao.savePageText(docId, pageId, text, OcrStatus.DONE)

    /** Queues OCR in the application scope so that it survives screen changes. */
    fun enqueueOcr(docId: Long, force: Boolean = false, pageId: Long? = null): Job =
        appScope.launch(Dispatchers.Default) { runOcr(docId, force, pageId) }

    /** Runs OCR sequentially for pending pages. Returns the number of pages that failed. */
    suspend fun runOcr(docId: Long, force: Boolean = false, pageId: Long? = null): Int = ocrMutex.withLock {
        var failures = 0
        val pages = dao.getPages(docId).filter {
            (pageId == null || it.pageId == pageId) && (force || it.ocrStatus != OcrStatus.DONE)
        }
        for (page in pages) {
            if (dao.getPage(page.pageId) == null) continue
            dao.setPageStatus(page.pageId, OcrStatus.RUNNING)
            try {
                val bitmap = storage.decodePage(docId, page.fileName, OCR_MAX_DIM)
                    ?: throw IllegalStateException("Page image unreadable")
                val text = try { ocr.recognize(bitmap) } finally { bitmap.recycle() }
                if (dao.getPage(page.pageId) != null) dao.savePageText(docId, page.pageId, text, OcrStatus.DONE)
            } catch (e: CancellationException) {
                dao.setPageStatus(page.pageId, OcrStatus.NONE)
                throw e
            } catch (e: Exception) {
                failures++
                Log.w(TAG, "OCR failed for a page", e)
                if (dao.getPage(page.pageId) != null) dao.setPageStatus(page.pageId, OcrStatus.FAILED)
            }
        }
        failures
    }
}
