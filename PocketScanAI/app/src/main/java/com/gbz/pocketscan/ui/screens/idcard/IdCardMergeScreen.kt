@file:OptIn(ExperimentalMaterial3Api::class)

package com.gbz.pocketscan.ui.screens.idcard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.domain.export.IdCardMerger
import com.gbz.pocketscan.ui.components.BusyOverlay
import com.gbz.pocketscan.ui.components.PocketCard
import com.gbz.pocketscan.ui.components.rememberFileSaver
import com.gbz.pocketscan.ui.components.rememberScannerActions
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun IdCardMergeScreen(onBack: () -> Unit, onOpenDocument: (Long) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm = appViewModel { IdCardMergeViewModel(it.repository, it.storage, it.pdfExporter) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saver = rememberFileSaver { text -> scope.launch { snackbar.showSnackbar(text) } }

    val frontActions = rememberScannerActions(pageLimit = 1) { vm.setFront(it.first()) }
    val backActions = rememberScannerActions(pageLimit = 1) { vm.setBack(it.first()) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is IdCardEvent.Message -> launch { snackbar.showSnackbar(event.text) }
                is IdCardEvent.ShareFile -> container.shareHelper.shareFile(context, event.file, event.mime, "Share ID card")
                is IdCardEvent.SaveFile -> saver(event.file, event.file.name, event.mime, event.mime == "application/pdf")
                is IdCardEvent.Print -> container.shareHelper.printBitmap(context, event.bitmap, "ID Card")
                is IdCardEvent.Saved -> onOpenDocument(event.docId)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = { Text("ID Card Merger") }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Put the front and back of a CNIC or any ID card on one A4 page. Cards keep their proportions.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardSlot("1", "Front side", state.front != null, state.step == 1, Modifier.weight(1f),
                        onScan = frontActions.scan, onGallery = frontActions.pickImages, bitmap = state.front)
                    CardSlot("2", "Back side", state.back != null, state.step == 2, Modifier.weight(1f),
                        onScan = backActions.scan, onGallery = backActions.pickImages, bitmap = state.back)
                }

                PocketCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("A4 preview", style = MaterialTheme.typography.titleSmall, modifier = Modifier.align(Alignment.Start))
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier.fillMaxWidth(0.72f).aspectRatio(IdCardMerger.PAGE_WIDTH_MM / IdCardMerger.PAGE_HEIGHT_MM)
                                .clip(RoundedCornerShape(4.dp)).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            val preview = state.preview
                            if (preview != null) {
                                Image(preview.asImageBitmap(), "Merged A4 page preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            } else {
                                Text("Add both sides to see the page", color = Color.Gray, style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp))
                            }
                        }
                    }
                }

                PocketCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Card size: ${(state.options.cardWidthFraction * 100).roundToInt()}% of page width", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = state.options.cardWidthFraction, onValueChange = { vm.updateOptions(state.options.copy(cardWidthFraction = it)) },
                            valueRange = 0.35f..0.9f
                        )
                        Text("Spacing between cards: ${state.options.gapMm.roundToInt()} mm", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = state.options.gapMm, onValueChange = { vm.updateOptions(state.options.copy(gapMm = it)) },
                            valueRange = 0f..40f
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Subtle border guides", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Switch(checked = state.options.showGuides, onCheckedChange = { vm.updateOptions(state.options.copy(showGuides = it)) })
                        }
                    }
                }

                Button(onClick = vm::saveToDocuments, enabled = state.ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Save, null); Spacer(Modifier.width(8.dp)); Text("Save to IDs & CNIC")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = vm::shareJpeg, enabled = state.ready, modifier = Modifier.weight(1f)) { Text("Share JPEG") }
                    OutlinedButton(onClick = vm::sharePdf, enabled = state.ready, modifier = Modifier.weight(1f)) { Text("Share PDF") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = vm::saveJpeg, enabled = state.ready, modifier = Modifier.weight(1f)) { Text("Save JPEG") }
                    OutlinedButton(onClick = vm::savePdf, enabled = state.ready, modifier = Modifier.weight(1f)) { Text("Save PDF") }
                }
                OutlinedButton(onClick = vm::print, enabled = state.ready, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Print, null); Spacer(Modifier.width(8.dp)); Text("Print")
                }
                Spacer(Modifier.height(24.dp))
            }
            BusyOverlay(state.busy)
        }
    }
}

@Composable
private fun CardSlot(
    number: String, title: String, done: Boolean, active: Boolean, modifier: Modifier,
    onScan: () -> Unit, onGallery: () -> Unit, bitmap: android.graphics.Bitmap?
) {
    Surface(
        modifier = modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    else Text(number, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.586f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) Image(bitmap.asImageBitmap(), title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Icon(Icons.Filled.Image, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onScan) { Icon(Icons.Filled.DocumentScanner, "Scan $title") }
                IconButton(onClick = onGallery) { Icon(Icons.Filled.Image, "Import $title from gallery") }
            }
        }
    }
}
