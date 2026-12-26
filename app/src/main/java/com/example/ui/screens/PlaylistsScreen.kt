package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PlaybackUiState
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.ui.LibraryUiState
import com.example.ui.components.CreateRenamePlaylistDialog
import com.example.ui.components.LocalDrawableBanner
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem

enum class SmartPlaylistKind {
    FAVORITES,
    RECENT,
    MOST_PLAYED
}

private sealed class SelectedPlaylist {
    data class Smart(val kind: SmartPlaylistKind) : SelectedPlaylist()
    data class Custom(val id: Long) : SelectedPlaylist()
}

@Composable
fun PlaylistsScreen(
    libraryState: LibraryUiState,
    playbackState: PlaybackUiState,
    bottomPadding: Dp,
    initialSmartPlaylist: SmartPlaylistKind? = null,
    onConsumeInitialSmartPlaylist: () -> Unit = {},
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onTrackMoreClick: (Track, Long?) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    var selected by remember(initialSmartPlaylist) {
        mutableStateOf<SelectedPlaylist?>(
            initialSmartPlaylist?.let {
                onConsumeInitialSmartPlaylist()
                SelectedPlaylist.Smart(it)
            }
        )
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }

    if (showCreateDialog) {
        CreateRenamePlaylistDialog(
            title = stringResource(R.string.playlists_create_title),
            confirmLabel = stringResource(R.string.playlists_create_action),
            onDismiss = { showCreateDialog = false },
            onConfirm = onCreatePlaylist
        )
    }

    renameTarget?.let { target ->
        CreateRenamePlaylistDialog(
            title = stringResource(R.string.playlists_rename_title),
            initialName = target.name,
            confirmLabel = stringResource(R.string.playlists_save_action),
            onDismiss = { renameTarget = null },
            onConfirm = { newName -> onRenamePlaylist(target.id, newName) }
        )
    }

    val currentSelected = selected
    if (currentSelected != null) {
        BackHandler { selected = null }

        val byUri = remember(libraryState.allTracks) {
            libraryState.allTracks.associateBy { it.uri }
        }
        val title: String
        val tracks: List<Track>
        val customPlaylist: PlaylistSummary?

        when (currentSelected) {
            is SelectedPlaylist.Smart -> {
                customPlaylist = null
                when (currentSelected.kind) {
                    SmartPlaylistKind.FAVORITES -> {
                        title = stringResource(R.string.home_quick_favorites)
                        tracks = libraryState.favoriteTracks
                    }
                    SmartPlaylistKind.RECENT -> {
                        title = stringResource(R.string.home_recently_played)
                        tracks = libraryState.recentTracks
                    }
                    SmartPlaylistKind.MOST_PLAYED -> {
                        title = stringResource(R.string.home_most_played)
                        tracks = libraryState.mostPlayedTracks
                    }
                }
            }
            is SelectedPlaylist.Custom -> {
                val found = libraryState.playlists.find { it.id == currentSelected.id }
                customPlaylist = found
                title = found?.name ?: "Lista"
                tracks = found?.trackUris?.mapNotNull { byUri[it] }.orEmpty()
            }
        }

        PlaylistDetailContent(
            title = title,
            tracks = tracks,
            isFavorites = currentSelected is SelectedPlaylist.Smart && currentSelected.kind == SmartPlaylistKind.FAVORITES,
            customPlaylist = customPlaylist,
            playbackState = playbackState,
            favoriteUris = libraryState.favoriteUris,
            bottomPadding = bottomPadding,
            onBack = { selected = null },
            onRename = { customPlaylist?.let { renameTarget = it } },
            onDelete = {
                customPlaylist?.let {
                    onDeletePlaylist(it.id)
                    selected = null
                }
            },
            onPlayTracks = onPlayTracks,
            onTrackMoreClick = { track -> onTrackMoreClick(track, customPlaylist?.id) },
            onToggleFavorite = onToggleFavorite,
            modifier = modifier
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding + 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.nav_playlists),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        TextButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("playlists_new_button")
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.playlists_create_new))
                        }
                    }
                }

                item(key = "smart_title") {
                    Text(
                        text = stringResource(R.string.playlists_smart_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }

                item(key = "smart_grid") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SmartCoverCard(
                            title = stringResource(R.string.home_quick_favorites),
                            count = libraryState.favoriteTracks.size,
                            coverResId = R.drawable.img_cover_favorites,
                            icon = Icons.Rounded.Favorite,
                            onClick = { selected = SelectedPlaylist.Smart(SmartPlaylistKind.FAVORITES) },
                            modifier = Modifier.weight(1f)
                        )
                        SmartCoverCard(
                            title = stringResource(R.string.home_quick_top),
                            count = libraryState.mostPlayedTracks.size,
                            coverResId = R.drawable.img_cover_top,
                            icon = Icons.Rounded.TrendingUp,
                            onClick = { selected = SelectedPlaylist.Smart(SmartPlaylistKind.MOST_PLAYED) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "recent_row_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clickable { selected = SelectedPlaylist.Smart(SmartPlaylistKind.RECENT) }
                            .testTag("smart_playlist_recent")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_recently_played),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${libraryState.recentTracks.size} canciones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                item(key = "custom_title") {
                    Text(
                        text = stringResource(R.string.playlists_custom_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)
                    )
                }

                if (libraryState.playlists.isEmpty()) {
                    item(key = "empty_custom") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clickable { showCreateDialog = true }
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.playlists_no_custom),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    val byUri = libraryState.allTracks.associateBy { it.uri }
                    items(libraryState.playlists, key = { it.id }) { pl ->
                        val coverUri = pl.trackUris.firstNotNullOfOrNull { byUri[it]?.artworkUri }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clickable { selected = SelectedPlaylist.Custom(pl.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(
                                    artworkUri = coverUri,
                                    contentDescription = pl.name,
                                    cornerRadius = 14.dp,
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.trackUris.size} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { renameTarget = pl }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.playlists_rename_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = bottomPadding + 16.dp)
                .testTag("create_playlist_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.playlists_create_new))
        }
    }
}

@Composable
private fun SmartCoverCard(
    title: String,
    count: Int,
    coverResId: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1.1f)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        LocalDrawableBanner(
            resId = coverResId,
            contentDescription = title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.78f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "$count canciones",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    title: String,
    tracks: List<Track>,
    isFavorites: Boolean,
    customPlaylist: PlaylistSummary?,
    playbackState: PlaybackUiState,
    favoriteUris: Set<String>,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (customPlaylist != null) {
                        IconButton(onClick = onRename) {
                            Icon(Icons.Rounded.Edit, stringResource(R.string.playlists_rename_title))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                stringResource(R.string.playlists_delete_action),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (isFavorites) stringResource(R.string.empty_favorites_title)
                            else stringResource(R.string.empty_playlist_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isFavorites) stringResource(R.string.empty_favorites_subtitle)
                            else stringResource(R.string.empty_playlist_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onPlayTracks(tracks, 0, false) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.library_play_all))
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    onPlayTracks(tracks, tracks.indices.random(), true)
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.library_shuffle_all), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = tracks,
                    key = { _, t -> "pl_${t.uri}" }
                ) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isActive = playbackState.currentTrack?.uri == track.uri,
                        isPlaying = playbackState.isPlaying,
                        isFavorite = track.uri in favoriteUris,
                        onClick = { onPlayTracks(tracks, idx, false) },
                        onMoreClick = { onTrackMoreClick(track) },
                        onToggleFavorite = { onToggleFavorite(track) }
                    )
                }
            }
        }
    }
}
