@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gbz.pocketscan.ui.screens.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Filter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.data.local.DocumentEntity
import com.gbz.pocketscan.data.local.PageEntity
import com.gbz.pocketscan.domain.export.ImageFilters
import com.gbz.pocketscan.domain.export.PdfExporter
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import com.gbz.pocketscan.domain.export.ScanFilter
import com.gbz.pocketscan.ui.components.BusyOverlay
import com.gbz.pocketscan.ui.components.ConfirmDialog
import com.gbz.pocketscan.ui.components.FolderPickerDialog
import com.gbz.pocketscan.ui.components.LoadingBlock
import com.gbz.pocketscan.ui.components.PageImage
import com.gbz.pocketscan.ui.components.SecureWindowEffect
import com.gbz.pocketscan.ui.components.TextInputDialog
import com.gbz.pocketscan.ui.components.ZoomableImage
import com.gbz.pocketscan.ui.components.formatSize
import com.gbz.pocketscan.ui.components.pagesLabel
import com.gbz.pocketscan.ui.components.rememberFileSaver
import com.gbz.pocketscan.ui.components.rememberScannerActions
import kotlinx.coroutines.launch

private enum class ViewerDialog { NONE, RENAME, NOTES, MOVE, DELETE_DOC, EXPORT, DELETE_PAGE }

private fun ScanFilter.toComposeFilter(): ColorFilter? =
    if (this == ScanFilter.ORIGINAL) null
    else ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(ImageFilters.colorMatrix(this).array))

@Composable
fun DocumentViewerScreen(docId: Long, onBack: () -> Unit, onOpenOcr: (Long) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vm = appViewModel { DocumentViewerViewModel(docId, it.repository, it.preferences, it.storage, it.pdfExporter) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val vaultUnlocked by container.vaultSession.unlocked.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val doc = state.document
    val pages = state.pages
    val pagerState = rememberPagerState { pages.size }
    val currentPage: PageEntity? = pages.getOrNull(pagerState.currentPage)

    var dialog by rememberSaveable { mutableStateOf(ViewerDialog.NONE) }
    var menu by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showPages by rememberSaveable { mutableStateOf(false) }
    var previews by remember { mutableStateOf<Map<Long, ScanFilter>>(emptyMap()) }
    var exportQuality by rememberSaveable { mutableStateOf<PdfQuality?>(null) }
    var exportSize by rememberSaveable { mutableStateOf<PdfPageSize?>(null) }

    SecureWindowEffect(doc?.isLocked == true)

    // A document that lives in the vault can only be viewed while the vault session is unlocked.
    LaunchedEffect(doc?.isLocked, vaultUnlocked) { if (doc?.isLocked == true && !vaultUnlocked) onBack() }
    LaunchedEffect(state.loaded, doc) { if (state.loaded && doc == null) onBack() }

    val saver = rememberFileSaver { text -> scope.launch { snackbar.showSnackbar(text) } }
    val scanner = rememberScannerActions(pageLimit = 30) { uris -> vm.addPages(uris) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is ViewerEvent.Message -> launch { snackbar.showSnackbar(event.text) }
                ViewerEvent.DocumentDeleted -> onBack()
                is ViewerEvent.ImagesReady -> container.shareHelper.shareFiles(context, event.files, "image/jpeg", "Share pages")
                is ViewerEvent.PdfReady -> {
                    val result = event.result
                    when (event.action) {
                        ExportAction.SHARE -> container.shareHelper.shareFile(context, result.file, "application/pdf", "Share PDF")
                        ExportAction.SAVE -> saver(result.file, result.file.name, "application/pdf", true)
                        ExportAction.PRINT -> container.shareHelper.printPdf(context, result.file, event.name)
                    }
                    launch { snackbar.showSnackbar("PDF ready • ${result.pageCount} pages • ${PdfExporter.formatSize(result.sizeBytes)}") }
                }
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
                title = {
                    Column(Modifier.clickable { dialog = ViewerDialog.RENAME }) {
                        Text(doc?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        if (pages.isNotEmpty()) {
                            Text(
                                "Page ${pagerState.currentPage + 1} of ${pages.size} • ${formatSize(doc?.totalBytes ?: 0)}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { exportQuality = null; dialog = ViewerDialog.EXPORT }, enabled = pages.isNotEmpty()) {
                        Icon(Icons.Filled.PictureAsPdf, "Export PDF")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MenuItem("Rename", Icons.Filled.Edit) { menu = false; dialog = ViewerDialog.RENAME }
                            MenuItem("Notes", Icons.AutoMirrored.Filled.StickyNote2) { menu = false; dialog = ViewerDialog.NOTES }
                            MenuItem("Move to folder", Icons.AutoMirrored.Filled.DriveFileMove) { menu = false; dialog = ViewerDialog.MOVE }
                            MenuItem("Scan more pages", Icons.Filled.DocumentScanner) { menu = false; scanner.scan() }
                            MenuItem("Add from gallery", Icons.Filled.AddPhotoAlternate) { menu = false; scanner.pickImages() }
                            if (doc?.isLocked == true) {
                                MenuItem("Restore to Documents", Icons.Filled.Lock) { menu = false; vm.setLocked(false) }
                            } else {
                                MenuItem("Lock to Vault", Icons.Filled.Lock) { menu = false; vm.setLocked(true) }
                            }
                            MenuItem("Delete this page", Icons.Filled.Delete) { menu = false; dialog = ViewerDialog.DELETE_PAGE }
                            MenuItem("Delete document", Icons.Filled.Delete) { menu = false; dialog = ViewerDialog.DELETE_DOC }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                if (showFilters && currentPage != null) {
                    FilterBar(
                        page = currentPage,
                        docId = docId,
                        selected = previews[currentPage.pageId] ?: ScanFilter.ORIGINAL,
                        onSelect = { f -> previews = previews + (currentPage.pageId to f) },
                        onApply = { f ->
                            vm.applyFilter(currentPage.pageId, f)
                            previews = previews - currentPage.pageId
                            showFilters = false
                        }
                    )
                }
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ToolButton(Icons.AutoMirrored.Filled.RotateRight, "Rotate", pages.isNotEmpty()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentPage?.let { vm.rotate(it.pageId, 90f) }
                    }
                    ToolButton(Icons.Filled.Filter, "Filters", pages.isNotEmpty()) { showFilters = !showFilters }
                    ToolButton(Icons.AutoMirrored.Filled.TextSnippet, "Text", pages.isNotEmpty()) { onOpenOcr(docId) }
                    ToolButton(Icons.Filled.ViewModule, "Pages", pages.isNotEmpty()) { showPages = true }
                    ToolButton(Icons.Filled.Share, "Share", pages.isNotEmpty()) { vm.prepareImages(currentPage?.pageId) }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!state.loaded || pages.isEmpty()) {
                LoadingBlock()
            } else {
                HorizontalPager(
                    state = pagerState,
                    key = { index -> pages.getOrNull(index)?.pageId ?: index },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { index ->
                    val page = pages[index]
                    ZoomableImage(
                        file = container.storage.pageFile(docId, page.fileName),
                        colorFilter = (previews[page.pageId] ?: ScanFilter.ORIGINAL).toComposeFilter(),
                        contentDescription = "Page ${index + 1}"
                    )
                }
            }
            BusyOverlay(state.busy)
        }
    }

    if (showPages) {
        ModalBottomSheet(onDismissRequest = { showPages = false }) {
            Text("Pages", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(Modifier.navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                itemsIndexed(pages, key = { _, p -> p.pageId }) { index, page ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PageImage(
                            container.storage.pageFile(docId, page.thumbName),
                            Modifier.size(width = 48.dp, height = 62.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                showPages = false
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Text("Page ${index + 1}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { vm.movePage(page.pageId, -1) }, enabled = index > 0) { Icon(Icons.Filled.ArrowUpward, "Move up") }
                        IconButton(onClick = { vm.movePage(page.pageId, 1) }, enabled = index < pages.lastIndex) { Icon(Icons.Filled.ArrowDownward, "Move down") }
                        IconButton(onClick = { vm.deletePage(page.pageId) }) { Icon(Icons.Filled.Delete, "Delete page", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    when (dialog) {
        ViewerDialog.RENAME -> TextInputDialog(
            title = "Rename document", label = "Title", initial = doc?.title.orEmpty(),
            onConfirm = { vm.rename(it); dialog = ViewerDialog.NONE }, onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.NOTES -> TextInputDialog(
            title = "Notes", label = "Searchable notes", initial = doc?.notes.orEmpty(), singleLine = false,
            onConfirm = { vm.saveNotes(it); dialog = ViewerDialog.NONE }, onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.MOVE -> FolderPickerDialog(
            folders = state.folders,
            onPick = { vm.move(it); dialog = ViewerDialog.NONE },
            onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.DELETE_DOC -> ConfirmDialog(
            title = "Delete document?", message = "All pages and extracted text will be permanently deleted.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = { dialog = ViewerDialog.NONE; vm.deleteDocument() }, onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.DELETE_PAGE -> ConfirmDialog(
            title = "Delete page ${pagerState.currentPage + 1}?",
            message = if (pages.size == 1) "This is the last page, so the whole document will be deleted." else "This page will be permanently deleted.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = { dialog = ViewerDialog.NONE; currentPage?.let { vm.deletePage(it.pageId) } },
            onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.EXPORT -> ExportDialog(
            quality = exportQuality ?: state.settings.pdfQuality,
            size = exportSize ?: state.settings.pdfPageSize,
            onQuality = { exportQuality = it },
            onSize = { exportSize = it },
            onAction = { action ->
                dialog = ViewerDialog.NONE
                vm.exportPdf(exportQuality ?: state.settings.pdfQuality, exportSize ?: state.settings.pdfPageSize, action)
            },
            onDismiss = { dialog = ViewerDialog.NONE }
        )
        ViewerDialog.NONE -> Unit
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FilterBar(page: PageEntity, docId: Long, selected: ScanFilter, onSelect: (ScanFilter) -> Unit, onApply: (ScanFilter) -> Unit) {
    val container = LocalContainer.current
    Column(Modifier.padding(top = 10.dp)) {
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ScanFilter.entries.toList(), key = { it.name }) { filter ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onSelect(filter) }.padding(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (filter == selected) 2.dp else 1.dp, if (filter == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        PageImage(
                            container.storage.pageFile(docId, page.thumbName),
                            Modifier.size(56.dp, 72.dp),
                            colorFilter = filter.toComposeFilter()
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(filter.label, style = MaterialTheme.typography.labelSmall,
                        color = if (filter == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (selected != ScanFilter.ORIGINAL) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onSelect(ScanFilter.ORIGINAL) }) { Text("Reset") }
                Button(onClick = { onApply(selected) }) { Text("Apply ${selected.label}") }
            }
        } else {
            Text(
                "Previews are non-destructive until you tap Apply.", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ExportDialog(
    quality: PdfQuality, size: PdfPageSize,
    onQuality: (PdfQuality) -> Unit, onSize: (PdfPageSize) -> Unit,
    onAction: (ExportAction) -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export as PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quality", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfQuality.entries.forEach { q ->
                        FilterChip(selected = q == quality, onClick = { onQuality(q) }, label = { Text(q.label, maxLines = 1) })
                    }
                }
                Text("Page size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSize.entries.forEach { s ->
                        FilterChip(selected = s == size, onClick = { onSize(s) }, label = { Text(if (s == PdfPageSize.FIT_TO_IMAGE) "Fit" else s.label, maxLines = 1) })
                    }
                }
                Spacer(Modifier.height(4.dp))
                Button(onClick = { onAction(ExportAction.SHARE) }, modifier = Modifier.fillMaxWidth()) { Text("Share PDF") }
                OutlinedButton(onClick = { onAction(ExportAction.SAVE) }, modifier = Modifier.fillMaxWidth()) { Text("Save to Downloads") }
                OutlinedButton(onClick = { onAction(ExportAction.PRINT) }, modifier = Modifier.fillMaxWidth()) { Text("Print") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
