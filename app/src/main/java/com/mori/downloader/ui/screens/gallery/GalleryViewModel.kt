package com.mori.downloader.ui.screens.gallery

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.GallerySubTab
import com.mori.downloader.data.model.LocalMediaFolderItem
import com.mori.downloader.data.model.LocalSavedFile
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.data.model.PlaylistUiItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class GallerySort(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    NAME("Nama (A-Z)"),
    LARGEST("Terbesar"),
    SMALLEST("Terkecil"),
}

class GalleryViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val container = (application as MoriApplication).container
    private val storageHelper = container.mediaStorageHelper
    private val historyRepo = container.historyRepository
    private val settingsRepo = container.settingsRepository
    private val soundHaptic = container.soundAndHapticHelper
    private val playlistAndFolderRepo = container.playlistAndFolderRepository
    private val mediaToolsEngine = container.mediaToolsEngine
    val playerController = container.playerController

    private val _rawMedia = MutableStateFlow<List<GalleryMediaItem>>(emptyList())
    private val _selectedSubTab = MutableStateFlow(GallerySubTab.SEMUA)
    private val _selectedFolderUri = MutableStateFlow<String?>(null)
    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    private val _selectedCategory = MutableStateFlow<MediaCategory?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _sortMode = MutableStateFlow(GallerySort.NEWEST)
    private val _isLoading = MutableStateFlow(false)
    private val _staticViewerItem = MutableStateFlow<GalleryMediaItem?>(null)

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    val selectedSubTab: StateFlow<GallerySubTab> = _selectedSubTab.asStateFlow()
    val selectedFolderUri: StateFlow<String?> = _selectedFolderUri.asStateFlow()
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()
    val selectedCategory: StateFlow<MediaCategory?> = _selectedCategory.asStateFlow()
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    val sortMode: StateFlow<GallerySort> = _sortMode.asStateFlow()
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val staticViewerItem: StateFlow<GalleryMediaItem?> = _staticViewerItem.asStateFlow()

    val safFolders: StateFlow<List<LocalMediaFolderItem>> = combine(
        playlistAndFolderRepo.foldersFlow,
        _rawMedia,
    ) { folders, media ->
        folders.map { f ->
            LocalMediaFolderItem(
                treeUri = f.treeUri,
                displayName = f.displayName,
                addedAt = f.addedAt,
                fileCount = media.count { it.folderUri == f.treeUri },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistUiItem>> = combine(
        playlistAndFolderRepo.playlistsFlow,
        playlistAndFolderRepo.allTracksFlow,
    ) { pls, tracks ->
        pls.map { pl ->
            PlaylistUiItem(
                id = pl.id,
                name = pl.name,
                trackCount = tracks.count { it.playlistId == pl.id },
                createdAt = pl.createdAt,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredMedia: StateFlow<List<GalleryMediaItem>> = combine(
        _rawMedia,
        historyRepo.historyFlow,
        playlistAndFolderRepo.allTracksFlow,
        _selectedSubTab,
        _selectedFolderUri,
    ) { media, history, tracks, subTab, folderUri ->
        val favKeys = history.filter { it.favorite }.flatMap { item ->
            buildList {
                add(item.cleanUrlKey)
                item.localUri?.let { add(it) }
                item.localFiles.forEach {
                    add(it.uri)
                    if (it.path.isNotBlank()) add(it.path)
                }
            }
        }.toSet()

        val synced = media.map { item ->
            val isFav = item.uriString in favKeys || item.displayPath in favKeys || item.isFavorite
            item.copy(isFavorite = isFav)
        }

        when (subTab) {
            GallerySubTab.SEMUA -> synced
            GallerySubTab.UNDUHAN -> synced.filter { it.sourceTag == "Unduhan Alisa" }
            GallerySubTab.FOLDER_PERANGKAT -> {
                val deviceOnly = synced.filter { it.sourceTag == "Folder Perangkat" }
                if (folderUri != null) deviceOnly.filter { it.folderUri == folderUri } else deviceOnly
            }
            GallerySubTab.PLAYLIST -> {
                val activePlId = _selectedPlaylistId.value
                val targetTracks = if (activePlId != null) tracks.filter { it.playlistId == activePlId } else tracks
                val byUri = synced.associateBy { it.uriString }
                targetTracks.map { tr ->
                    byUri[tr.uriString] ?: GalleryMediaItem(
                        id = "pl_${tr.playlistId}_${tr.uriString}",
                        uriString = tr.uriString,
                        name = tr.title,
                        displayPath = tr.uriString,
                        category = runCatching { MediaCategory.valueOf(tr.category) }.getOrDefault(MediaCategory.AUDIO),
                        sizeBytes = tr.sizeBytes,
                        dateModifiedMillis = tr.addedAt,
                        mimeType = tr.mimeType,
                        sourceTag = "Playlist",
                    )
                }
            }
        }
    }.combine(_selectedCategory) { list, category ->
        if (category == null) list else list.filter { it.category == category }
    }.combine(_searchQuery) { list, query ->
        val q = query.trim()
        if (q.isBlank()) list else list.filter {
            it.name.contains(q, ignoreCase = true) || it.displayPath.contains(q, ignoreCase = true)
        }
    }.combine(_sortMode) { list, sort ->
        when (sort) {
            GallerySort.NEWEST -> list.sortedByDescending { it.dateModifiedMillis }
            GallerySort.OLDEST -> list.sortedBy { it.dateModifiedMillis }
            GallerySort.NAME -> list.sortedBy { it.name.lowercase() }
            GallerySort.LARGEST -> list.sortedByDescending { it.sizeBytes }
            GallerySort.SMALLEST -> list.sortedBy { it.sizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshMedia()
    }

    fun refreshMedia() {
        viewModelScope.launch {
            _isLoading.value = true
            runCatching {
                val history = historyRepo.getAllItems()
                val favKeys = history.filter { it.favorite }.flatMap { item ->
                    buildList {
                        add(item.cleanUrlKey)
                        item.localUri?.let { add(it) }
                        item.localFiles.forEach {
                            add(it.uri)
                            if (it.path.isNotBlank()) add(it.path)
                        }
                    }
                }.toSet()
                storageHelper.scanSavedMedia(favKeys)
            }.onSuccess { scanned ->
                _rawMedia.value = scanned
            }.onFailure { err ->
                _toasts.tryEmit(err.message ?: "Gagal memindai media tersimpan")
            }
            _isLoading.value = false
        }
    }

    fun selectSubTab(tab: GallerySubTab) {
        _selectedSubTab.value = tab
    }

    fun selectFolderFilter(treeUri: String?) {
        _selectedFolderUri.value = treeUri
    }

    fun selectPlaylistFilter(playlistId: Long?) {
        _selectedPlaylistId.value = playlistId
    }

    fun selectCategory(category: MediaCategory?) {
        _selectedCategory.value = category
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun selectSort(sort: GallerySort) {
        _sortMode.value = sort
    }

    fun openMedia(item: GalleryMediaItem, openFullPlayer: Boolean = true, initialTab: Int = 0) {
        if (item.category == MediaCategory.AUDIO || item.category == MediaCategory.VIDEO) {
            val queue = filteredMedia.value.filter { it.category == MediaCategory.AUDIO || it.category == MediaCategory.VIDEO }
            playerController.playMediaItem(
                item = item,
                openFullPlayer = openFullPlayer,
                initialTab = initialTab,
                queueContext = queue.ifEmpty { listOf(item) },
            )
            if (!openFullPlayer) {
                _toasts.tryEmit("Memutar di latar belakang: ${item.name}")
            }
        } else {
            _staticViewerItem.value = item
        }
    }

    fun closeStaticViewer() {
        _staticViewerItem.value = null
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            val doc = DocumentFile.fromTreeUri(appContext, treeUri)
            val name = doc?.name ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Folder Lokal"
            playlistAndFolderRepo.addSafFolder(treeUri.toString(), name)
            _toasts.tryEmit("Folder \"$name\" ditambahkan")
            refreshMedia()
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            playlistAndFolderRepo.removeSafFolder(treeUri)
            if (_selectedFolderUri.value == treeUri) _selectedFolderUri.value = null
            _toasts.tryEmit("Folder dihapus dari daftar Galeri")
            refreshMedia()
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            val id = playlistAndFolderRepo.createPlaylist(name)
            _selectedPlaylistId.value = id
            _toasts.tryEmit("Playlist \"$name\" dibuat")
        }
    }

    fun renamePlaylist(id: Long, newName: String) {
        viewModelScope.launch {
            playlistAndFolderRepo.renamePlaylist(id, newName)
            _toasts.tryEmit("Nama playlist diperbarui")
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistAndFolderRepo.deletePlaylist(id)
            if (_selectedPlaylistId.value == id) _selectedPlaylistId.value = null
            _toasts.tryEmit("Playlist dihapus")
        }
    }

    fun addToPlaylist(playlistId: Long, item: GalleryMediaItem) {
        viewModelScope.launch {
            playlistAndFolderRepo.addMediaToPlaylist(playlistId, item)
            _toasts.tryEmit("Ditambahkan ke playlist")
        }
    }

    fun createAndAddPlaylist(name: String, item: GalleryMediaItem) {
        viewModelScope.launch {
            val id = playlistAndFolderRepo.createPlaylist(name)
            playlistAndFolderRepo.addMediaToPlaylist(id, item)
            _selectedPlaylistId.value = id
            _toasts.tryEmit("Playlist \"$name\" dibuat dan lagu ditambahkan")
        }
    }

    fun removeTrackFromActivePlaylist(item: GalleryMediaItem) {
        val plId = _selectedPlaylistId.value ?: return
        viewModelScope.launch {
            playlistAndFolderRepo.removeTrackFromPlaylist(plId, item.uriString)
            _toasts.tryEmit("Dihapus dari playlist")
        }
    }

    fun toggleFavorite(item: GalleryMediaItem) {
        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            soundHaptic.triggerHaptic(settings.hapticsEnabled)

            var toggled = historyRepo.toggleFavoriteByUrlOrUri(item.uriString)
            if (!toggled && !item.isFavorite) {
                historyRepo.recordSavedFile(
                    sourceUrl = item.uriString,
                    platform = "Lokal",
                    title = item.name,
                    file = LocalSavedFile(
                        uri = item.uriString,
                        path = item.displayPath,
                        type = item.category.name,
                        title = item.name,
                        sizeBytes = item.sizeBytes,
                        savedAt = item.dateModifiedMillis,
                    ),
                )
                historyRepo.toggleFavoriteByUrlOrUri(item.uriString)
            }
            val nextFav = !item.isFavorite
            _rawMedia.value = _rawMedia.value.map {
                if (it.uriString == item.uriString) it.copy(isFavorite = nextFav) else it
            }
            _staticViewerItem.value = _staticViewerItem.value?.let { current ->
                if (current.uriString == item.uriString) current.copy(isFavorite = nextFav) else current
            }
        }
    }

    fun renameMedia(item: GalleryMediaItem, newName: String) {
        viewModelScope.launch {
            storageHelper.renameMediaItem(item.uriString, newName)
                .onSuccess { updatedName ->
                    _toasts.tryEmit("Nama diubah menjadi \"$updatedName\"")
                    refreshMedia()
                }
                .onFailure { err ->
                    _toasts.tryEmit(err.message ?: "Gagal mengganti nama berkas")
                }
        }
    }

    fun extractAudioFromVideo(item: GalleryMediaItem) {
        viewModelScope.launch {
            _toasts.tryEmit("Mengekstrak audio dari ${item.name}…")
            runCatching {
                val res = mediaToolsEngine.extractAudio(Uri.parse(item.uriString), item.sizeBytes) {}
                val saved = mediaToolsEngine.saveToolOutput(res, "${item.name.substringBeforeLast('.')}_audio")
                res.tempFile.delete()
                saved
            }.onSuccess { saved ->
                _toasts.tryEmit("Audio diekstrak: ${saved.displayPath}")
                refreshMedia()
            }.onFailure { err ->
                _toasts.tryEmit(err.message ?: "Gagal mengekstrak audio")
            }
        }
    }

    fun deleteMedia(item: GalleryMediaItem) {
        viewModelScope.launch {
            val ok = storageHelper.deleteMediaItem(item.uriString)
            if (ok) {
                _rawMedia.value = _rawMedia.value.filterNot { it.uriString == item.uriString }
                if (_staticViewerItem.value?.uriString == item.uriString) _staticViewerItem.value = null
                _toasts.tryEmit("${item.name} dihapus")
            } else {
                _toasts.tryEmit("Tidak dapat menghapus ${item.name}")
            }
        }
    }
}
