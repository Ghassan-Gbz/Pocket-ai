package com.gbz.pocketscan.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.gbz.pocketscan.data.local.AppDatabase
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.FolderEntity
import com.gbz.pocketscan.data.local.OcrStatus
import com.gbz.pocketscan.data.local.PageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

class BackupException(message: String) : Exception(message)

data class RestoreSummary(val documents: Int, val pages: Int, val folders: Int)

/** Pure validation rules for backup archives (unit tested). */
object BackupValidator {
    const val MANIFEST = "manifest.json"
    const val FORMAT_VERSION = 1
    const val MAX_ENTRIES = 20_000
    const val MAX_MANIFEST_BYTES = 32L * 1024 * 1024
    const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024
    const val MAX_TEXT_CHARS = 2_000_000

    private val IMAGE_ENTRY = Regex("^pages/(\\d{1,18})/([A-Za-z0-9_-]{1,64}\\.jpg)$")

    fun isManifest(name: String) = name == MANIFEST

    /** Returns (docId, fileName) for a legal image entry or null when the entry is unexpected / unsafe. */
    fun parseImageEntry(name: String): Pair<Long, String>? {
        val m = IMAGE_ENTRY.matchEntire(name) ?: return null
        val id = m.groupValues[1].toLongOrNull() ?: return null
        return id to m.groupValues[2]
    }

    fun entryName(docId: Long, fileName: String) = "pages/$docId/$fileName"

    /** Parses and validates the manifest. Throws [BackupException] describing the first problem. */
    fun parseManifest(json: String): BackupManifest {
        try {
            val root = JSONObject(json)
            if (root.optString("app") != "PocketScan AI") throw BackupException("This is not a PocketScan AI backup.")
            val version = root.optInt("formatVersion", -1)
            if (version != FORMAT_VERSION) throw BackupException("Unsupported backup version ($version).")
            val folders = root.optJSONArray("folders") ?: JSONArray()
            val docs = root.optJSONArray("documents") ?: throw BackupException("Backup has no document list.")
            val folderList = (0 until folders.length()).map { i ->
                val f = folders.getJSONObject(i)
                val name = f.getString("name").trim()
                if (name.isEmpty() || name.length > FolderRules.MAX_LENGTH) throw BackupException("Invalid folder name in backup.")
                BackupFolder(f.getLong("id"), name, f.optBoolean("isDefault", false))
            }
            val docList = (0 until docs.length()).map { i ->
                val d = docs.getJSONObject(i)
                val title = d.getString("title")
                if (title.length > 200) throw BackupException("Invalid document title in backup.")
                val pagesJson = d.getJSONArray("pages")
                if (pagesJson.length() == 0 || pagesJson.length() > 500) throw BackupException("Invalid page count in backup.")
                val pages = (0 until pagesJson.length()).map { j ->
                    val p = pagesJson.getJSONObject(j)
                    val file = p.getString("file")
                    if (!file.matches(Regex("^[A-Za-z0-9_-]{1,64}\\.jpg$"))) throw BackupException("Invalid page file name in backup.")
                    val text = p.optString("ocrText", "")
                    if (text.length > MAX_TEXT_CHARS) throw BackupException("OCR text in backup is too large.")
                    BackupPage(file, text)
                }
                BackupDocument(
                    id = d.getLong("id"),
                    title = title,
                    folderId = if (d.isNull("folderId")) null else d.getLong("folderId"),
                    createdAt = d.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = d.optLong("updatedAt", System.currentTimeMillis()),
                    isLocked = d.optBoolean("isLocked", false),
                    notes = d.optString("notes", "").take(2000),
                    pages = pages
                )
            }
            return BackupManifest(folderList, docList)
        } catch (e: JSONException) {
            throw BackupException("The backup metadata is damaged.")
        }
    }
}

data class BackupFolder(val id: Long, val name: String, val isDefault: Boolean)
data class BackupPage(val file: String, val ocrText: String)
data class BackupDocument(
    val id: Long, val title: String, val folderId: Long?, val createdAt: Long, val updatedAt: Long,
    val isLocked: Boolean, val notes: String, val pages: List<BackupPage>
)
data class BackupManifest(val folders: List<BackupFolder>, val documents: List<BackupDocument>)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val storage: StorageManager
) {
    private val dao = db.documentDao()

    companion object { private const val TAG = "BackupManager" }

    /** Writes manifest + page images (thumbnails are regenerated on restore) into a ZIP. */
    suspend fun export(target: Uri): RestoreSummary = withContext(Dispatchers.IO) {
        val folders = dao.getFolders()
        val documents = dao.getAllDocuments()
        val manifest = JSONObject().put("app", "PocketScan AI").put("formatVersion", BackupValidator.FORMAT_VERSION)
            .put("createdAt", System.currentTimeMillis())
        manifest.put("folders", JSONArray().apply {
            folders.forEach { put(JSONObject().put("id", it.folderId).put("name", it.name).put("isDefault", it.isDefault)) }
        })
        val docsJson = JSONArray()
        val filesToWrite = mutableListOf<Triple<Long, String, File>>()
        var pageTotal = 0
        for (doc in documents) {
            val pagesJson = JSONArray()
            for (page in dao.getPages(doc.docId)) {
                val file = storage.pageFile(doc.docId, page.fileName)
                if (!file.exists()) continue
                pagesJson.put(JSONObject().put("file", page.fileName).put("ocrText", page.ocrText))
                filesToWrite += Triple(doc.docId, page.fileName, file)
                pageTotal++
            }
            if (pagesJson.length() == 0) continue
            docsJson.put(
                JSONObject().put("id", doc.docId).put("title", doc.title)
                    .put("folderId", doc.folderId ?: JSONObject.NULL)
                    .put("createdAt", doc.createdAt).put("updatedAt", doc.updatedAt)
                    .put("isLocked", doc.isLocked).put("notes", doc.notes).put("pages", pagesJson)
            )
        }
        manifest.put("documents", docsJson)

        val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write the backup file")
        out.use { raw ->
            ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
                zip.putNextEntry(ZipEntry(BackupValidator.MANIFEST))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for ((docId, name, file) in filesToWrite) {
                    coroutineContext.ensureActive()
                    zip.putNextEntry(ZipEntry(BackupValidator.entryName(docId, name)))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        RestoreSummary(docsJson.length(), pageTotal, folders.size)
    }

    /**
     * Restores an archive. Everything is staged in the cache first and validated; documents are always added
     * under NEW identifiers (existing documents are never overwritten) and page references are remapped.
     */
    suspend fun restore(source: Uri): RestoreSummary = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore_" + UUID.randomUUID().toString().take(8))
        val createdDocIds = mutableListOf<Long>()
        try {
            staging.mkdirs()
            val manifestJson = stage(source, staging)
            val manifest = BackupValidator.parseManifest(manifestJson)
            for (doc in manifest.documents) for (page in doc.pages) {
                if (!File(File(staging, doc.id.toString()), page.file).isFile) {
                    throw BackupException("The backup is incomplete: a page image is missing.")
                }
            }
            if (storage.freeBytes() < 64L * 1024 * 1024) throw BackupException("Not enough free storage to restore.")

            // folders by name; existing folders are reused
            val folderMap = HashMap<Long, Long>()
            for (f in manifest.folders) {
                val existing = dao.getFolderByName(f.name)
                val id = existing?.folderId ?: dao.insertFolderIgnore(
                    FolderEntity(name = f.name, isDefault = false, sortOrder = 100, createdAt = System.currentTimeMillis())
                )
                if (id > 0) folderMap[f.id] = id
            }

            var pageCount = 0
            for (doc in manifest.documents) {
                coroutineContext.ensureActive()
                val now = System.currentTimeMillis()
                val entity = DocumentEntity(
                    title = doc.title, folderId = doc.folderId?.let { folderMap[it] },
                    createdAt = doc.createdAt, updatedAt = maxOf(doc.updatedAt, now), isLocked = doc.isLocked, notes = doc.notes
                )
                // Reserve the new id first so files can be written into the final directory.
                val newId = dao.insertDocument(entity)
                createdDocIds += newId
                val pages = mutableListOf<PageEntity>()
                for (page in doc.pages) {
                    val bitmap = BitmapLoader.decodeFile(File(File(staging, doc.id.toString()), page.file), StorageManager.FULL_MAX_DIM)
                        ?: throw BackupException("A page image in the backup is damaged.")
                    try {
                        val saved = storage.savePage(newId, bitmap)
                        pages += PageEntity(
                            docId = newId, position = pages.size, fileName = saved.fileName, thumbName = saved.thumbName,
                            width = saved.width, height = saved.height, sizeBytes = saved.sizeBytes,
                            ocrText = page.ocrText, ocrStatus = if (page.ocrText.isNotBlank()) OcrStatus.DONE else OcrStatus.NONE
                        )
                    } finally { bitmap.recycle() }
                }
                dao.appendPages(newId, pages, now)
                pageCount += pages.size
            }
            RestoreSummary(manifest.documents.size, pageCount, manifest.folders.size)
        } catch (e: Exception) {
            // roll back anything that was already created
            if (createdDocIds.isNotEmpty()) {
                withContext(NonCancellable) {
                    dao.deleteDocuments(createdDocIds)
                    createdDocIds.forEach { storage.deleteDocumentFiles(it) }
                }
            }
            if (e is CancellationException || e is BackupException) throw e
            Log.w(TAG, "Restore failed", e)
            throw BackupException("The backup could not be restored. Your existing documents are unchanged.")
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Extracts validated entries into [staging]/{docId}/{file}; returns the manifest JSON. */
    private suspend fun stage(source: Uri, staging: File): String {
        var manifest: String? = null
        var entries = 0
        var total = 0L
        val input = context.contentResolver.openInputStream(source) ?: throw BackupException("Cannot open the backup file.")
        input.use { raw ->
            ZipInputStream(raw).use { zip ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    if (++entries > BackupValidator.MAX_ENTRIES) throw BackupException("The backup contains too many files.")
                    val name = entry.name
                    val image = BackupValidator.parseImageEntry(name)
                    val isManifest = BackupValidator.isManifest(name)
                    if (image == null && !isManifest) throw BackupException("The backup contains unexpected files.")
                    val limit = if (isManifest) BackupValidator.MAX_MANIFEST_BYTES else BackupValidator.MAX_ENTRY_BYTES
                    val sink: java.io.OutputStream = if (isManifest) java.io.ByteArrayOutputStream() else {
                        val dir = File(staging, image!!.first.toString()).also { it.mkdirs() }
                        File(dir, image.second).outputStream()
                    }
                    var size = 0L
                    sink.use { out ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            size += n
                            total += n
                            if (size > limit || total > BackupValidator.MAX_TOTAL_BYTES) {
                                throw BackupException("The backup is larger than allowed.")
                            }
                            out.write(buffer, 0, n)
                        }
                    }
                    if (isManifest) manifest = (sink as java.io.ByteArrayOutputStream).toString(Charsets.UTF_8.name())
                }
            }
        }
        return manifest ?: throw BackupException("This is not a PocketScan AI backup (no metadata found).")
    }
}
