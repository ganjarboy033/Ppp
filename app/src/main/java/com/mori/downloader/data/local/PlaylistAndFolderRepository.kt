package com.mori.downloader.data.local

import com.mori.downloader.data.model.GalleryMediaItem
import kotlinx.coroutines.flow.Flow

class PlaylistAndFolderRepository(
    private val dao: PlaylistAndFolderDao,
) {
    val foldersFlow: Flow<List<LocalMediaFolderEntity>> = dao.observeFolders()
    val playlistsFlow: Flow<List<PlaylistEntity>> = dao.observePlaylists()
    val allTracksFlow: Flow<List<PlaylistTrackEntity>> = dao.observeAllPlaylistTracks()

    suspend fun getSavedFolders(): List<LocalMediaFolderEntity> = dao.getFolders()

    suspend fun addSafFolder(treeUri: String, displayName: String) {
        dao.upsertFolder(LocalMediaFolderEntity(treeUri = treeUri, displayName = displayName))
    }

    suspend fun removeSafFolder(treeUri: String) {
        dao.removeFolder(treeUri)
    }

    suspend fun createPlaylist(name: String): Long {
        val clean = name.trim().ifBlank { "Playlist Baru" }
        return dao.insertPlaylist(PlaylistEntity(name = clean))
    }

    suspend fun renamePlaylist(id: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotBlank()) dao.renamePlaylist(id, clean)
    }

    suspend fun deletePlaylist(id: Long) {
        dao.clearPlaylistTracks(id)
        dao.deletePlaylist(id)
    }

    suspend fun addMediaToPlaylist(playlistId: Long, item: GalleryMediaItem) {
        dao.addTrackToPlaylist(
            PlaylistTrackEntity(
                playlistId = playlistId,
                uriString = item.uriString,
                title = item.name,
                category = item.category.name,
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, uriString: String) {
        dao.removeTrackFromPlaylist(playlistId, uriString)
    }
}
