@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gbz.pocketscan.ui.screens.ocr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.OcrStatus
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.ui.components.EmptyState
import com.gbz.pocketscan.ui.components.LoadingBlock
import com.gbz.pocketscan.ui.components.SecureWindowEffect
import com.gbz.pocketscan.ui.components.rememberFileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class OcrUiState(val loaded: Boolean = false, val document: DocumentEntity? = null, val pages: List<PageEntity> = emptyList())

class OcrTextViewModel(
    private val docId: Long,
    private val repository: DocumentRepository,
    private val storage: StorageManager
) : ViewModel() {

    val uiState: StateFlow<OcrUiState> = combine(repository.observeDocument(docId), repository.observePages(docId)) { d, p ->
        OcrUiState(true, d, p)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OcrUiState())

    fun runAll(force: Boolean) { repository.enqueueOcr(docId, force = force) }
    fun runPage(pageId: Long) { repository.enqueueOcr(docId, force = true, pageId = pageId) }
    fun saveText(pageId: Long, text: String) { viewModelScope.launch { repository.savePageText(docId, pageId, text) } }

    suspend fun writeTxt(title: String, text: String): File = withContext(Dispatchers.IO) {
        storage.newExportFile(title, "txt").also { it.writeText(text, Charsets.UTF_8) }
    }
}

@Composable
fun OcrTextScreen(docId: Long, onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm = appViewModel { OcrTextViewModel(docId, it.repository, it.storage) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val vaultUnlocked by container.vaultSession.unlocked.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saver = rememberFileSaver { text -> scope.launch { snackbar.showSnackbar(text) } }

    val doc = state.document
    val pages = state.pages
    val pagerState = rememberPagerState { pages.size }
    val combined = pages.map { it.ocrText.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

    SecureWindowEffect(doc?.isLocked == true)
    LaunchedEffect(doc?.isLocked, vaultUnlocked) { if (doc?.isLocked == true && !vaultUnlocked) onBack() }
    LaunchedEffect(state.loaded, doc) { if (state.loaded && doc == null) onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = { Text("Extracted text", style = MaterialTheme.typography.titleMedium) },
                actions = {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(combined))
                        scope.launch { snackbar.showSnackbar("Copied ${combined.length} characters") }
                    }, enabled = combined.isNotEmpty()) { Icon(Icons.Filled.ContentCopy, "Copy all text") }
                    IconButton(onClick = { container.shareHelper.shareText(context, combined) }, enabled = combined.isNotEmpty()) {
                        Icon(Icons.Filled.Share, "Share text")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val file = vm.writeTxt(doc?.title ?: "PocketScan", combined)
                            saver(file, file.name, "text/plain", true)
                        }
                    }, enabled = combined.isNotEmpty()) { Icon(Icons.Filled.FileDownload, "Export as TXT") }
                    IconButton(onClick = {
                        vm.runAll(force = true)
                        scope.launch { snackbar.showSnackbar("Re-running text recognition…") }
                    }) { Icon(Icons.Filled.Refresh, "Re-run OCR") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.loaded -> LoadingBlock()
                pages.isEmpty() -> EmptyState(Icons.Filled.Refresh, "No pages", "This document has no pages.")
                else -> {
                    if (pages.size > 1) {
                        ScrollableTabRow(
                            selectedTabIndex = pagerState.currentPage.coerceIn(0, pages.lastIndex),
                            edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background
                        ) {
                            pages.forEachIndexed { index, page ->
                                Tab(
                                    selected = pagerState.currentPage == index,
                                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                                    text = { Text("Page ${index + 1}${if (page.ocrStatus == OcrStatus.RUNNING) " …" else ""}") }
                                )
                            }
                        }
                    }
                    HorizontalPager(pagerState, Modifier.fillMaxSize(), key = { pages.getOrNull(it)?.pageId ?: it }) { index ->
                        PageTextEditor(
                            page = pages[index], number = index + 1,
                            onSave = { text -> vm.saveText(pages[index].pageId, text); scope.launch { snackbar.showSnackbar("Text saved") } },
                            onRun = { vm.runPage(pages[index].pageId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTextEditor(page: PageEntity, number: Int, onSave: (String) -> Unit, onRun: () -> Unit) {
    var text by remember(page.pageId, page.ocrText) { mutableStateOf(page.ocrText) }
    val dirty = text != page.ocrText
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (label, color) = when (page.ocrStatus) {
                OcrStatus.RUNNING -> "Recognising text…" to MaterialTheme.colorScheme.secondary
                OcrStatus.DONE -> (if (page.ocrText.isBlank()) "No text found on page $number" else "Page $number • ${page.ocrText.length} characters") to MaterialTheme.colorScheme.primary
                OcrStatus.FAILED -> "Recognition failed" to MaterialTheme.colorScheme.error
                else -> "Not recognised yet" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            if (page.ocrStatus == OcrStatus.RUNNING) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Recognised text appears here. You can edit it freely.") },
                minLines = 12
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onRun, enabled = page.ocrStatus != OcrStatus.RUNNING, modifier = Modifier.weight(1f)) {
                Text(if (page.ocrStatus == OcrStatus.DONE) "Re-run page" else "Run OCR")
            }
            Button(onClick = { onSave(text) }, enabled = dirty, modifier = Modifier.weight(1f)) { Text("Save edits") }
        }
    }
}
