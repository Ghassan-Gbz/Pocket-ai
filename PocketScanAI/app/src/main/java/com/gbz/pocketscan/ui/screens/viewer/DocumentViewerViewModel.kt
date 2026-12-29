package com.gbz.pocketscan.ui.screens.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.FolderEntity
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.PageSource
import com.gbz.pocketscan.data.repository.PreferencesRepository
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.domain.export.PdfExporter
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import com.gbz.pocketscan.domain.export.PdfResult
import com.gbz.pocketscan.domain.export.ScanFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ExportAction { SHARE, SAVE, PRINT }

data class ViewerUiState(
    val loaded: Boolean = false,
    val document: DocumentEntity? = null,
    val pages: List<PageEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val busy: String? = null
)

sealed interface ViewerEvent {
    data class Message(val text: String) : ViewerEvent
    data class PdfReady(val result: PdfResult, val action: ExportAction, val name: String) : ViewerEvent
    data class ImagesReady(val files: List<File>) : ViewerEvent
    data object DocumentDeleted : ViewerEvent
}

class DocumentViewerViewModel(
    private val docId: Long,
    private val repository: DocumentRepository,
    private val prefs: PreferencesRepository,
    private val storage: StorageManager,
    private val pdfExporter: PdfExporter
) : ViewModel() {

    private val busy = MutableStateFlow<String?>(null)
    private val _events = MutableSharedFlow<ViewerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ViewerEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ViewerUiState> = combine(
        repository.observeDocument(docId),
        repository.observePages(docId),
        repository.observeFolders(),
        prefs.settings,
        busy
    ) { doc, pages, folders, settings, busyMsg ->
        ViewerUiState(true, doc, pages, folders, settings, busyMsg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ViewerUiState())

    private fun message(text: String) { _events.tryEmit(ViewerEvent.Message(text)) }

    private fun launchBusy(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = label
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Something went wrong")
            } finally {
                busy.value = null
            }
        }
    }

    fun rename(title: String) { viewModelScope.launch { repository.renameDocument(docId, title) } }
    fun saveNotes(notes: String) { viewModelScope.launch { repository.updateNotes(docId, notes) } }
    fun move(folderId: Long?) { viewModelScope.launch { repository.moveDocuments(listOf(docId), folderId) } }
    fun setLocked(locked: Boolean) {
        viewModelScope.launch {
            repository.setLocked(listOf(docId), locked)
            message(if (locked) "Moved to Vault" else "Restored to Documents")
            if (locked) _events.tryEmit(ViewerEvent.DocumentDeleted) // leave the screen: it is no longer in the normal list
        }
    }

    fun rotate(pageId: Long, degrees: Float) = launchBusy("Rotating…") { repository.rotatePage(docId, pageId, degrees) }
    fun applyFilter(pageId: Long, filter: ScanFilter) = launchBusy("Applying ${filter.label}…") {
        repository.applyFilter(docId, pageId, filter)
    }

    fun deletePage(pageId: Long) = launchBusy("Deleting page…") {
        if (repository.deletePage(docId, pageId)) _events.tryEmit(ViewerEvent.DocumentDeleted)
    }

    fun deleteDocument() = launchBusy("Deleting…") {
        repository.deleteDocuments(listOf(docId))
        _events.tryEmit(ViewerEvent.DocumentDeleted)
    }

    fun movePage(pageId: Long, delta: Int) {
        val ids = uiState.value.pages.map { it.pageId }.toMutableList()
        val from = ids.indexOf(pageId)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { repository.reorderPages(docId, ids) }
    }

    fun addPages(uris: List<android.net.Uri>) = launchBusy("Adding pages…") {
        val result = repository.addPages(docId, uris.map { PageSource.FromUri(it) })
        message(if (result.failed > 0) "Added ${result.imported}, ${result.failed} failed" else "Added ${result.imported} page(s)")
    }

    fun exportPdf(quality: PdfQuality, size: PdfPageSize, action: ExportAction) {
        val doc = uiState.value.document ?: return
        val pages = uiState.value.pages
        launchBusy("Building PDF…") {
            val files = pages.map { storage.pageFile(docId, it.fileName) }
            val out = storage.newExportFile(doc.title, "pdf")
            val result = pdfExporter.export(files, quality, size, out) { done, total ->
                busy.value = "Building PDF… $done/$total"
            }
            if (result.failedPages.isNotEmpty()) {
                message("Page(s) ${result.failedPages.joinToString()} could not be included in the PDF")
            }
            _events.tryEmit(ViewerEvent.PdfReady(result, action, doc.title))
        }
    }

    /** Copies page JPEGs into the export cache so they can be shared through FileProvider. */
    fun prepareImages(onlyPageId: Long? = null) {
        val doc = uiState.value.document ?: return
        val pages = uiState.value.pages.filter { onlyPageId == null || it.pageId == onlyPageId }
        launchBusy("Preparing images…") {
            val files = withContext(Dispatchers.IO) {
                pages.mapIndexed { i, page ->
                    val number = uiState.value.pages.indexOf(page) + 1
                    val target = storage.newExportFile("${doc.title}_$number", "jpg")
                    storage.pageFile(docId, page.fileName).copyTo(target, overwrite = true)
                    target
                }
            }
            _events.tryEmit(ViewerEvent.ImagesReady(files))
        }
    }

    fun runOcr(force: Boolean) {
        repository.enqueueOcr(docId, force = force)
        message("Text recognition started")
    }
}
