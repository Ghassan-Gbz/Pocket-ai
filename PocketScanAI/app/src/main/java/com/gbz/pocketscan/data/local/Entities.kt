package com.gbz.pocketscan.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

/** OCR state of a single page. Stored as an Int in [PageEntity.ocrStatus]. */
object OcrStatus {
    const val NONE = 0
    const val RUNNING = 1
    const val DONE = 2
    const val FAILED = 3
}

@Entity(
    tableName = "folders",
    indices = [Index(value = ["name"], unique = true)]
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val folderId: Long = 0,
    val name: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["folderId"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("folderId"), Index("isLocked"), Index("createdAt")]
)
data class DocumentEntity(
    // INTEGER PRIMARY KEY: aliases the SQLite rowid, which the external-content FTS table relies on.
    @PrimaryKey(autoGenerate = true) val docId: Long = 0,
    val title: String,
    val folderId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val pageCount: Int = 0,
    val totalBytes: Long = 0,
    val isLocked: Boolean = false,
    val notes: String = "",
    /** Combined OCR text of all pages, kept in sync by [DocumentDao]. Indexed by [DocumentFtsEntity]. */
    val ocrText: String = ""
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["docId"],
            childColumns = ["docId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("docId"), Index(value = ["docId", "position"])]
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val pageId: Long = 0,
    val docId: Long,
    val position: Int,
    /** File name of the full-size JPEG inside filesDir/documents/{docId}/ */
    val fileName: String,
    /** File name of the 400px thumbnail inside the same directory. */
    val thumbName: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val ocrText: String = "",
    @ColumnInfo(defaultValue = "0") val ocrStatus: Int = OcrStatus.NONE
)

/**
 * External-content FTS4 table over [DocumentEntity]. Room generates INSERT/UPDATE/DELETE triggers that
 * keep the index synchronised inside the same SQLite transaction as every change to `documents`.
 */
@Fts4(contentEntity = DocumentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "document_fts")
data class DocumentFtsEntity(
    val title: String,
    val notes: String,
    val ocrText: String
)

/** Lightweight projection used by lists: avoids loading the (potentially large) OCR text. */
data class DocumentListItem(
    val docId: Long,
    val title: String,
    val folderId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val pageCount: Int,
    val totalBytes: Long,
    val isLocked: Boolean,
    val coverThumb: String?
)

data class FolderCount(val folderId: Long, val count: Int)
