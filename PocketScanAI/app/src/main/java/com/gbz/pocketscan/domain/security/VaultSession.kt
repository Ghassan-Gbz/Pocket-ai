package com.gbz.pocketscan.domain.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory only unlock state of the vault. Never persisted. */
class VaultSession {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    @Volatile
    private var skipNextLock = false

    fun unlock() { _unlocked.value = true }
    fun lock() { _unlocked.value = false }
    val isUnlocked: Boolean get() = _unlocked.value

    /** Called before the app deliberately launches another app (share sheet, print dialog, file picker). */
    fun keepUnlockedForExternalAction() { if (_unlocked.value) skipNextLock = true }

    /** The exception only covers one external round-trip; clear it as soon as the user is back in the app. */
    fun onAppForegrounded() { skipNextLock = false }

    /** Called when the activity stops. Locks unless a deliberate external action just started. */
    fun onAppBackgrounded() {
        if (skipNextLock) { skipNextLock = false } else lock()
    }
}
