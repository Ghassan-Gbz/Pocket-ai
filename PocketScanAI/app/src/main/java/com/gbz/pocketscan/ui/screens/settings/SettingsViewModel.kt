package com.gbz.pocketscan.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.data.repository.BackupException
import com.gbz.pocketscan.data.repository.BackupManager
import com.gbz.pocketscan.data.repository.PreferencesRepository
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.data.repository.StorageUsage
import com.gbz.pocketscan.data.repository.ThemeMode
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import com.gbz.pocketscan.domain.security.PinHasher
import com.gbz.pocketscan.domain.security.VaultAuthManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val usage: StorageUsage? = null,
    val biometricAvailable: Boolean = false,
    val busy: String? = null
)

class SettingsViewModel(
    private val prefs: PreferencesRepository,
    private val storage: StorageManager,
    private val backup: BackupManager,
    private val auth: VaultAuthManager
) : ViewModel() {

    private val usage = MutableStateFlow<StorageUsage?>(null)
    private val busy = MutableStateFlow<String?>(null)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(prefs.settings, usage, busy) { s, u, b ->
        SettingsUiState(s, u, auth.isBiometricAvailable(), b)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init { refreshUsage() }

    fun refreshUsage() { viewModelScope.launch { usage.value = storage.usage() } }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setAutoOcr(on: Boolean) { viewModelScope.launch { prefs.setAutoOcr(on) } }
    fun setQuality(q: PdfQuality) { viewModelScope.launch { prefs.setPdfQuality(q) } }
    fun setPageSize(s: PdfPageSize) { viewModelScope.launch { prefs.setPdfPageSize(s) } }

    /** Biometric can only be switched off while a PIN exists, so the vault is never left without protection. */
    fun setBiometric(on: Boolean) {
        viewModelScope.launch {
            if (!on && !prefs.settingsSnapshot().hasPin) {
                _messages.tryEmit("Set a PIN before turning biometric unlock off")
            } else prefs.setBiometricEnabled(on)
        }
    }

    fun setPin(pin: String, onResult: (String?) -> Unit) {
        if (!PinHasher.isValidPin(pin)) { onResult("Use 4 to 6 digits"); return }
        viewModelScope.launch { auth.setPin(pin); _messages.tryEmit("PIN saved"); onResult(null) }
    }

    fun changePin(current: String, new: String, onResult: (String?) -> Unit) {
        if (!PinHasher.isValidPin(new)) { onResult("New PIN must be 4 to 6 digits"); return }
        viewModelScope.launch {
            if (!auth.verifyPin(current)) { onResult("Current PIN is incorrect"); return@launch }
            auth.setPin(new); _messages.tryEmit("PIN changed"); onResult(null)
        }
    }

    fun removePin(current: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val s = prefs.settingsSnapshot()
            if (!(s.biometricEnabled && auth.isBiometricAvailable())) {
                onResult("Turn on biometric unlock first, otherwise the vault would have no protection"); return@launch
            }
            if (!auth.verifyPin(current)) { onResult("Current PIN is incorrect"); return@launch }
            auth.removePin(); _messages.tryEmit("PIN removed"); onResult(null)
        }
    }

    fun clearCache() {
        viewModelScope.launch { storage.clearExports(); refreshUsage(); _messages.tryEmit("Export cache cleared") }
    }

    fun exportBackup(uri: Uri) = runBusy("Creating backup…") {
        val summary = backup.export(uri)
        _messages.tryEmit("Backup saved: ${summary.documents} documents, ${summary.pages} pages")
    }

    fun restoreBackup(uri: Uri) = runBusy("Restoring backup…") {
        val summary = backup.restore(uri)
        _messages.tryEmit("Restored ${summary.documents} documents (${summary.pages} pages)")
        refreshUsage()
    }

    private fun runBusy(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = label
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                _messages.tryEmit(e.message ?: "Backup failed")
            } catch (e: Exception) {
                _messages.tryEmit("The operation could not be completed")
            } finally {
                busy.value = null
            }
        }
    }
}
