package com.gbz.pocketscan.ui.components

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gbz.pocketscan.LocalContainer
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import java.io.File

class ScannerActions(val scan: () -> Unit, val pickImages: () -> Unit)

/**
 * Wires the ML Kit document scanner (SCANNER_MODE_FULL, gallery import, JPEG + PDF output) and the Android
 * Photo Picker. If the scanner module cannot start, a dialog explains why and offers the gallery import instead.
 * Cancelling either screen simply does nothing.
 */
@Composable
fun rememberScannerActions(
    pageLimit: Int = 30,
    onImages: (List<Uri>) -> Unit
): ScannerActions {
    val context = LocalContext.current
    val currentOnImages by rememberUpdatedState(onImages)
    var showFallback by rememberSaveable { mutableStateOf(false) }
    var fallbackReason by rememberSaveable { mutableStateOf("") }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) currentOnImages(listOf(uri))
    }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) currentOnImages(uris)
    }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val uris = scan?.pages?.map { it.imageUri }.orEmpty()
            if (uris.isNotEmpty()) currentOnImages(uris) else Toast.makeText(context, "The scanner returned no pages.", Toast.LENGTH_SHORT).show()
        }
    }

    val pickImages: () -> Unit = {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (pageLimit == 1) singlePicker.launch(request) else multiPicker.launch(request)
    }

    val scan: () -> Unit = {
        val activity = context.findActivity()
        if (activity == null) {
            fallbackReason = "The scanner could not be opened."
            showFallback = true
        } else {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(pageLimit)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener {
                    fallbackReason = "The Google document scanner module is not available on this device yet. " +
                        "It may need to be downloaded or updated through Google Play services (internet required once)."
                    showFallback = true
                }
        }
    }

    if (showFallback) {
        AlertDialog(
            onDismissRequest = { showFallback = false },
            title = { Text("Scanner unavailable") },
            text = { Text("$fallbackReason\n\nYou can still import photos or existing scans from your gallery.") },
            confirmButton = { TextButton(onClick = { showFallback = false; pickImages() }) { Text("Import from Gallery") } },
            dismissButton = { TextButton(onClick = { showFallback = false }) { Text("Close") } }
        )
    }
    return ScannerActions(scan, pickImages)
}

/**
 * Returns a function that saves an exported file for the user: MediaStore (Downloads / Pictures) on API 29+,
 * the Storage Access Framework "create document" dialog on older releases (no storage permission needed either way).
 */
@Composable
fun rememberFileSaver(onResult: (String) -> Unit): (file: File, displayName: String, mime: String, toDownloads: Boolean) -> Unit {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val currentOnResult by rememberUpdatedState(onResult)
    var pending by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val file = pending
        pending = null
        if (uri != null && file != null) {
            scope.launch {
                try {
                    container.shareHelper.copyFileToUri(file, uri)
                    currentOnResult("Saved")
                } catch (e: Exception) {
                    currentOnResult("Could not save the file")
                }
            }
        }
    }
    return { file, displayName, mime, toDownloads ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch {
                try {
                    container.shareHelper.saveToMediaStore(file, displayName, mime, toDownloads)
                    currentOnResult(if (toDownloads) "Saved to Downloads" else "Saved to Pictures/PocketScan AI")
                } catch (e: Exception) {
                    currentOnResult("Could not save the file")
                }
            }
        } else {
            pending = file
            container.vaultSession.keepUnlockedForExternalAction()
            launcher.launch(displayName)
        }
    }
}

fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
