package com.mori.downloader.ui.screens.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.local.HistoryItem
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.MediaCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryStats(
    val totalDownloads: Long = 0L,
    val historyCount: Int = 0,
)

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MoriApplication).container
    private val historyRepo = container.historyRepository
    private val settingsRepo = container.settingsRepository
    private val playerController = container.playerController

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isEditing = MutableStateFlow(false)
    val isEditing: StateFlow<Boolean> = _isEditing.asStateFlow()

    private val _selectedDetailItem = MutableStateFlow<HistoryItem?>(null)
    val selectedDetailItem: StateFlow<HistoryItem?> = _selectedDetailItem.asStateFlow()

    private val _viewerMediaItem = MutableStateFlow<GalleryMediaItem?>(null)
    val viewerMediaItem: StateFlow<GalleryMediaItem?> = _viewerMediaItem.asStateFlow()

    val historyItems: StateFlow<List<HistoryItem>> = combine(
        historyRepo.historyFlow,
        _searchQuery,
    ) { items, q ->
        val clean = q.trim().lowercase()
        if (clean.isBlank()) items
        else items.filter {
            it.title.lowercase().contains(clean) ||
                it.platform.lowercase().contains(clean) ||
                it.url.lowercase().contains(clean)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stats: StateFlow<HistoryStats> = combine(
        historyRepo.historyFlow,
        settingsRepo.settingsFlow,
    ) { items, settings ->
        HistoryStats(
            totalDownloads = maxOf(settings.totalDownloadsCount, items.size.toLong()),
            historyCount = items.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryStats())

    fun updateSearch(q: String) {
        _searchQuery.value = q
    }

    fun setEditing(editing: Boolean) {
        _isEditing.value = editing
    }

    fun toggleFavorite(cleanUrlKey: String) {
        viewModelScope.launch { historyRepo.toggleFavorite(cleanUrlKey) }
    }

    fun deleteItem(cleanUrlKey: String) {
        viewModelScope.launch { historyRepo.deleteItem(cleanUrlKey) }
    }

    fun clearAll() {
        viewModelScope.launch {
            historyRepo.clearAll()
            _isEditing.value = false
        }
    }

    fun openDetail(item: HistoryItem) {
        _selectedDetailItem.value = item
    }

    fun closeDetail() {
        _selectedDetailItem.value = null
    }

    fun openLocalMedia(item: HistoryItem) {
        val local = item.localFiles.firstOrNull()
        val uri = local?.uri ?: item.localUri ?: return
        val name = local?.title?.ifBlank { item.title } ?: item.title
        val type = local?.type ?: "VIDEO"
        val cat = when (type.uppercase()) {
            "MP3", "AUDIO" -> MediaCategory.AUDIO
            "IMAGE", "PHOTO" -> MediaCategory.IMAGE
            "PDF" -> MediaCategory.PDF
            else -> MediaCategory.VIDEO
        }
        val galleryItem = GalleryMediaItem(
            id = item.cleanUrlKey,
            uriString = uri,
            name = name,
            displayPath = local?.path ?: uri,
            category = cat,
            sizeBytes = local?.sizeBytes ?: 0L,
            dateModifiedMillis = item.timestamp,
            isFavorite = item.favorite,
            sourceUrl = item.url,
            mimeType = when (cat) {
                MediaCategory.AUDIO -> "audio/*"
                MediaCategory.IMAGE -> "image/*"
                MediaCategory.PDF -> "application/pdf"
                else -> "video/*"
            },
        )
        if (cat == MediaCategory.VIDEO || cat == MediaCategory.AUDIO) {
            playerController.playMediaItem(galleryItem, openFullPlayer = true)
        } else {
            _viewerMediaItem.value = galleryItem
        }
    }

    fun closeViewer() {
        _viewerMediaItem.value = null
    }
}
