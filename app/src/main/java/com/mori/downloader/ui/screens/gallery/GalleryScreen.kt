package com.mori.downloader.ui.screens.gallery

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mori.downloader.BuildConfig
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.GallerySubTab
import com.mori.downloader.data.model.LocalMediaFolderItem
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.data.model.MediaMenuAction
import com.mori.downloader.data.model.PlaylistUiItem
import com.mori.downloader.ui.components.MediaMenuSheet
import com.mori.downloader.ui.components.MoriCard
import com.mori.downloader.ui.components.MoriSectionHeader
import com.mori.downloader.ui.components.StaticMediaViewerModal
import com.mori.downloader.ui.components.formatBytes
import com.mori.downloader.ui.components.formatDateShort
import com.mori.downloader.ui.components.shareMediaItem
import java.io.File

@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val media by viewModel.filteredMedia.collectAsStateWithLifecycle()
    val selectedSubTab by viewModel.selectedSubTab.collectAsStateWithLifecycle()
    val selectedFolderUri by viewModel.selectedFolderUri.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val safFolders by viewModel.safFolders.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val staticViewerItem by viewModel.staticViewerItem.collectAsStateWithLifecycle()

    var showSortMenu by remember { mutableStateOf(false) }
    var menuTargetItem by remember { mutableStateOf<GalleryMediaItem?>(null) }
    var folderToRemove by remember { mutableStateOf<LocalMediaFolderItem?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistToDelete by remember { mutableStateOf<PlaylistUiItem?>(null) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.addSafFolder(treeUri)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MoriSectionHeader(
                    title = "Galeri Media",
                    subtitle = "${media.size} berkas tersimpan & lokal",
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("gallery_sort_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Urutkan galeri")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            GallerySort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (sortMode == option) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        viewModel.selectSort(option)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { viewModel.refreshMedia() },
                        modifier = Modifier.testTag("gallery_rescan_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Pindai ulang media")
                    }
                }
            }

            // Sub-Tabs (Semua, Unduhan Alisa, Folder Perangkat SAF, Playlist)
            ScrollableTabRow(
                selectedTabIndex = GallerySubTab.entries.indexOf(selectedSubTab),
                edgePadding = 0.dp,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
            ) {
                GallerySubTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedSubTab == tab,
                        onClick = { viewModel.selectSubTab(tab) },
                        text = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("gallery_subtab_${tab.name.lowercase()}"),
                    )
                }
            }

            // Sub-Tab specific management bars
            when (selectedSubTab) {
                GallerySubTab.FOLDER_PERANGKAT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { safFolderLauncher.launch(null) },
                            modifier = Modifier.testTag("gallery_add_folder_btn"),
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tambah Folder Lokal")
                        }
                        FilterChip(
                            selected = selectedFolderUri == null,
                            onClick = { viewModel.selectFolderFilter(null) },
                            label = { Text("Semua Folder (${safFolders.sumOf { it.fileCount }})") },
                        )
                        safFolders.forEach { folder ->
                            FilterChip(
                                selected = selectedFolderUri == folder.treeUri,
                                onClick = { viewModel.selectFolderFilter(folder.treeUri) },
                                label = { Text("${folder.displayName} (${folder.fileCount})") },
                                leadingIcon = {
                                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { folderToRemove = folder },
                                        modifier = Modifier.size(20.dp),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus folder", modifier = Modifier.size(14.dp))
                                    }
                                },
                            )
                        }
                    }
                }
                GallerySubTab.PLAYLIST -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { showCreatePlaylistDialog = true },
                            modifier = Modifier.testTag("gallery_new_playlist_btn"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Playlist Baru")
                        }
                        FilterChip(
                            selected = selectedPlaylistId == null,
                            onClick = { viewModel.selectPlaylistFilter(null) },
                            label = { Text("Semua Trek") },
                        )
                        playlists.forEach { pl ->
                            FilterChip(
                                selected = selectedPlaylistId == pl.id,
                                onClick = { viewModel.selectPlaylistFilter(pl.id) },
                                label = { Text("${pl.name} (${pl.trackCount})") },
                                leadingIcon = {
                                    Icon(Icons.Default.QueueMusic, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { playlistToDelete = pl },
                                        modifier = Modifier.size(20.dp),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus playlist", modifier = Modifier.size(14.dp))
                                    }
                                },
                            )
                        }
                        if (media.isNotEmpty()) {
                            Button(onClick = { viewModel.openMedia(media.first(), openFullPlayer = true) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Putar")
                            }
                        }
                    }
                }
                else -> Unit
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearch(it) },
                placeholder = { Text("Cari video, lagu, foto, atau dokumen…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("gallery_search_field"),
            )

            // Chip Kategori Media
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val categories: List<Pair<MediaCategory?, String>> = listOf(
                    null to "Semua",
                    MediaCategory.VIDEO to "Video",
                    MediaCategory.AUDIO to "Lagu",
                    MediaCategory.IMAGE to "Foto",
                    MediaCategory.PDF to "PDF",
                )
                categories.forEach { (cat, label) ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("gallery_filter_${label.lowercase()}"),
                    )
                }
            }

            if (isLoading && media.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (media.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.PermMedia,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = when (selectedSubTab) {
                                GallerySubTab.FOLDER_PERANGKAT -> "Belum ada berkas dari folder lokal perangkat."
                                GallerySubTab.PLAYLIST -> "Playlist masih kosong. Gunakan menu ⋮ untuk menambahkan lagu."
                                else -> "Belum ada media tersimpan."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (selectedSubTab == GallerySubTab.FOLDER_PERANGKAT) {
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { safFolderLauncher.launch(null) }) {
                                Text("Pilih Folder Perangkat")
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(media, key = { it.id }) { item ->
                        GalleryGridCard(
                            item = item,
                            onClick = { viewModel.openMedia(item, openFullPlayer = true) },
                            onToggleFavorite = { viewModel.toggleFavorite(item) },
                            onOpenMenu = { menuTargetItem = item },
                        )
                    }
                }
            }
        }
    }

    staticViewerItem?.let { item ->
        StaticMediaViewerModal(
            item = item,
            onDismiss = { viewModel.closeStaticViewer() },
            onDelete = { viewModel.deleteMedia(item) },
            onToggleFavorite = { viewModel.toggleFavorite(item) },
        )
    }

    menuTargetItem?.let { item ->
        MediaMenuSheet(
            item = item,
            playlists = playlists,
            onDismiss = { menuTargetItem = null },
            onAction = { action ->
                when (action) {
                    MediaMenuAction.PLAY_NOW -> viewModel.openMedia(item, openFullPlayer = true, initialTab = 0)
                    MediaMenuAction.PLAY_BACKGROUND -> viewModel.openMedia(item, openFullPlayer = false)
                    MediaMenuAction.PLAY_NEXT -> viewModel.playerController.playNext(item)
                    MediaMenuAction.ADD_TO_QUEUE -> viewModel.playerController.addToQueue(item)
                    MediaMenuAction.TOGGLE_FAVORITE -> viewModel.toggleFavorite(item)
                    MediaMenuAction.SEND_TO_MIXTOOLS -> viewModel.openMedia(item, openFullPlayer = true, initialTab = 1)
                    MediaMenuAction.EXTRACT_MP3 -> viewModel.extractAudioFromVideo(item)
                    MediaMenuAction.SHARE -> shareMediaItem(context, item)
                    MediaMenuAction.OPEN_WITH -> {
                        runCatching {
                            val parsed = Uri.parse(item.uriString)
                            val uri = if (parsed.scheme == "file") {
                                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", File(parsed.path!!))
                            } else parsed
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, item.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Buka dengan…"))
                        }
                    }
                    MediaMenuAction.DELETE -> viewModel.deleteMedia(item)
                    else -> Unit
                }
            },
            onAddToPlaylist = { plId -> viewModel.addToPlaylist(plId, item) },
            onCreateAndAddPlaylist = { name -> viewModel.createAndAddPlaylist(name, item) },
            onRenameConfirmed = { newName -> viewModel.renameMedia(item, newName) },
        )
    }

    folderToRemove?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderToRemove = null },
            title = { Text("Hapus Folder Lokal?") },
            text = { Text("Hapus folder \"${folder.displayName}\" dari daftar Galeri? Berkas asli di penyimpanan HP Anda tidak akan terhapus.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeSafFolder(folder.treeUri)
                        folderToRemove = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus dari Daftar")
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRemove = null }) { Text("Batal") }
            },
        )
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Buat Playlist Baru") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            viewModel.createPlaylist(name.trim())
                            showCreatePlaylistDialog = false
                        }
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Buat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Batal") }
            },
        )
    }

    playlistToDelete?.let { pl ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            title = { Text("Hapus Playlist?") },
            text = { Text("Hapus playlist \"${pl.name}\"? Berkas audio Anda tetap aman di perangkat.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(pl.id)
                        playlistToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus Playlist")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun GalleryGridCard(
    item: GalleryMediaItem,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    MoriCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("gallery_card_${item.name}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            if (item.category == MediaCategory.IMAGE || item.category == MediaCategory.VIDEO) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AsyncImage(
                        model = Uri.parse(item.uriString),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (item.category == MediaCategory.VIDEO) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(
                            Icons.Default.PlayCircleOutline,
                            contentDescription = "Video",
                            modifier = Modifier.padding(6.dp).size(24.dp),
                        )
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (item.category) {
                                MediaCategory.AUDIO -> Icons.Default.AudioFile
                                MediaCategory.PDF -> Icons.Default.PictureAsPdf
                                else -> Icons.Default.InsertDriveFile
                            },
                            contentDescription = item.category.labelId,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
            }

            // Badge kategori kiri atas
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            ) {
                Text(
                    text = item.category.labelId,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }

            // Tombol Favorit kanan atas
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("gallery_fav_btn"),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favoritkan",
                            tint = if (item.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatBytes(item.sizeBytes)} • ${formatDateShort(item.dateModifiedMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.size(36.dp).testTag("gallery_item_menu_btn"),
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opsi berkas", modifier = Modifier.size(20.dp))
            }
        }
    }
}
