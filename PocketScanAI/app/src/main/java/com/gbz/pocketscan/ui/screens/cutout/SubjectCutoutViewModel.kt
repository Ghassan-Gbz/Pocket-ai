package com.gbz.pocketscan.ui.screens.cutout

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.domain.ml.CutoutUnavailableException
import com.gbz.pocketscan.domain.ml.SubjectCutoutProcessor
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

enum class CutoutBackground(val label: String, val color: Int?) {
    TRANSPARENT("Transparent", null),
    WHITE("Pure White", 0xFFFFFFFF.toInt()),
    PASSPORT_BLUE("Passport Blue", 0xFFD6EAF8.toInt()),
    LIGHT_GRAY("Light Gray", 0xFFE5E7EB.toInt())
}

enum class CutoutStage { IDLE, CHECKING, DOWNLOADING, PROCESSING, DONE, ERROR }

data class CutoutUiState(
    val stage: CutoutStage = CutoutStage.IDLE,
    val source: Bitmap? = null,
    val foreground: Bitmap? = null,
    val preview: Bitmap? = null,
    val background: CutoutBackground = CutoutBackground.TRANSPARENT,
    val showOriginal: Boolean = false,
    val error: String? = null,
    val busy: Boolean = false
)

sealed interface CutoutEvent {
    data class Message(val text: String) : CutoutEvent
    data class ShareFile(val file: File) : CutoutEvent
    data class SaveFile(val file: File) : CutoutEvent
}

class SubjectCutoutViewModel(
    private val processor: SubjectCutoutProcessor,
    private val storage: StorageManager
) : ViewModel() {

    private val _state = MutableStateFlow(CutoutUiState())
    val state: StateFlow<CutoutUiState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<CutoutEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CutoutEvent> = _events.asSharedFlow()
    private var job: Job? = null

    fun pick(uri: Uri) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { CutoutUiState(stage = CutoutStage.CHECKING, background = it.background) }
            try {
                val bitmap = storage.decodeUri(uri, 2048)
                _state.update { it.copy(source = bitmap) }
                process(bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail("That image could not be opened.")
            }
        }
    }

    fun retry() {
        val source = _state.value.source ?: return
        job?.cancel()
        job = viewModelScope.launch { process(source) }
    }

    private suspend fun process(source: Bitmap) {
        try {
            _state.update { it.copy(stage = CutoutStage.CHECKING, error = null) }
            if (!processor.isModuleAvailable()) {
                _state.update { it.copy(stage = CutoutStage.DOWNLOADING) }
                if (!processor.installModule()) {
                    fail("The background-removal module is still downloading. Keep your device online and try again in a moment.")
                    return
                }
            }
            _state.update { it.copy(stage = CutoutStage.PROCESSING) }
            val foreground = processor.cutout(source)
            _state.update { it.copy(foreground = foreground, stage = CutoutStage.DONE) }
            refreshPreview()
        } catch (e: CancellationException) {
            throw e
        } catch (e: CutoutUnavailableException) {
            fail(e.message ?: "Background removal is not available on this device.")
        } catch (e: Exception) {
            fail("No subject could be separated from this image. Try a photo with a clearer subject.")
        }
    }

    private fun fail(message: String) {
        _state.update { it.copy(stage = CutoutStage.ERROR, error = message, foreground = null, preview = null) }
    }

    fun setBackground(bg: CutoutBackground) {
        _state.update { it.copy(background = bg) }
        refreshPreview()
    }

    fun setShowOriginal(show: Boolean) = _state.update { it.copy(showOriginal = show) }

    private fun refreshPreview() {
        val s = _state.value
        val fg = s.foreground ?: return
        viewModelScope.launch {
            val preview = withContext(Dispatchers.Default) { SubjectCutoutProcessor.composite(fg, s.background.color) }
            _state.update { it.copy(preview = preview) }
        }
    }

    private suspend fun writePng(): File = withContext(Dispatchers.IO) {
        val bitmap = _state.value.preview ?: throw IllegalStateException("Nothing to export yet")
        val suffix = when (_state.value.background) {
            CutoutBackground.TRANSPARENT -> "transparent"
            CutoutBackground.WHITE -> "white"
            CutoutBackground.PASSPORT_BLUE -> "blue"
            CutoutBackground.LIGHT_GRAY -> "gray"
        }
        val file = storage.newExportFile("Cutout_$suffix", "png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file
    }

    fun share() = export { _events.tryEmit(CutoutEvent.ShareFile(writePng())) }
    fun save() = export { _events.tryEmit(CutoutEvent.SaveFile(writePng())) }

    private fun export(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(CutoutEvent.Message("Could not export the image"))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
