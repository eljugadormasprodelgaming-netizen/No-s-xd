package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.PlaybackUiState
import com.example.data.model.RepeatModeOption
import com.example.data.model.Track
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicPlayerController(
    private val context: Context,
    private val repository: MusicRepository,
    private val prefsRepo: UserPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaController: MediaController? = null
    private var controllerReady = false
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedUri: String? = null

    private val trackLookup = mutableMapOf<String, Track>()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressTicker() else stopProgressTicker()
            syncCurrentPosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val isBuffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = isBuffering) }
            if (playbackState == Player.STATE_ENDED && _state.value.sleepTimerEndOfTrack) {
                cancelSleepTimer()
            }
            syncCurrentPosition()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_state.value.sleepTimerEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                mediaController?.pause()
                cancelSleepTimer()
            }
            syncQueueAndTrack()
            val uri = mediaItem?.mediaId
            if (!uri.isNullOrBlank() && uri != lastRecordedUri) {
                lastRecordedUri = uri
                scope.launch {
                    repository.recordPlay(uri)
                    prefsRepo.setLastTrackUri(uri)
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode.toOption()) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "No se pudo reproducir este archivo de audio."
                )
            }
        }
    }

    fun connect() {
        if (controllerReady) return
        scope.launch {
            runCatching {
                val token = SessionToken(
                    context,
                    ComponentName(context, MusicPlaybackService::class.java)
                )
                val controller = MediaController.Builder(context, token)
                    .buildAsync()
                    .await()
                mediaController = controller
                controllerReady = true

                val saved = prefsRepo.preferences.first()
                controller.shuffleModeEnabled = saved.shuffleEnabled
                controller.repeatMode = saved.repeatMode.toMedia3Mode()
                controller.setPlaybackSpeed(saved.playbackSpeed.coerceIn(0.5f, 2.0f))

                controller.addListener(playerListener)
                _state.update {
                    it.copy(
                        shuffleEnabled = controller.shuffleModeEnabled,
                        repeatMode = controller.repeatMode.toOption(),
                        playbackSpeed = controller.playbackParameters.speed,
                        isPlaying = controller.isPlaying
                    )
                }
                syncQueueAndTrack()
                if (controller.isPlaying) startProgressTicker()
            }
        }
    }

    fun updateTrackCache(tracks: List<Track>) {
        tracks.forEach { trackLookup[it.uri] = it }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        tracks.forEach { trackLookup[it.uri] = it }

        val controller = mediaController ?: run {
            connect()
            return
        }

        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val mediaItems = tracks.map { it.toMediaItem() }

        controller.shuffleModeEnabled = shuffle
        controller.setMediaItems(mediaItems, safeIndex, 0L)
        controller.prepare()
        controller.play()

        val selectedTrack = tracks[safeIndex]
        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = safeIndex,
                currentTrack = selectedTrack,
                shuffleEnabled = shuffle,
                durationMs = selectedTrack.durationMs,
                positionMs = 0L,
                errorMessage = null
            )
        }
        scope.launch {
            prefsRepo.setShuffleEnabled(shuffle)
            if (selectedTrack.uri != lastRecordedUri) {
                lastRecordedUri = selectedTrack.uri
                repository.recordPlay(selectedTrack.uri)
                prefsRepo.setLastTrackUri(selectedTrack.uri)
            }
        }
    }

    fun playSingleTrack(track: Track) {
        playTracks(listOf(track), 0, false)
    }

    fun playQueueItemAt(index: Int) {
        val controller = mediaController ?: return
        if (index < 0 || index >= controller.mediaItemCount) return
        controller.seekToDefaultPosition(index)
        controller.prepare()
        controller.play()
        syncQueueAndTrack()
    }

    fun addNextInQueue(track: Track) {
        trackLookup[track.uri] = track
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSingleTrack(track)
            return
        }
        val insertPos = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
        controller.addMediaItem(insertPos, track.toMediaItem())
        syncQueueAndTrack()
    }

    fun addToQueue(track: Track) {
        trackLookup[track.uri] = track
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSingleTrack(track)
            return
        }
        controller.addMediaItem(track.toMediaItem())
        syncQueueAndTrack()
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (index < 0 || index >= controller.mediaItemCount) return
        controller.removeMediaItem(index)
        syncQueueAndTrack()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (fromIndex !in 0 until controller.mediaItemCount || toIndex !in 0 until controller.mediaItemCount) return
        controller.moveMediaItem(fromIndex, toIndex)
        syncQueueAndTrack()
    }

    fun clearQueue() {
        val controller = mediaController ?: return
        controller.stop()
        controller.clearMediaItems()
        cancelSleepTimer()
        _state.update {
            PlaybackUiState(
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
                playbackSpeed = it.playbackSpeed
            )
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            }
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekToDefaultPosition(0)
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, controller.duration.takeIf { it > 0L } ?: Long.MAX_VALUE)
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekToDefaultPosition(0)
        }
        if (!controller.isPlaying) controller.play()
        syncQueueAndTrack()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3_500L) {
            controller.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
            syncQueueAndTrack()
        } else {
            controller.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        val next = !controller.shuffleModeEnabled
        controller.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
        scope.launch { prefsRepo.setShuffleEnabled(next) }
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val next = when (_state.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        controller.repeatMode = next.toMedia3Mode()
        _state.update { it.copy(repeatMode = next) }
        scope.launch { prefsRepo.setRepeatMode(next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
        scope.launch { prefsRepo.setPlaybackSpeed(clamped) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val totalSeconds = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSec = totalSeconds, sleepTimerEndOfTrack = false) }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining -= 1
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (isActive) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimerRemainingSec = null) }
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        cancelSleepTimer()
        _state.update { it.copy(sleepTimerEndOfTrack = true, sleepTimerRemainingSec = null) }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerRemainingSec = null, sleepTimerEndOfTrack = false) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                syncCurrentPosition()
                delay(200L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncCurrentPosition() {
        val controller = mediaController ?: return
        val duration = controller.duration.takeIf { it > 0L }
            ?: _state.value.currentTrack?.durationMs
            ?: 0L
        _state.update {
            it.copy(
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = duration
            )
        }
    }

    private fun syncQueueAndTrack() {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        val currentIdx = controller.currentMediaItemIndex
        val items = (0 until count).map { idx ->
            val mediaItem = controller.getMediaItemAt(idx)
            val uri = mediaItem.mediaId
            trackLookup[uri] ?: Track(
                id = uri,
                uri = uri,
                title = mediaItem.mediaMetadata.title?.toString().orEmpty().ifBlank { "Audio" },
                artist = mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                album = mediaItem.mediaMetadata.albumTitle?.toString().orEmpty(),
                artworkUri = mediaItem.mediaMetadata.artworkUri?.toString(),
                durationMs = if (idx == currentIdx && controller.duration > 0L) controller.duration else 0L
            )
        }
        val currentTrack = items.getOrNull(currentIdx)
        val duration = controller.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        _state.update {
            it.copy(
                queue = items,
                currentIndex = currentIdx,
                currentTrack = currentTrack,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                isPlaying = controller.isPlaying
            )
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
        if (!artworkUri.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(artworkUri))
        }
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun RepeatModeOption.toMedia3Mode(): Int = when (this) {
        RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
        RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
        RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun Int.toOption(): RepeatModeOption = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
        Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
        else -> RepeatModeOption.OFF
    }

    fun release() {
        stopProgressTicker()
        sleepTimerJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
        controllerReady = false
    }
}
