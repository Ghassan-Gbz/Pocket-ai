package com.gbz.pocketscan.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

private const val LIST_COLUMNS = """
    d.docId AS docId, d.title AS title, d.folderId AS folderId, d.createdAt AS createdAt,
    d.updatedAt AS updatedAt, d.pageCount AS pageCount, d.totalBytes AS totalBytes, d.isLocked AS isLocked,
    (SELECT p.thumbName FROM pages p WHERE p.docId = d.docId ORDER BY p.position ASC LIMIT 1) AS coverThumb
"""

@Dao
abstract class DocumentDao {

    // ---------------------------------------------------------------- folders

    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, folderId ASC")
    abstract fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, folderId ASC")
    abstract suspend fun getFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertFolderIgnore(folder: FolderEntity): Long

    @Query("SELECT * FROM folders WHERE name = :name COLLATE NOCASE LIMIT 1")
    abstract suspend fun getFolderByName(name: String): FolderEntity?

    @Query("UPDATE folders SET name = :name WHERE folderId = :folderId AND isDefault = 0")
    abstract suspend fun renameFolder(folderId: Long, name: String): Int

    @Query("DELETE FROM folders WHERE folderId = :folderId AND isDefault = 0")
    abstract suspend fun deleteFolder(folderId: Long): Int

    @Query(
        "SELECT folderId AS folderId, COUNT(*) AS count FROM documents " +
            "WHERE isLocked = 0 AND folderId IS NOT NULL GROUP BY folderId"
    )
    abstract fun observeFolderCounts(): Flow<List<FolderCount>>

    @Query("SELECT COUNT(*) FROM documents WHERE isLocked = 0")
    abstract fun observeUnlockedCount(): Flow<Int>

    // -------------------------------------------------------------- documents

    @Insert
    abstract suspend fun insertDocument(document: DocumentEntity): Long

    @Query(
        "SELECT $LIST_COLUMNS FROM documents d " +
            "WHERE d.pageCount > 0 AND d.isLocked = :locked AND (:folderId IS NULL OR d.folderId = :folderId)"
    )
    abstract fun observeDocuments(folderId: Long?, locked: Boolean): Flow<List<DocumentListItem>>

    /** Full-text search. [matchQuery] must be produced by [com.gbz.pocketscan.data.repository.SearchQueryBuilder]. */
    @Query(
        "SELECT $LIST_COLUMNS FROM documents d " +
            "WHERE d.pageCount > 0 AND d.isLocked = 0 AND d.docId IN (SELECT rowid FROM document_fts WHERE document_fts MATCH :matchQuery)"
    )
    abstract fun search(matchQuery: String): Flow<List<DocumentListItem>>

    @Query("SELECT * FROM documents WHERE docId = :docId")
    abstract fun observeDocument(docId: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE docId = :docId")
    abstract suspend fun getDocument(docId: Long): DocumentEntity?

    @Query("SELECT * FROM documents ORDER BY docId ASC")
    abstract suspend fun getAllDocuments(): List<DocumentEntity>

    @Query("SELECT docId FROM documents")
    abstract suspend fun getAllDocumentIds(): List<Long>

    @Query("UPDATE documents SET title = :title, updatedAt = :now WHERE docId = :docId")
    abstract suspend fun updateTitle(docId: Long, title: String, now: Long)

    @Query("UPDATE documents SET notes = :notes, updatedAt = :now WHERE docId = :docId")
    abstract suspend fun updateNotes(docId: Long, notes: String, now: Long)

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :now WHERE docId IN (:docIds)")
    abstract suspend fun updateFolder(docIds: List<Long>, folderId: Long?, now: Long)

    @Query("UPDATE documents SET isLocked = :locked, updatedAt = :now WHERE docId IN (:docIds)")
    abstract suspend fun setLocked(docIds: List<Long>, locked: Boolean, now: Long)

    @Query("DELETE FROM documents WHERE docId IN (:docIds)")
    abstract suspend fun deleteDocuments(docIds: List<Long>)

    @Query("DELETE FROM documents WHERE pageCount = 0")
    abstract suspend fun deleteEmptyDocuments()

    @Query("UPDATE documents SET ocrText = :text WHERE docId = :docId")
    abstract suspend fun updateDocumentText(docId: Long, text: String)

    @Query(
        "UPDATE documents SET " +
            "pageCount = (SELECT COUNT(*) FROM pages WHERE docId = :docId), " +
            "totalBytes = (SELECT COALESCE(SUM(sizeBytes), 0) FROM pages WHERE docId = :docId), " +
            "updatedAt = :now WHERE docId = :docId"
    )
    abstract suspend fun refreshStats(docId: Long, now: Long)

    // ------------------------------------------------------------------ pages

    @Insert
    abstract suspend fun insertPage(page: PageEntity): Long

    @Query("SELECT * FROM pages WHERE docId = :docId ORDER BY position ASC, pageId ASC")
    abstract fun observePages(docId: Long): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE docId = :docId ORDER BY position ASC, pageId ASC")
    abstract suspend fun getPages(docId: Long): List<PageEntity>

    @Query("SELECT * FROM pages WHERE pageId = :pageId")
    abstract suspend fun getPage(pageId: Long): PageEntity?

    @Query(
        "UPDATE pages SET fileName = :fileName, thumbName = :thumbName, width = :width, height = :height, " +
            "sizeBytes = :sizeBytes WHERE pageId = :pageId"
    )
    abstract suspend fun updatePageFiles(
        pageId: Long, fileName: String, thumbName: String, width: Int, height: Int, sizeBytes: Long
    )

    @Query("UPDATE pages SET ocrText = :text, ocrStatus = :status WHERE pageId = :pageId")
    abstract suspend fun updatePageOcr(pageId: Long, text: String, status: Int)

    @Query("UPDATE pages SET ocrStatus = :status WHERE pageId = :pageId")
    abstract suspend fun setPageStatus(pageId: Long, status: Int)

    @Query("UPDATE pages SET ocrStatus = 0 WHERE ocrStatus = 1")
    abstract suspend fun resetStaleOcr()

    @Query("UPDATE pages SET position = :position WHERE pageId = :pageId")
    abstract suspend fun updatePosition(pageId: Long, position: Int)

    @Query("DELETE FROM pages WHERE pageId = :pageId")
    abstract suspend fun deletePageRow(pageId: Long)

    // ----------------------------------------------------------- transactions

    @Transaction
    open suspend fun insertDocumentWithPages(
        document: DocumentEntity,
        pages: List<PageEntity>
    ): Long {
        val docId = insertDocument(document.copy(docId = 0))
        pages.forEachIndexed { index, page ->
            insertPage(page.copy(pageId = 0, docId = docId, position = index))
        }
        refreshStats(docId, document.updatedAt)
        rebuildDocumentText(docId)
        return docId
    }

    @Transaction
    open suspend fun appendPages(docId: Long, pages: List<PageEntity>, now: Long) {
        val start = getPages(docId).size
        pages.forEachIndexed { index, page ->
            insertPage(page.copy(pageId = 0, docId = docId, position = start + index))
        }
        refreshStats(docId, now)
        rebuildDocumentText(docId)
    }

    @Transaction
    open suspend fun reorderPages(docId: Long, orderedPageIds: List<Long>, now: Long) {
        orderedPageIds.forEachIndexed { index, id -> updatePosition(id, index) }
        refreshStats(docId, now)
        rebuildDocumentText(docId)
    }

    @Transaction
    open suspend fun deletePageAndCompact(docId: Long, pageId: Long, now: Long) {
        deletePageRow(pageId)
        getPages(docId).forEachIndexed { index, page -> updatePosition(page.pageId, index) }
        refreshStats(docId, now)
        rebuildDocumentText(docId)
    }

    /** Persists OCR output (or a manual edit) for one page and refreshes the combined document text / FTS index. */
    @Transaction
    open suspend fun savePageText(docId: Long, pageId: Long, text: String, status: Int) {
        updatePageOcr(pageId, text, status)
        rebuildDocumentText(docId)
    }

    @Transaction
    open suspend fun replacePageFiles(
        docId: Long, pageId: Long, fileName: String, thumbName: String,
        width: Int, height: Int, sizeBytes: Long, now: Long
    ) {
        updatePageFiles(pageId, fileName, thumbName, width, height, sizeBytes)
        refreshStats(docId, now)
    }

    @Transaction
    open suspend fun rebuildDocumentText(docId: Long) {
        val text = getPages(docId)
            .map { it.ocrText.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
        updateDocumentText(docId, text)
    }
}
