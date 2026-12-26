package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long = -1L,
    val artworkUri: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
    val dateAddedSec: Long = 0L,
    val folderName: String = "",
    val isImported: Boolean = false
) {
    val formatLabel: String
        get() {
            val mime = mimeType.lowercase()
            return when {
                mime.contains("flac") -> "FLAC"
                mime.contains("wav") -> "WAV"
                mime.contains("ogg") || mime.contains("opus") -> "OGG"
                mime.contains("mp4") || mime.contains("aac") || mime.contains("m4a") -> "M4A"
                mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
                uri.endsWith(".flac", ignoreCase = true) -> "FLAC"
                uri.endsWith(".wav", ignoreCase = true) -> "WAV"
                uri.endsWith(".m4a", ignoreCase = true) -> "M4A"
                uri.endsWith(".ogg", ignoreCase = true) -> "OGG"
                else -> "AUDIO"
            }
        }
}

@Immutable
data class AlbumGroup(
    val key: String,
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val tracks: List<Track>
)

@Immutable
data class ArtistGroup(
    val name: String,
    val artworkUri: String?,
    val albumCount: Int,
    val tracks: List<Track>
)

@Immutable
data class FolderGroup(
    val name: String,
    val tracks: List<Track>
)

@Immutable
data class PlaylistSummary(
    val id: Long,
    val name: String,
    val trackUris: List<String>,
    val createdAt: Long = 0L
)

enum class SortOption {
    TITLE,
    ARTIST,
    DURATION,
    DATE_ADDED
}

enum class RepeatModeOption {
    OFF,
    ALL,
    ONE
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    FOLDERS
}

enum class EqualizerPreset(
    val label: String,
    val gainsNormalized: List<Float>
) {
    FLAT("Plano", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS("Graves", listOf(0.75f, 0.50f, 0.05f, -0.05f, 0.10f)),
    ROCK("Rock", listOf(0.55f, 0.25f, -0.15f, 0.30f, 0.60f)),
    POP("Pop", listOf(-0.10f, 0.30f, 0.55f, 0.35f, -0.10f)),
    JAZZ("Jazz", listOf(0.35f, 0.20f, -0.15f, 0.25f, 0.40f)),
    CLASSIC("Clásica", listOf(0.45f, 0.20f, -0.10f, 0.25f, 0.45f)),
    VOCAL("Vocal", listOf(-0.20f, 0.10f, 0.60f, 0.45f, -0.05f))
}

@Immutable
data class EqualizerBandUi(
    val index: Short,
    val label: String,
    val normalizedLevel: Float // -1f to 1f
)

@Immutable
data class EqualizerState(
    val isSupported: Boolean = false,
    val isSessionAttached: Boolean = false,
    val isEnabled: Boolean = false,
    val bassBoost: Float = 0f, // 0f to 1f
    val selectedPreset: EqualizerPreset? = EqualizerPreset.FLAT,
    val bands: List<EqualizerBandUi> = defaultBands()
) {
    companion object {
        fun defaultBands(): List<EqualizerBandUi> = listOf(
            EqualizerBandUi(0, "60 Hz", 0f),
            EqualizerBandUi(1, "230 Hz", 0f),
            EqualizerBandUi(2, "910 Hz", 0f),
            EqualizerBandUi(3, "3.6 kHz", 0f),
            EqualizerBandUi(4, "14 kHz", 0f)
        )
    }
}

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val errorMessage: String? = null
)

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f MB".format(mb) else "${bytes / 1024L} KB"
}
