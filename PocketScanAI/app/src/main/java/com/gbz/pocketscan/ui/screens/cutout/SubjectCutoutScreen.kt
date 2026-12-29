@file:OptIn(ExperimentalMaterial3Api::class)

package com.gbz.pocketscan.ui.screens.cutout

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.ui.components.EmptyState
import com.gbz.pocketscan.ui.components.rememberFileSaver
import kotlinx.coroutines.launch

@Composable
fun SubjectCutoutScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm = appViewModel { SubjectCutoutViewModel(it.cutout, it.storage) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saver = rememberFileSaver { text -> scope.launch { snackbar.showSnackbar(text) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pick(uri)
    }
    val launchPicker = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is CutoutEvent.Message -> launch { snackbar.showSnackbar(event.text) }
                is CutoutEvent.ShareFile -> container.shareHelper.shareFile(context, event.file, "image/png", "Share cutout")
                is CutoutEvent.SaveFile -> saver(event.file, event.file.name, "image/png", false)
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
                title = { Text("Background Remover") }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.stage == CutoutStage.IDLE && state.source == null) {
                EmptyState(
                    Icons.Filled.PhotoFilter, "Remove a background",
                    "Pick a photo and PocketScan AI separates the subject on your device. The first use may download a small module from Google Play services.",
                    actionLabel = "Choose photo", onAction = launchPicker
                )
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val shown = if (state.showOriginal) state.source else (state.preview ?: state.source)
                    val ratio = shown?.let { it.width.toFloat() / it.height } ?: 1f
                    Surface(
                        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            Modifier.padding(12.dp).fillMaxWidth().aspectRatio(ratio.coerceIn(0.4f, 2.5f)).clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (!state.showOriginal && state.stage == CutoutStage.DONE && state.background == CutoutBackground.TRANSPARENT)
                                        Modifier.drawBehind { drawCheckerboard() } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (shown != null) Image(shown.asImageBitmap(), "Preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            if (state.stage == CutoutStage.CHECKING || state.stage == CutoutStage.DOWNLOADING || state.stage == CutoutStage.PROCESSING) {
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            when (state.stage) {
                                                CutoutStage.CHECKING -> "Checking the segmentation module…"
                                                CutoutStage.DOWNLOADING -> "Downloading the module (first use only)…"
                                                else -> "Removing background…"
                                            },
                                            color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.stage == CutoutStage.ERROR) {
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Column(Modifier.padding(16.dp)) {
                                Text(state.error ?: "Something went wrong", color = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = vm::retry, enabled = state.source != null) { Text("Retry") }
                            }
                        }
                    }

                    if (state.stage == CutoutStage.DONE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !state.showOriginal, onClick = { vm.setShowOriginal(false) }, label = { Text("Result") })
                            FilterChip(selected = state.showOriginal, onClick = { vm.setShowOriginal(true) }, label = { Text("Original") })
                        }
                        Text("Background", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            CutoutBackground.entries.forEach { bg ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { vm.setBackground(bg) }.padding(4.dp)) {
                                    Box(
                                        Modifier.size(44.dp).clip(CircleShape)
                                            .then(
                                                if (bg.color == null) Modifier.drawBehind { drawCheckerboard() }
                                                else Modifier.background(Color(bg.color))
                                            )
                                            .border(
                                                if (bg == state.background) 3.dp else 1.dp,
                                                if (bg == state.background) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                CircleShape
                                            )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(bg.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = vm::save, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("Save to Gallery") }
                            OutlinedButton(onClick = vm::share, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("Share PNG") }
                        }
                    }
                    OutlinedButton(onClick = launchPicker, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("Choose another photo")
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckerboard() {
    val cell = 14.dp.toPx()
    val light = Color(0xFFF1F1F1)
    val dark = Color(0xFFC9C9C9)
    drawRect(light)
    val cols = (size.width / cell).toInt() + 1
    val rows = (size.height / cell).toInt() + 1
    for (r in 0 until rows) for (c in 0 until cols) {
        if ((r + c) % 2 == 1) drawRect(dark, Offset(c * cell, r * cell), Size(cell, cell))
    }
}
