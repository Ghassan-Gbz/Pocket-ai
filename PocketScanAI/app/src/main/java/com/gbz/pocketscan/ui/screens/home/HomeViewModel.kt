package com.gbz.pocketscan.ui.screens.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.data.local.FolderEntity
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.DocumentSorter
import com.gbz.pocketscan.data.repository.PageSource
import com.gbz.pocketscan.data.repository.PreferencesRepository
import com.gbz.pocketscan.data.repository.SortOrder
import com.gbz.pocketscan.data.repository.ViewMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val folders: List<FolderEntity> = emptyList(),
    val folderCounts: Map<Long, Int> = emptyMap(),
    val totalCount: Int = 0,
    val selectedFolderId: Long? = null,
    val query: String = "",
    val documents: List<DocumentListItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val selection: Set<Long> = emptySet(),
    val busyMessage: String? = null
)

sealed interface HomeEvent {
    data class Message(val text: String) : HomeEvent
    data class OpenDocument(val docId: Long) : HomeEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: DocumentRepository,
    private val prefs: PreferencesRepository
) : ViewModel() {

    private val selectedFolder = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val busy = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private val documents = combine(selectedFolder, query.debounce(250).distinctUntilChanged()) { f, q -> f to q }
        .flatMapLatest { (folder, q) ->
            if (q.isBlank()) repository.observeDocuments(folder, locked = false) else repository.search(q)
        }

    private data class Base(
        val folders: List<FolderEntity>, val counts: Map<Long, Int>, val total: Int,
        val docs: List<DocumentListItem>, val settings: AppSettings
    )

    private val base = combine(
        repository.observeFolders(),
        repository.observeFolderCounts(),
        repository.observeUnlockedCount(),
        documents,
        prefs.settings
    ) { folders, counts, total, docs, settings ->
        Base(folders, counts.associate { it.folderId to it.count }, total, DocumentSorter.sort(docs, settings.sortOrder), settings)
    }

    val uiState: StateFlow<HomeUiState> = combine(base, selection, selectedFolder, query, busy) { b, sel, folder, q, busyMsg ->
        HomeUiState(
            loading = false, folders = b.folders, folderCounts = b.counts, totalCount = b.total,
            selectedFolderId = folder, query = q, documents = b.docs, settings = b.settings,
            selection = sel.intersect(b.docs.map { it.docId }.toSet()), busyMessage = busyMsg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectFolder(id: Long?) { selectedFolder.value = id; selection.value = emptySet() }
    fun setQuery(q: String) { query.value = q }
    fun setViewMode(mode: ViewMode) = viewModelScope.launch { prefs.setViewMode(mode) }
    fun setSortOrder(order: SortOrder) = viewModelScope.launch { prefs.setSortOrder(order) }

    fun toggleSelection(docId: Long) {
        selection.value = selection.value.let { if (docId in it) it - docId else it + docId }
    }
    fun clearSelection() { selection.value = emptySet() }
    fun selectAll() { selection.value = uiState.value.documents.map { it.docId }.toSet() }

    private fun message(text: String) { _events.tryEmit(HomeEvent.Message(text)) }

    fun importUris(uris: List<Uri>, folderId: Long? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy.value = "Importing ${uris.size} page${if (uris.size == 1) "" else "s"}…"
            try {
                val result = repository.createDocument(
                    uris.map { PageSource.FromUri(it) },
                    folderId = folderId ?: selectedFolder.value
                )
                if (result.failed > 0) message("${result.failed} image(s) could not be imported")
                _events.tryEmit(HomeEvent.OpenDocument(result.docId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Import failed")
            } finally {
                busy.value = null
            }
        }
    }

    fun createFolder(name: String, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repository.createFolder(name)) }
    }

    fun renameFolder(id: Long, name: String, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repository.renameFolder(id, name)) }
    }

    fun deleteFolder(id: Long) {
        viewModelScope.launch {
            repository.deleteFolder(id)?.let { message(it) }
            if (selectedFolder.value == id) selectedFolder.value = null
        }
    }

    fun moveSelected(folderId: Long?) = runOnSelection("Moving…") { ids ->
        repository.moveDocuments(ids, folderId); message("Moved ${ids.size} document(s)")
    }

    fun lockSelected() = runOnSelection("Moving to Vault…") { ids ->
        repository.setLocked(ids, true); message("${ids.size} document(s) moved to the Vault")
    }

    fun deleteSelected() = runOnSelection("Deleting…") { ids ->
        repository.deleteDocuments(ids); message("Deleted ${ids.size} document(s)")
    }

    fun mergeSelected() = runOnSelection("Merging…") { ids ->
        // keep the on-screen order
        val ordered = uiState.value.documents.map { it.docId }.filter { it in ids }
        val id = repository.mergeDocuments(ordered, null, selectedFolder.value)
        _events.tryEmit(HomeEvent.OpenDocument(id))
    }

    private fun runOnSelection(label: String, block: suspend (List<Long>) -> Unit) {
        val ids = selection.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            busy.value = label
            try {
                block(ids)
                selection.value = emptySet()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Operation failed")
            } finally {
                busy.value = null
            }
        }
    }
}
