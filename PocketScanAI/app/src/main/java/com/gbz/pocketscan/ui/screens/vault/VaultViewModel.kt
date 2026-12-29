package com.gbz.pocketscan.ui.screens.vault

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.PreferencesRepository
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.domain.export.PdfExporter
import com.gbz.pocketscan.domain.security.PinHasher
import com.gbz.pocketscan.domain.security.VaultAuthManager
import com.gbz.pocketscan.domain.security.VaultSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class VaultUiState(
    val unlocked: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val documents: List<DocumentListItem> = emptyList(),
    val busy: String? = null
) {
    val hasPin: Boolean get() = settings.hasPin
}

sealed interface PinResult {
    data object Success : PinResult
    data class Wrong(val attemptsLeft: Int) : PinResult
    data class LockedOut(val seconds: Int) : PinResult
}

sealed interface VaultEvent {
    data class Message(val text: String) : VaultEvent
    data class SharePdf(val file: File) : VaultEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModel(
    private val repository: DocumentRepository,
    private val prefs: PreferencesRepository,
    private val auth: VaultAuthManager,
    private val session: VaultSession,
    private val storage: StorageManager,
    private val pdfExporter: PdfExporter
) : ViewModel() {

    companion object {
        private const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_MS = 30_000L
    }

    private var failedAttempts = 0
    private var lockedUntil = 0L
    private val busy = MutableStateFlow<String?>(null)
    private val _events = MutableSharedFlow<VaultEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<VaultEvent> = _events.asSharedFlow()

    /** Documents are only collected while the session is unlocked, so locking clears them from the UI state. */
    private val documents = session.unlocked.flatMapLatest { open ->
        if (open) repository.observeDocuments(null, locked = true) else flowOf(emptyList())
    }

    val uiState: StateFlow<VaultUiState> = combine(session.unlocked, prefs.settings, documents, busy) { open, settings, docs, b ->
        VaultUiState(open, settings, docs, b)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultUiState())

    fun isBiometricAvailable(): Boolean = auth.isBiometricAvailable()
    fun authManager(): VaultAuthManager = auth

    fun onBiometricSuccess() { failedAttempts = 0; session.unlock() }

    fun verifyPin(pin: String, onResult: (PinResult) -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now < lockedUntil) {
            onResult(PinResult.LockedOut(((lockedUntil - now) / 1000).toInt() + 1)); return
        }
        viewModelScope.launch {
            if (auth.verifyPin(pin)) {
                failedAttempts = 0
                session.unlock()
                onResult(PinResult.Success)
            } else {
                failedAttempts++
                if (failedAttempts >= MAX_ATTEMPTS) {
                    failedAttempts = 0
                    lockedUntil = SystemClock.elapsedRealtime() + LOCKOUT_MS
                    onResult(PinResult.LockedOut((LOCKOUT_MS / 1000).toInt()))
                } else onResult(PinResult.Wrong(MAX_ATTEMPTS - failedAttempts))
            }
        }
    }

    /** First-time protection for users without biometrics: create a PIN and open the vault. */
    fun createPin(pin: String, onResult: (String?) -> Unit) {
        if (!PinHasher.isValidPin(pin)) { onResult("Use 4 to 6 digits"); return }
        viewModelScope.launch {
            auth.setPin(pin)
            session.unlock()
            onResult(null)
        }
    }

    fun lock() = session.lock()

    fun restore(ids: List<Long>) {
        viewModelScope.launch {
            repository.setLocked(ids, false)
            _events.tryEmit(VaultEvent.Message("Restored to Documents"))
        }
    }

    fun delete(ids: List<Long>) {
        viewModelScope.launch { repository.deleteDocuments(ids); _events.tryEmit(VaultEvent.Message("Deleted")) }
    }

    fun runOcr(docId: Long) {
        repository.enqueueOcr(docId)
        _events.tryEmit(VaultEvent.Message("Text recognition started"))
    }

    fun exportPdf(docId: Long) {
        viewModelScope.launch {
            busy.value = "Building PDF…"
            try {
                val doc = repository.getDocument(docId) ?: return@launch
                val files = repository.getPages(docId).map { storage.pageFile(docId, it.fileName) }
                val settings = prefs.settingsSnapshot()
                val out = storage.newExportFile(doc.title, "pdf")
                val result = pdfExporter.export(files, settings.pdfQuality, settings.pdfPageSize, out)
                if (result.failedPages.isNotEmpty()) {
                    _events.tryEmit(VaultEvent.Message("Page(s) ${result.failedPages.joinToString()} could not be included"))
                }
                _events.tryEmit(VaultEvent.SharePdf(result.file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(VaultEvent.Message(e.message ?: "Export failed"))
            } finally {
                busy.value = null
            }
        }
    }
}
