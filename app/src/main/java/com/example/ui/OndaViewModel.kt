package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AlbumGroup
import com.example.data.model.ArtistGroup
import com.example.data.model.EqualizerPreset
import com.example.data.model.EqualizerState
import com.example.data.model.FolderGroup
import com.example.data.model.LibraryTab
import com.example.data.model.PlaybackUiState
import com.example.data.model.PlaylistSummary
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import com.example.data.model.Track
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.di.AppContainer
import com.example.player.EqualizerController
import com.example.player.MusicPlayerController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val allTracks: List<Track> = emptyList(),
    val filteredSongs: List<Track> = emptyList(),
    val albums: List<AlbumGroup> = emptyList(),
    val artists: List<ArtistGroup> = emptyList(),
    val folders: List<FolderGroup> = emptyList(),
    val favoriteUris: Set<String> = emptySet(),
    val favoriteTracks: List<Track> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val mostPlayedTracks: List<Track> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val searchQuery: String = "",
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val sortOption: SortOption = SortOption.TITLE,
    val sortAscending: Boolean = true,
    val isScanning: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val permissionDeniedOnce: Boolean = false,
    val lastTrack: Track? = null
)

class OndaViewModel(
    private val repository: MusicRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val playerController: MusicPlayerController,
    private val equalizerController: EqualizerController
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedTab = MutableStateFlow(LibraryTab.SONGS)
    private val _hasAudioPermission = MutableStateFlow(false)
    private val _permissionDeniedOnce = MutableStateFlow(false)

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val playbackState: StateFlow<PlaybackUiState> = playerController.state
    val equalizerState: StateFlow<EqualizerState> = equalizerController.state

    private val filterInputs = combine(
        _searchQuery,
        _selectedTab,
        _hasAudioPermission,
        _permissionDeniedOnce,
        prefsRepo.preferences
    ) { query, tab, hasPerm, denied, prefs ->
        FilterBundle(query, tab, hasPerm, denied, prefs)
    }

    val libraryState: StateFlow<LibraryUiState> = combine(
        repository.allTracks,
        repository.favoriteUris,
        repository.playlists,
        repository.recentHistory,
        repository.mostPlayedHistory,
        repository.isScanning,
        filterInputs
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tracks = values[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val favUris = values[1] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[2] as List<PlaylistSummary>
        @Suppress("UNCHECKED_CAST")
        val recentHist = values[3] as List<com.example.data.local.PlayHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val topHist = values[4] as List<com.example.data.local.PlayHistoryEntity>
        val scanning = values[5] as Boolean
        val filter = values[6] as FilterBundle

        playerController.updateTrackCache(tracks)
        val byUri = tracks.associateBy { it.uri }

        val sorted = sortTracks(tracks, filter.prefs.sortOption, filter.prefs.sortAscending)
        val q = filter.query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            sorted
        } else {
            sorted.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.folderName.lowercase().contains(q)
            }
        }

        val albums = tracks
            .groupBy { "${it.album}|${it.albumId}" }
            .map { (key, list) ->
                val first = list.first()
                AlbumGroup(
                    key = key,
                    name = first.album,
                    artist = first.artist,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri },
                    tracks = list.sortedBy { it.title.lowercase() }
                )
            }
            .filter { q.isEmpty() || it.name.lowercase().contains(q) || it.artist.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }

        val artists = tracks
            .groupBy { it.artist }
            .map { (artistName, list) ->
                ArtistGroup(
                    name = artistName,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri },
                    albumCount = list.map { it.album }.distinct().size,
                    tracks = list.sortedBy { it.title.lowercase() }
                )
            }
            .filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }

        val folders = tracks
            .groupBy { it.folderName.ifBlank { "Música" } }
            .map { (folderName, list) ->
                FolderGroup(
                    name = folderName,
                    tracks = list.sortedBy { it.title.lowercase() }
                )
            }
            .filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }

        val favTracks = tracks.filter { it.uri in favUris }
        val recentTracks = recentHist.mapNotNull { byUri[it.uri] }
        val topTracks = topHist.mapNotNull { byUri[it.uri] }
        val lastTrack = filter.prefs.lastTrackUri?.let { byUri[it] }

        LibraryUiState(
            allTracks = tracks,
            filteredSongs = filtered,
            albums = albums,
            artists = artists,
            folders = folders,
            favoriteUris = favUris,
            favoriteTracks = favTracks,
            recentTracks = recentTracks,
            mostPlayedTracks = topTracks,
            playlists = playlists,
            searchQuery = filter.query,
            selectedTab = filter.tab,
            sortOption = filter.prefs.sortOption,
            sortAscending = filter.prefs.sortAscending,
            isScanning = scanning,
            hasAudioPermission = filter.hasPermission,
            permissionDeniedOnce = filter.deniedOnce,
            lastTrack = lastTrack
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private data class FilterBundle(
        val query: String,
        val tab: LibraryTab,
        val hasPermission: Boolean,
        val deniedOnce: Boolean,
        val prefs: UserPreferences
    )

    init {
        playerController.connect()
    }

    fun onPermissionResult(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted) {
            _permissionDeniedOnce.value = false
            rescanDevice()
        } else {
            _permissionDeniedOnce.value = true
        }
    }

    fun setInitialPermissionState(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted) {
            rescanDevice()
        }
    }

    fun rescanDevice() {
        viewModelScope.launch {
            val skipShort = prefsRepo.preferences.first().skipShortClips
            repository.rescanDevice(skipShort)
        }
    }

    fun importAudioUris(uris: List<Uri>, autoPlayFirst: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importAudioUris(uris)
            if (imported.isNotEmpty()) {
                val msg = if (imported.size == 1) {
                    "Añadida: ${imported.first().title}"
                } else {
                    "${imported.size} canciones importadas"
                }
                _toastMessage.tryEmit(msg)
                if (autoPlayFirst) {
                    playerController.playTracks(imported, 0, false)
                }
            }
        }
    }

    fun handleIncomingViewUri(uri: Uri) {
        importAudioUris(listOf(uri), autoPlayFirst = true)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setLibraryTab(tab: LibraryTab) {
        _selectedTab.value = tab
    }

    fun setSort(option: SortOption) {
        viewModelScope.launch {
            val current = prefsRepo.preferences.first()
            val ascending = if (current.sortOption == option) !current.sortAscending else true
            prefsRepo.setSort(option, ascending)
        }
    }

    // Playback actions
    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        playerController.playTracks(tracks, startIndex, shuffle)
    }

    fun playShuffleAll() {
        val tracks = libraryState.value.allTracks
        if (tracks.isEmpty()) return
        val randomIdx = (tracks.indices).random()
        playerController.playTracks(tracks, randomIdx, shuffle = true)
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(ms: Long) = playerController.seekTo(ms)
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun playQueueItemAt(index: Int) = playerController.playQueueItemAt(index)
    fun moveQueueItem(from: Int, to: Int) = playerController.moveQueueItem(from, to)
    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun clearQueue() = playerController.clearQueue()
    fun clearPlaybackError() = playerController.clearError()

    fun addNextInQueue(track: Track) {
        playerController.addNextInQueue(track)
        _toastMessage.tryEmit("Siguiente: ${track.title}")
    }

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        _toastMessage.tryEmit("Añadida a la cola")
    }

    // Favorites
    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val isFav = track.uri in libraryState.value.favoriteUris
            repository.toggleFavorite(track.uri, isFav)
            _toastMessage.tryEmit(
                if (isFav) "Quitada de favoritas" else "Guardada en favoritas"
            )
        }
    }

    // Playlists
    fun createPlaylist(name: String, initialTrackUri: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (initialTrackUri != null) {
                repository.addTrackToPlaylist(id, initialTrackUri)
                _toastMessage.tryEmit("Lista \"$name\" creada y canción añadida")
            } else {
                _toastMessage.tryEmit("Lista \"$name\" creada")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _toastMessage.tryEmit("Lista eliminada")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.uri)
            _toastMessage.tryEmit("Añadida a la lista")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackUri: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackUri)
        }
    }

    // Equalizer
    fun setEqEnabled(enabled: Boolean) = equalizerController.setEnabled(enabled)
    fun applyEqPreset(preset: EqualizerPreset) = equalizerController.applyPreset(preset)
    fun setEqBandLevel(index: Short, normalized: Float) = equalizerController.setBandLevel(index, normalized)
    fun setBassBoost(normalized: Float) = equalizerController.setBassBoost(normalized)
    fun resetEq() = equalizerController.reset()

    // Sleep timer
    fun setSleepTimerMinutes(minutes: Int) {
        playerController.setSleepTimerMinutes(minutes)
        _toastMessage.tryEmit("Temporizador: $minutes min")
    }

    fun setSleepTimerEndOfTrack() {
        playerController.setSleepTimerEndOfTrack()
        _toastMessage.tryEmit("Se detendrá al terminar la canción")
    }

    fun cancelSleepTimer() {
        playerController.cancelSleepTimer()
        _toastMessage.tryEmit("Temporizador desactivado")
    }

    // Settings
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    }

    fun setSkipShortClips(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSkipShortClips(enabled)
            if (_hasAudioPermission.value) {
                repository.rescanDevice(enabled)
            }
        }
    }

    private fun sortTracks(tracks: List<Track>, option: SortOption, ascending: Boolean): List<Track> {
        val base = when (option) {
            SortOption.TITLE -> tracks.sortedBy { it.title.lowercase() }
            SortOption.ARTIST -> tracks.sortedBy { it.artist.lowercase() }
            SortOption.DURATION -> tracks.sortedBy { it.durationMs }
            SortOption.DATE_ADDED -> tracks.sortedBy { it.dateAddedSec }
        }
        return if (ascending) base else base.reversed()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OndaViewModel(
                repository = container.musicRepository,
                prefsRepo = container.preferencesRepository,
                playerController = container.playerController,
                equalizerController = container.equalizerController
            ) as T
        }
    }
}
