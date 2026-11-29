package com.mori.downloader.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_media_folders")
data class LocalMediaFolderEntity(
    @PrimaryKey
    val treeUri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "uriString"],
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val uriString: String,
    val title: String,
    val category: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAt: Long = System.currentTimeMillis(),
)

@Dao
interface PlaylistAndFolderDao {
    // SAF Local Folders
    @Query("SELECT * FROM local_media_folders ORDER BY addedAt DESC")
    fun observeFolders(): Flow<List<LocalMediaFolderEntity>>

    @Query("SELECT * FROM local_media_folders ORDER BY addedAt DESC")
    suspend fun getFolders(): List<LocalMediaFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: LocalMediaFolderEntity)

    @Query("DELETE FROM local_media_folders WHERE treeUri = :treeUri")
    suspend fun removeFolder(treeUri: String)

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    // Playlist Tracks
    @Query("SELECT * FROM playlist_tracks ORDER BY addedAt DESC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt ASC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND uriString = :uriString")
    suspend fun removeTrackFromPlaylist(playlistId: Long, uriString: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)
}
