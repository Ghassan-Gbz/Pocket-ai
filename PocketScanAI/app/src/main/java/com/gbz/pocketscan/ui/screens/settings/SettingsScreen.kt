@file:OptIn(ExperimentalMaterial3Api::class)

package com.gbz.pocketscan.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.BuildConfig
import com.gbz.pocketscan.data.repository.ThemeMode
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import com.gbz.pocketscan.ui.components.BusyOverlay
import com.gbz.pocketscan.ui.components.ConfirmDialog
import com.gbz.pocketscan.ui.components.PocketCard
import com.gbz.pocketscan.ui.components.formatSize
import com.gbz.pocketscan.ui.components.statusBarsPaddingCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PinDialog { NONE, SET, CHANGE, REMOVE }

@Composable
fun SettingsScreen() {
    val vm = appViewModel { SettingsViewModel(it.preferences, it.storage, it.backup, it.vaultAuth) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val s = state.settings
    val snackbar = remember { SnackbarHostState() }
    var pinDialog by rememberSaveable { mutableStateOf(PinDialog.NONE) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri)
    }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPaddingCompat().navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))

                Section("Appearance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { m ->
                            FilterChip(selected = s.themeMode == m, onClick = { vm.setTheme(m) }, label = { Text(m.label) })
                        }
                    }
                }

                Section("Scanning") {
                    ToggleRow("Automatic OCR", "Recognise text on new scans in the background", s.autoOcr, vm::setAutoOcr)
                }

                Section("PDF defaults") {
                    Text("Quality", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfQuality.entries.forEach { q ->
                            FilterChip(selected = s.pdfQuality == q, onClick = { vm.setQuality(q) }, label = { Text(q.label) })
                        }
                    }
                    Text(
                        "${s.pdfQuality.jpegQuality}% JPEG • up to ${s.pdfQuality.maxDimension}px",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Page size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfPageSize.entries.forEach { p ->
                            FilterChip(selected = s.pdfPageSize == p, onClick = { vm.setPageSize(p) }, label = { Text(p.label) })
                        }
                    }
                }

                Section("Vault") {
                    ToggleRow(
                        "Biometric unlock",
                        if (state.biometricAvailable) "Fingerprint, face or device credential" else "No strong biometrics or screen lock are set up on this device",
                        s.biometricEnabled && state.biometricAvailable, vm::setBiometric, enabled = state.biometricAvailable
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (!s.hasPin) {
                        Text("Optional 4–6 digit PIN, stored as a salted PBKDF2 hash.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { pinDialog = PinDialog.SET }) { Text("Set PIN") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pinDialog = PinDialog.CHANGE }) { Text("Change PIN") }
                            OutlinedButton(onClick = { pinDialog = PinDialog.REMOVE }) { Text("Remove PIN") }
                        }
                    }
                }

                Section("Storage") {
                    val u = state.usage
                    StorageRow("Documents", u?.documentBytes)
                    StorageRow("Thumbnails", u?.thumbnailBytes)
                    StorageRow("Export cache", u?.exportBytes)
                    OutlinedButton(onClick = vm::clearCache) { Text("Clear export cache") }
                }

                Section("Backup") {
                    Text(
                        "A ZIP with your documents, page images, folders and extracted text. Restored documents are always added as new items — nothing is overwritten.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            exportLauncher.launch("PocketScan-backup-$stamp.zip")
                        }) { Text("Export backup") }
                        OutlinedButton(onClick = { confirmRestore = true }) { Text("Restore backup") }
                    }
                }

                Section("About") {
                    Text("PocketScan AI", style = MaterialTheme.typography.titleMedium)
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                    Text("Built by Ghassan Bin Zia", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "100% Offline • Zero Ads • Zero Watermarks • No Data Tracking",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(88.dp))
            }
            BusyOverlay(state.busy)
        }
    }

    if (confirmRestore) {
        ConfirmDialog(
            title = "Restore from backup?",
            message = "Documents from the backup are added next to your existing ones. Existing documents are not changed.",
            confirmLabel = "Choose file",
            onConfirm = {
                confirmRestore = false
                restoreLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            },
            onDismiss = { confirmRestore = false }
        )
    }

    when (pinDialog) {
        PinDialog.SET -> PinFormDialog("Set vault PIN", listOf("New PIN", "Confirm PIN"), { v, report ->
            if (v[0] != v[1]) report("PINs do not match") else vm.setPin(v[0]) { err -> if (err == null) pinDialog = PinDialog.NONE else report(err) }
        }, { pinDialog = PinDialog.NONE })
        PinDialog.CHANGE -> PinFormDialog("Change PIN", listOf("Current PIN", "New PIN", "Confirm new PIN"), { v, report ->
            if (v[1] != v[2]) report("New PINs do not match") else vm.changePin(v[0], v[1]) { err -> if (err == null) pinDialog = PinDialog.NONE else report(err) }
        }, { pinDialog = PinDialog.NONE })
        PinDialog.REMOVE -> PinFormDialog("Remove PIN", listOf("Current PIN"), { v, report ->
            vm.removePin(v[0]) { err -> if (err == null) pinDialog = PinDialog.NONE else report(err) }
        }, { pinDialog = PinDialog.NONE })
        PinDialog.NONE -> Unit
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
        PocketCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun StorageRow(label: String, bytes: Long?) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(bytes?.let { formatSize(it) } ?: "…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PinFormDialog(
    title: String, labels: List<String>,
    onSubmit: (List<String>, (String) -> Unit) -> Unit, onDismiss: () -> Unit
) {
    var values by remember { mutableStateOf(List(labels.size) { "" }) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { i, label ->
                    OutlinedTextField(
                        value = values[i],
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) { values = values.toMutableList().also { l -> l[i] = v }; error = null } },
                        label = { Text(label) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (values.any { it.length < 4 }) error = "Enter 4 to 6 digits in every field"
                else onSubmit(values) { error = it }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
