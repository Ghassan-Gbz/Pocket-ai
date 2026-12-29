@file:OptIn(ExperimentalMaterial3Api::class)

package com.gbz.pocketscan.ui.screens.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.domain.security.PinHasher
import com.gbz.pocketscan.ui.components.BusyOverlay
import com.gbz.pocketscan.ui.components.ConfirmDialog
import com.gbz.pocketscan.ui.components.EmptyState
import com.gbz.pocketscan.ui.components.PageImage
import com.gbz.pocketscan.ui.components.SecureWindowEffect
import com.gbz.pocketscan.ui.components.findActivity
import com.gbz.pocketscan.ui.components.formatDate
import com.gbz.pocketscan.ui.components.pagesLabel
import com.gbz.pocketscan.ui.components.statusBarsPaddingCompat

@Composable
fun VaultScreen(onOpenDocument: (Long) -> Unit, onOpenOcr: (Long) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm = appViewModel { VaultViewModel(it.repository, it.preferences, it.vaultAuth, it.vaultSession, it.storage, it.pdfExporter) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showPin by rememberSaveable { mutableStateOf(false) }
    var showCreatePin by rememberSaveable { mutableStateOf(false) }
    var deleteTarget by rememberSaveable { mutableStateOf<Long?>(null) }
    var authMessage by remember { mutableStateOf<String?>(null) }

    val biometricUsable = state.settings.biometricEnabled && vm.isBiometricAvailable()

    SecureWindowEffect(state.unlocked)

    fun promptBiometric() {
        val activity = context.findActivity() as? FragmentActivity ?: return
        vm.authManager().authenticate(
            activity,
            onSuccess = { vm.onBiometricSuccess() },
            onCancelled = { },
            onError = { authMessage = it }
        )
    }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is VaultEvent.Message -> launch { snackbar.showSnackbar(event.text) }
                is VaultEvent.SharePdf -> container.shareHelper.shareFile(context, event.file, "application/pdf", "Share PDF")
            }
        }
    }
    LaunchedEffect(state.unlocked, biometricUsable) {
        if (!state.unlocked && biometricUsable) promptBiometric()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!state.unlocked) {
                LockedContent(
                    biometricUsable = biometricUsable, hasPin = state.hasPin, message = authMessage,
                    onBiometric = ::promptBiometric,
                    onPin = { showPin = true },
                    onCreatePin = { showCreatePin = true }
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().statusBarsPaddingCompat().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Vault", style = MaterialTheme.typography.headlineSmall)
                            Text("Hidden from lists and search", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = vm::lock) {
                            Icon(Icons.Filled.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Lock now")
                        }
                    }
                    if (state.documents.isEmpty()) {
                        EmptyState(
                            Icons.Filled.LockOpen, "Your vault is empty",
                            "Long-press documents on the Documents tab and choose Lock to Vault. Locked documents disappear from normal lists and search."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.documents, key = { it.docId }) { doc ->
                                VaultRow(
                                    doc = doc,
                                    thumb = doc.coverThumb?.let { container.storage.pageFile(doc.docId, it) },
                                    onOpen = { onOpenDocument(doc.docId) },
                                    onOcr = { onOpenOcr(doc.docId) },
                                    onExport = { vm.exportPdf(doc.docId) },
                                    onRestore = { vm.restore(listOf(doc.docId)) },
                                    onDelete = { deleteTarget = doc.docId }
                                )
                            }
                        }
                    }
                }
            }
            BusyOverlay(state.busy)
        }
    }

    if (showPin) {
        PinEntryDialog(
            title = "Enter PIN",
            onSubmit = { pin, report ->
                vm.verifyPin(pin) { result ->
                    when (result) {
                        PinResult.Success -> showPin = false
                        is PinResult.Wrong -> report("Wrong PIN. ${result.attemptsLeft} attempt(s) left.")
                        is PinResult.LockedOut -> report("Too many attempts. Try again in ${result.seconds}s.")
                    }
                }
            },
            onDismiss = { showPin = false }
        )
    }
    if (showCreatePin) {
        PinEntryDialog(
            title = "Create a vault PIN (4–6 digits)",
            onSubmit = { pin, report -> vm.createPin(pin) { err -> if (err == null) showCreatePin = false else report(err) } },
            onDismiss = { showCreatePin = false }
        )
    }
    deleteTarget?.let { id ->
        ConfirmDialog(
            title = "Delete document?", message = "This document will be permanently deleted from your vault.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = { vm.delete(listOf(id)); deleteTarget = null }, onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun LockedContent(
    biometricUsable: Boolean, hasPin: Boolean, message: String?,
    onBiometric: () -> Unit, onPin: () -> Unit, onCreatePin: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(24.dp))
        Text("Vault is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            if (biometricUsable || hasPin) "Verify it's you to open your private documents."
            else "Protect your private documents with a PIN. Biometric unlock is not set up on this device.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(28.dp))
        if (biometricUsable) {
            Button(onClick = onBiometric, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Unlock with biometrics")
            }
            Spacer(Modifier.height(12.dp))
        }
        if (hasPin) {
            if (biometricUsable) {
                OutlinedButton(onClick = onPin, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Pin, null); Spacer(Modifier.width(8.dp)); Text("Use PIN")
                }
            } else {
                Button(onClick = onPin, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Pin, null); Spacer(Modifier.width(8.dp)); Text("Enter PIN")
                }
            }
        } else if (!biometricUsable) {
            Button(onClick = onCreatePin, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Pin, null); Spacer(Modifier.width(8.dp)); Text("Create PIN")
            }
        }
    }
}

@Composable
private fun PinEntryDialog(title: String, onSubmit: (String, (String) -> Unit) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pin, onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) { pin = v; error = null } },
                singleLine = true, label = { Text("PIN") }, isError = error != null,
                supportingText = error?.let { { Text(it) } },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (!PinHasher.isValidPin(pin)) error = "Enter 4 to 6 digits"
                else onSubmit(pin) { msg -> error = msg; pin = "" }
            }) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun VaultRow(
    doc: DocumentListItem, thumb: java.io.File?,
    onOpen: () -> Unit, onOcr: () -> Unit, onExport: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PageImage(thumb, Modifier.size(width = 52.dp, height = 66.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pagesLabel(doc.pageCount)} • ${formatDate(doc.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onOcr) { Icon(Icons.AutoMirrored.Filled.TextSnippet, "Text / OCR") }
                IconButton(onClick = onExport) { Icon(Icons.Filled.PictureAsPdf, "Export PDF") }
                IconButton(onClick = onRestore) { Icon(Icons.Filled.Restore, "Restore to Documents") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
