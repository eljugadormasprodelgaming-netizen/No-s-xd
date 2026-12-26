package com.example.data.repository

import android.net.Uri
import com.example.data.local.FavoriteTrackEntity
import com.example.data.local.ImportedTrackEntity
import com.example.data.local.MusicDao
import com.example.data.local.PlayHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class MusicRepository(
    private val dao: MusicDao,
    private val scanner: LocalAudioScanner
) {
    private val _mediaStoreTracks = MutableStateFlow<List<Track>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val favoriteUris: Flow<Set<String>> = dao.observeFavoriteUris().map { it.toSet() }

    val playlists: Flow<List<PlaylistSummary>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistTracks()
    ) { playlistEntities, crossRefs ->
        val grouped = crossRefs.groupBy { it.playlistId }
        playlistEntities.map { entity ->
            PlaylistSummary(
                id = entity.id,
                name = entity.name,
                trackUris = grouped[entity.id].orEmpty().map { it.trackUri },
                createdAt = entity.createdAt
            )
        }
    }

    val recentHistory: Flow<List<PlayHistoryEntity>> = dao.observeRecentHistory()
    val mostPlayedHistory: Flow<List<PlayHistoryEntity>> = dao.observeMostPlayed()

    val allTracks: Flow<List<Track>> = combine(
        _mediaStoreTracks,
        dao.observeImportedTracks()
    ) { mediaTracks, importedEntities ->
        val seenUris = HashSet<String>(mediaTracks.size + importedEntities.size)
        val merged = mutableListOf<Track>()

        for (track in mediaTracks) {
            if (seenUris.add(track.uri)) merged.add(track)
        }
        for (entity in importedEntities) {
            if (seenUris.add(entity.uri)) {
                merged.add(entity.toTrack())
            }
        }
        merged
    }

    suspend fun rescanDevice(skipShortClips: Boolean) {
        _isScanning.value = true
        try {
            _mediaStoreTracks.value = scanner.scanDeviceAudio(skipShortClips)
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importAudioUris(uris: List<Uri>): List<Track> {
        val imported = mutableListOf<Track>()
        for (uri in uris) {
            val entity = scanner.extractMetadataFromUri(uri)
            dao.upsertImportedTrack(entity)
            imported.add(entity.toTrack())
        }
        return imported
    }

    suspend fun removeImportedTrack(uri: String) {
        dao.removeImportedTrack(uri)
    }

    suspend fun toggleFavorite(uri: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.removeFavorite(uri)
        } else {
            dao.addFavorite(FavoriteTrackEntity(uri = uri))
        }
    }

    suspend fun createPlaylist(name: String): Long {
        return dao.insertPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        dao.renamePlaylist(playlistId, newName.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackUri: String) {
        val pos = dao.getNextPlaylistPosition(playlistId)
        dao.addTrackToPlaylist(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackUri = trackUri,
                position = pos
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackUri: String) {
        dao.removeTrackFromPlaylist(playlistId, trackUri)
    }

    suspend fun recordPlay(trackUri: String) {
        val existing = dao.getHistoryForUri(trackUri)
        dao.upsertHistory(
            PlayHistoryEntity(
                uri = trackUri,
                playCount = (existing?.playCount ?: 0) + 1,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    private fun ImportedTrackEntity.toTrack(): Track = Track(
        id = "imp_${uri.hashCode()}",
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        albumId = -1L,
        artworkUri = null,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        dateAddedSec = addedAtSec,
        folderName = "Importadas",
        isImported = true
    )
}
