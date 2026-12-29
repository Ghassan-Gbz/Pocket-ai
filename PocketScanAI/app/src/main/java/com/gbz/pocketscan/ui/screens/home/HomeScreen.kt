@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gbz.pocketscan.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.LocalContainer
import com.gbz.pocketscan.appViewModel
import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.data.local.FolderEntity
import com.gbz.pocketscan.data.repository.SortOrder
import com.gbz.pocketscan.data.repository.ViewMode
import com.gbz.pocketscan.ui.components.ConfirmDialog
import com.gbz.pocketscan.ui.components.EmptyState
import com.gbz.pocketscan.ui.components.BusyOverlay
import com.gbz.pocketscan.ui.components.FolderPickerDialog
import com.gbz.pocketscan.ui.components.PageImage
import com.gbz.pocketscan.ui.components.TextInputDialog
import com.gbz.pocketscan.ui.components.formatDate
import com.gbz.pocketscan.ui.components.formatSize
import com.gbz.pocketscan.ui.components.pagesLabel
import com.gbz.pocketscan.ui.components.rememberScannerActions
import com.gbz.pocketscan.ui.components.statusBarsPaddingCompat
import com.gbz.pocketscan.ui.components.graphicsScale

private enum class HomeDialog { NONE, NEW_FOLDER, FOLDER_OPTIONS, RENAME_FOLDER, DELETE_FOLDER, MOVE, DELETE_DOCS }

@Composable
fun HomeScreen(
    onOpenDocument: (Long) -> Unit,
    onOpenIdCard: () -> Unit,
    onOpenCutout: () -> Unit
) {
    val container = LocalContainer.current
    val viewModel = appViewModel { HomeViewModel(it.repository, it.preferences) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    var fabExpanded by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf(HomeDialog.NONE) }
    var folderError by remember { mutableStateOf<String?>(null) }
    var folderTarget by remember { mutableStateOf<FolderEntity?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    val scanner = rememberScannerActions(pageLimit = 30) { uris -> viewModel.importUris(uris) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Message -> launch { snackbar.showSnackbar(event.text) }
                is HomeEvent.OpenDocument -> onOpenDocument(event.docId)
            }
        }
    }

    val selectionMode = state.selection.isNotEmpty()
    BackHandler(enabled = selectionMode || fabExpanded) {
        if (fabExpanded) fabExpanded = false else viewModel.clearSelection()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selectionMode) {
                SelectionBar(
                    count = state.selection.size,
                    onClose = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAll,
                    onMove = { dialog = HomeDialog.MOVE },
                    onLock = viewModel::lockSelected,
                    onMerge = viewModel::mergeSelected,
                    onDelete = { dialog = HomeDialog.DELETE_DOCS }
                )
            } else {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    HomeHeader(
                        viewMode = state.settings.viewMode,
                        sortOrder = state.settings.sortOrder,
                        sortMenu = sortMenu,
                        onSortMenu = { sortMenu = it },
                        onToggleView = {
                            viewModel.setViewMode(if (state.settings.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID)
                        },
                        onSort = { viewModel.setSortOrder(it); sortMenu = false }
                    )
                    SearchField(state.query, viewModel::setQuery)
                    FolderRow(
                        folders = state.folders,
                        counts = state.folderCounts,
                        total = state.totalCount,
                        selectedId = state.selectedFolderId,
                        onSelect = viewModel::selectFolder,
                        onAdd = { folderError = null; dialog = HomeDialog.NEW_FOLDER },
                        onLongPress = { folder ->
                            if (!folder.isDefault) { folderTarget = folder; folderError = null; dialog = HomeDialog.FOLDER_OPTIONS }
                        }
                    )
                }
            }
        },
        floatingActionButton = {
            if (!selectionMode) {
                QuickActions(
                    expanded = fabExpanded,
                    onToggle = { fabExpanded = !fabExpanded },
                    actions = listOf(
                        QuickAction("Scan Document", Icons.Filled.DocumentScanner) { fabExpanded = false; scanner.scan() },
                        QuickAction("Import from Gallery", Icons.Filled.Image) { fabExpanded = false; scanner.pickImages() },
                        QuickAction("ID Card Merger", Icons.Filled.CreditCard) { fabExpanded = false; onOpenIdCard() },
                        QuickAction("Background Remover", Icons.Filled.PhotoFilter) { fabExpanded = false; onOpenCutout() }
                    )
                )
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> Unit
                state.documents.isEmpty() -> {
                    if (state.query.isNotBlank()) {
                        EmptyState(Icons.Outlined.SearchOff, "No matches", "Nothing matched \"${state.query.trim()}\". Search looks through titles, notes and scanned text.")
                    } else {
                        EmptyState(
                            Icons.Outlined.Description,
                            if (state.selectedFolderId == null) "No documents yet" else "This folder is empty",
                            "Scan paper documents, import photos, or merge ID cards. Everything stays on your device.",
                            actionLabel = "Scan a document",
                            onAction = scanner.scan
                        )
                    }
                }
                state.settings.viewMode == ViewMode.GRID -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(158.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.documents, key = { it.docId }) { doc ->
                        GridDocumentCard(
                            doc = doc, selected = doc.docId in state.selection,
                            thumbFile = doc.coverThumb?.let { container.storage.pageFile(doc.docId, it) },
                            onClick = { if (selectionMode) viewModel.toggleSelection(doc.docId) else onOpenDocument(doc.docId) },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); viewModel.toggleSelection(doc.docId) }
                        )
                    }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.documents, key = { it.docId }) { doc ->
                        ListDocumentRow(
                            doc = doc, selected = doc.docId in state.selection,
                            thumbFile = doc.coverThumb?.let { container.storage.pageFile(doc.docId, it) },
                            onClick = { if (selectionMode) viewModel.toggleSelection(doc.docId) else onOpenDocument(doc.docId) },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); viewModel.toggleSelection(doc.docId) }
                        )
                    }
                }
            }

            if (fabExpanded) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { fabExpanded = false })
            }
            BusyOverlay(state.busyMessage)
        }
    }

    when (dialog) {
        HomeDialog.NEW_FOLDER -> TextInputDialog(
            title = "New folder", label = "Folder name", confirmLabel = "Create", error = folderError,
            onConfirm = { name -> viewModel.createFolder(name) { err -> folderError = err; if (err == null) dialog = HomeDialog.NONE } },
            onDismiss = { dialog = HomeDialog.NONE }
        )
        HomeDialog.RENAME_FOLDER -> folderTarget?.let { target ->
            TextInputDialog(
                title = "Rename folder", label = "Folder name", initial = target.name, error = folderError,
                onConfirm = { name -> viewModel.renameFolder(target.folderId, name) { err -> folderError = err; if (err == null) dialog = HomeDialog.NONE } },
                onDismiss = { dialog = HomeDialog.NONE }
            )
        }
        HomeDialog.FOLDER_OPTIONS -> folderTarget?.let { target ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { dialog = HomeDialog.NONE },
                title = { Text(target.name) },
                text = { Text("Rename or delete this folder. Deleting a folder keeps its documents.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { dialog = HomeDialog.RENAME_FOLDER }) { Text("Rename") } },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { dialog = HomeDialog.DELETE_FOLDER }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
        HomeDialog.DELETE_FOLDER -> folderTarget?.let { target ->
            ConfirmDialog(
                title = "Delete folder?", message = "\"${target.name}\" will be removed. Its documents are kept and stay available under All.",
                confirmLabel = "Delete", destructive = true,
                onConfirm = { viewModel.deleteFolder(target.folderId); dialog = HomeDialog.NONE },
                onDismiss = { dialog = HomeDialog.NONE }
            )
        }
        HomeDialog.MOVE -> FolderPickerDialog(
            folders = state.folders,
            onPick = { viewModel.moveSelected(it); dialog = HomeDialog.NONE },
            onDismiss = { dialog = HomeDialog.NONE }
        )
        HomeDialog.DELETE_DOCS -> ConfirmDialog(
            title = "Delete ${state.selection.size} document(s)?",
            message = "The pages and their extracted text will be permanently deleted from this device.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = { viewModel.deleteSelected(); dialog = HomeDialog.NONE },
            onDismiss = { dialog = HomeDialog.NONE }
        )
        HomeDialog.NONE -> Unit
    }
}

@Composable
private fun HomeHeader(
    viewMode: ViewMode, sortOrder: SortOrder, sortMenu: Boolean,
    onSortMenu: (Boolean) -> Unit, onToggleView: () -> Unit, onSort: (SortOrder) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp).statusBarsPaddingCompat(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.DocumentScanner, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimary) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("PocketScan AI", style = MaterialTheme.typography.titleLarge)
            Text("Private • Offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onToggleView) {
            Icon(if (viewMode == ViewMode.GRID) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, "Toggle grid or list")
        }
        Box {
            IconButton(onClick = { onSortMenu(true) }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { onSortMenu(false) }) {
                SortOrder.entries.forEach { order ->
                    DropdownMenuItem(
                        text = { Text(order.label, fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal) },
                        onClick = { onSort(order) },
                        trailingIcon = { if (order == sortOrder) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query, onValueChange = onChange,
        placeholder = { Text("Search titles, names, totals, CNIC…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "Clear search") } },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun FolderRow(
    folders: List<FolderEntity>, counts: Map<Long, Int>, total: Int, selectedId: Long?,
    onSelect: (Long?) -> Unit, onAdd: () -> Unit, onLongPress: (FolderEntity) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        item(key = "all") { FolderChip("All", total, selectedId == null, onClick = { onSelect(null) }) }
        items(folders, key = { it.folderId }) { f ->
            FolderChip(f.name, counts[f.folderId] ?: 0, selectedId == f.folderId,
                onClick = { onSelect(f.folderId) }, onLongClick = { onLongPress(f) })
        }
        item(key = "add") {
            Surface(
                onClick = onAdd, shape = RoundedCornerShape(50), color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("Folder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun FolderChip(name: String, count: Int, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(50), color = bg,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clip(RoundedCornerShape(50)).combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int, onClose: () -> Unit, onSelectAll: () -> Unit, onMove: () -> Unit,
    onLock: () -> Unit, onMerge: () -> Unit, onDelete: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().statusBarsPaddingCompat().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Cancel selection") }
            Text("$count selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onSelectAll) { Icon(Icons.Filled.SelectAll, "Select all") }
            IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Move to folder") }
            IconButton(onClick = onLock) { Icon(Icons.Filled.Lock, "Lock to Vault") }
            IconButton(onClick = onMerge, enabled = count >= 1) { Icon(Icons.AutoMirrored.Filled.MergeType, "Merge into new document") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    if (!selected) return
    Box(modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun GridDocumentCard(
    doc: DocumentListItem, selected: Boolean, thumbFile: java.io.File?,
    onClick: () -> Unit, onLongClick: () -> Unit
) {
    val scale by animateFloatAsState(if (selected) 0.95f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "sel")
    Surface(
        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.graphicsScale(scale).clip(RoundedCornerShape(18.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column {
            Box {
                PageImage(thumbFile, Modifier.fillMaxWidth().aspectRatio(0.8f))
                SelectionBadge(selected, Modifier.align(Alignment.TopEnd).padding(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                ) {
                    Text(pagesLabel(doc.pageCount), Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Column(Modifier.padding(12.dp)) {
                Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("${formatDate(doc.createdAt)} • ${formatSize(doc.totalBytes)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ListDocumentRow(
    doc: DocumentListItem, selected: Boolean, thumbFile: java.io.File?,
    onClick: () -> Unit, onLongClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PageImage(thumbFile, Modifier.size(width = 56.dp, height = 70.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("${pagesLabel(doc.pageCount)} • ${formatSize(doc.totalBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatDate(doc.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.Filled.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private data class QuickAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun QuickActions(expanded: Boolean, onToggle: () -> Unit, actions: List<QuickAction>) {
    val rotation by animateFloatAsState(if (expanded) 135f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "fab")
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + scaleIn(spring(Spring.DampingRatioMediumBouncy)) + slideInVertically(spring(Spring.DampingRatioLowBouncy)) { it / 2 },
            exit = fadeOut() + scaleOut() + slideOutVertically { it / 2 }
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.forEach { action ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = action.onClick)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) { Text(action.label, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }
                        Spacer(Modifier.width(12.dp))
                        SmallFloatingActionButton(
                            onClick = action.onClick,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) { Icon(action.icon, action.label) }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onToggle, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(20.dp)
        ) { Icon(Icons.Filled.Add, if (expanded) "Close menu" else "Open quick actions", Modifier.rotate(rotation)) }
    }
}
