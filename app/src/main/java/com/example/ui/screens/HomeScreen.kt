package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PlaybackUiState
import com.example.data.model.Track
import com.example.data.model.formatDuration
import com.example.ui.LibraryUiState
import com.example.ui.components.EmptyLibraryCard
import com.example.ui.components.LocalDrawableBanner
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import java.util.Calendar

@Composable
fun HomeScreen(
    libraryState: LibraryUiState,
    playbackState: PlaybackUiState,
    bottomPadding: Dp,
    onRequestPermission: () -> Unit,
    onImportFiles: () -> Unit,
    onRescan: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenTop: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier
) {
    val greetingRes = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.greeting_morning
            in 12..19 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Brand Header
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(greetingRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenEqualizer,
                            modifier = Modifier.testTag("home_eq_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = stringResource(R.string.player_equalizer),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (libraryState.isScanning) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onRescan,
                                modifier = Modifier.testTag("home_rescan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.library_rescan),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Editorial Hero Banner
            item(key = "hero_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(156.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            val resumeTrack = playbackState.currentTrack ?: libraryState.lastTrack
                            if (resumeTrack != null) {
                                if (playbackState.currentTrack != null) {
                                    onOpenNowPlaying()
                                } else {
                                    onPlayTracks(listOf(resumeTrack), 0, false)
                                }
                            } else if (libraryState.allTracks.isNotEmpty()) {
                                onShuffleAll()
                            } else if (!libraryState.hasAudioPermission) {
                                onRequestPermission()
                            } else {
                                onImportFiles()
                            }
                        }
                        .testTag("home_hero_card")
                ) {
                    LocalDrawableBanner(
                        resId = R.drawable.img_hero_soundwave,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE80D0E12),
                                        Color(0x990D0E12),
                                        Color(0x220D0E12)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "SIN ANUNCIOS · GRATIS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val track = playbackState.currentTrack ?: libraryState.lastTrack
                                Text(
                                    text = if (track != null) {
                                        stringResource(R.string.home_resume_title)
                                    } else {
                                        stringResource(R.string.home_hero_subtitle)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track?.title ?: "${libraryState.allTracks.size} canciones listas",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (libraryState.allTracks.isNotEmpty() || playbackState.currentTrack != null) {
                                            Icons.Rounded.PlayArrow
                                        } else {
                                            Icons.Rounded.FolderOpen
                                        },
                                        contentDescription = stringResource(R.string.cd_play),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Access Chips Row
            item(key = "quick_actions") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        QuickPill(
                            icon = Icons.Rounded.Shuffle,
                            label = stringResource(R.string.home_quick_shuffle),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onShuffleAll,
                            testTag = "quick_shuffle_pill"
                        )
                    }
                    item {
                        QuickPill(
                            icon = Icons.Rounded.Favorite,
                            label = "${stringResource(R.string.home_quick_favorites)} (${libraryState.favoriteTracks.size})",
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenFavorites,
                            testTag = "quick_favorites_pill"
                        )
                    }
                    item {
                        QuickPill(
                            icon = Icons.Rounded.History,
                            label = stringResource(R.string.home_quick_recent),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = onOpenRecent,
                            testTag = "quick_recent_pill"
                        )
                    }
                    item {
                        QuickPill(
                            icon = Icons.Rounded.TrendingUp,
                            label = stringResource(R.string.home_quick_top),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = onOpenTop,
                            testTag = "quick_top_pill"
                        )
                    }
                    item {
                        QuickPill(
                            icon = Icons.Rounded.FolderOpen,
                            label = stringResource(R.string.home_quick_import),
                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onImportFiles,
                            testTag = "quick_import_pill"
                        )
                    }
                }
            }

            if (libraryState.allTracks.isEmpty()) {
                item(key = "empty_home") {
                    EmptyLibraryCard(
                        hasPermission = libraryState.hasAudioPermission,
                        permissionDeniedOnce = libraryState.permissionDeniedOnce,
                        onRequestPermission = onRequestPermission,
                        onImportFiles = onImportFiles,
                        onRescan = onRescan
                    )
                }
            } else {
                // Quick library summary metric strip
                item(key = "stats_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniStatCard(
                            value = "${libraryState.allTracks.size}",
                            label = "Canciones",
                            modifier = Modifier.weight(1f)
                        )
                        MiniStatCard(
                            value = "${libraryState.albums.size}",
                            label = "Álbumes",
                            modifier = Modifier.weight(1f)
                        )
                        MiniStatCard(
                            value = "${libraryState.artists.size}",
                            label = "Artistas",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Recently played carousel
                if (libraryState.recentTracks.isNotEmpty()) {
                    item(key = "recent_header") {
                        SectionTitle(
                            title = stringResource(R.string.home_recently_played),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                    item(key = "recent_carousel") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = libraryState.recentTracks.take(12),
                                key = { _, track -> "rec_${track.uri}" }
                            ) { idx, track ->
                                RecentTrackCard(
                                    track = track,
                                    isActive = playbackState.currentTrack?.uri == track.uri,
                                    onClick = { onPlayTracks(libraryState.recentTracks, idx, false) }
                                )
                            }
                        }
                    }
                }

                // Most played or newest additions
                val hasMostPlayed = libraryState.mostPlayedTracks.isNotEmpty()
                val featuredTracks = if (hasMostPlayed) {
                    libraryState.mostPlayedTracks.take(8)
                } else {
                    libraryState.allTracks.take(10)
                }

                item(key = "featured_header") {
                    SectionTitle(
                        title = if (hasMostPlayed) {
                            stringResource(R.string.home_most_played)
                        } else {
                            "Tu música lista para sonar"
                        },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }

                itemsIndexed(
                    items = featuredTracks,
                    key = { _, track -> "feat_${track.uri}" },
                    contentType = { _, _ -> "track_row" }
                ) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isActive = playbackState.currentTrack?.uri == track.uri,
                        isPlaying = playbackState.isPlaying,
                        isFavorite = track.uri in libraryState.favoriteUris,
                        onClick = { onPlayTracks(featuredTracks, idx, false) },
                        onMoreClick = { onTrackMoreClick(track) },
                        onToggleFavorite = { onToggleFavorite(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPill(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MiniStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecentTrackCard(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        TrackArtwork(
            artworkUri = track.artworkUri,
            contentDescription = stringResource(R.string.cd_album_art),
            cornerRadius = 16.dp,
            modifier = Modifier.size(132.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${track.artist} · ${formatDuration(track.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}
