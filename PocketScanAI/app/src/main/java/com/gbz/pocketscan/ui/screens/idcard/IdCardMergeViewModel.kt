package com.gbz.pocketscan.ui.screens.idcard

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.PageSource
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.domain.export.IdCardMerger
import com.gbz.pocketscan.domain.export.IdCardOptions
import com.gbz.pocketscan.domain.export.PdfExporter
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class IdCardUiState(
    val front: Bitmap? = null,
    val back: Bitmap? = null,
    val options: IdCardOptions = IdCardOptions(),
    val preview: Bitmap? = null,
    val busy: String? = null
) {
    val ready: Boolean get() = front != null && back != null
    val step: Int get() = when { front == null -> 1; back == null -> 2; else -> 3 }
}

sealed interface IdCardEvent {
    data class Message(val text: String) : IdCardEvent
    data class ShareFile(val file: File, val mime: String) : IdCardEvent
    data class SaveFile(val file: File, val mime: String) : IdCardEvent
    data class Print(val bitmap: Bitmap) : IdCardEvent
    data class Saved(val docId: Long) : IdCardEvent
}

class IdCardMergeViewModel(
    private val repository: DocumentRepository,
    private val storage: StorageManager,
    private val pdfExporter: PdfExporter
) : ViewModel() {

    private companion object {
        const val SOURCE_MAX_DIM = 2000
        const val PREVIEW_WIDTH = 700
    }

    private val _state = MutableStateFlow(IdCardUiState())
    val state: StateFlow<IdCardUiState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<IdCardEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<IdCardEvent> = _events.asSharedFlow()
    private var previewJob: Job? = null

    fun setFront(uri: Uri) = load(uri, front = true)
    fun setBack(uri: Uri) = load(uri, front = false)

    private fun load(uri: Uri, front: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(busy = "Loading image…") }
            try {
                val bitmap = storage.decodeUri(uri, SOURCE_MAX_DIM)
                _state.update { if (front) it.copy(front = bitmap) else it.copy(back = bitmap) }
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(IdCardEvent.Message("That image could not be opened"))
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    fun updateOptions(options: IdCardOptions) {
        _state.update { it.copy(options = options) }
        refreshPreview()
    }

    private fun refreshPreview() {
        previewJob?.cancel()
        val s = _state.value
        val front = s.front ?: return
        val back = s.back ?: return
        previewJob = viewModelScope.launch {
            val preview = withContext(Dispatchers.Default) { IdCardMerger.render(front, back, s.options, PREVIEW_WIDTH) }
            _state.update { it.copy(preview = preview) }
        }
    }

    private suspend fun renderFull(): Bitmap = withContext(Dispatchers.Default) {
        val s = _state.value
        IdCardMerger.render(s.front!!, s.back!!, s.options, IdCardMerger.EXPORT_WIDTH_PX)
    }

    private fun run(label: String, block: suspend () -> Unit) {
        if (!_state.value.ready) return
        viewModelScope.launch {
            _state.update { it.copy(busy = label) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(IdCardEvent.Message(e.message ?: "Something went wrong"))
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    fun saveToDocuments() = run("Saving to IDs & CNIC…") {
        val page = renderFull()
        try {
            val result = repository.createDocument(
                listOf(PageSource.FromBitmap(page)), title = "ID Card " + DocumentRepository.defaultTitle().removePrefix("Scan "),
                folderId = repository.idsFolderId()
            )
            _events.tryEmit(IdCardEvent.Saved(result.docId))
        } finally { page.recycle() }
    }

    private suspend fun writeJpeg(name: String): File = withContext(Dispatchers.IO) {
        val page = renderFull()
        try {
            val file = storage.newExportFile(name, "jpg")
            FileOutputStream(file).use { page.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            file
        } finally { page.recycle() }
    }

    fun shareJpeg() = run("Preparing JPEG…") { _events.tryEmit(IdCardEvent.ShareFile(writeJpeg("ID Card"), "image/jpeg")) }
    fun saveJpeg() = run("Preparing JPEG…") { _events.tryEmit(IdCardEvent.SaveFile(writeJpeg("ID Card"), "image/jpeg")) }

    private suspend fun writePdf(): File {
        val jpeg = writeJpeg("ID Card source")
        val out = storage.newExportFile("ID Card", "pdf")
        try {
            pdfExporter.export(listOf(jpeg), PdfQuality.HIGH, PdfPageSize.A4, out)
        } finally { jpeg.delete() }
        return out
    }

    fun sharePdf() = run("Building PDF…") { _events.tryEmit(IdCardEvent.ShareFile(writePdf(), "application/pdf")) }
    fun savePdf() = run("Building PDF…") { _events.tryEmit(IdCardEvent.SaveFile(writePdf(), "application/pdf")) }
    fun print() = run("Preparing print…") { _events.tryEmit(IdCardEvent.Print(renderFull())) }
}
