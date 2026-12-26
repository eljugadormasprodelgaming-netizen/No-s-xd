package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.Track
import com.example.ui.OndaViewModel
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.TrackActionsSheet
import com.example.ui.components.TrackDetailsDialog
import com.example.ui.screens.FloatingMiniPlayer
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartPlaylistKind
import com.example.ui.theme.OndaTheme

private enum class OndaDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    LIBRARY(R.string.nav_library, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
    PLAYLISTS(R.string.nav_playlists, Icons.AutoMirrored.Rounded.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic, "nav_playlists"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {

    private var pendingViewUri: android.net.Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingViewUri = extractAudioUri(intent)

        val appContainer = (application as OndaApp).container
        setContent {
            val viewModel: OndaViewModel = viewModel(factory = OndaViewModel.Factory(appContainer))
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                pendingViewUri?.let {
                    viewModel.handleIncomingViewUri(it)
                    pendingViewUri = null
                }
            }

            OndaTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor
            ) {
                OndaRootApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractAudioUri(intent)?.let { uri ->
            pendingViewUri = uri
        }
    }

    private fun extractAudioUri(intent: Intent?): android.net.Uri? {
        return if (intent?.action == Intent.ACTION_VIEW) intent.data else null
    }
}

@Composable
private fun OndaRootApp(viewModel: OndaViewModel) {
    val context = LocalContext.current
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var currentDestination by remember { mutableStateOf(OndaDestination.HOME) }
    var pendingSmartPlaylist by remember { mutableStateOf<SmartPlaylistKind?>(null) }

    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    var actionSheetTarget by remember { mutableStateOf<Pair<Track, Long?>?>(null) }
    var addToPlaylistTarget by remember { mutableStateOf<Track?>(null) }
    var detailsTarget by remember { mutableStateOf<Track?>(null) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val audioGranted = result[audioPermission] == true
        viewModel.onPermissionResult(audioGranted)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioUris(uris, autoPlayFirst = playbackState.currentTrack == null)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setInitialPermissionState(granted)
    }

    LaunchedEffect(viewModel.toastMessage) {
        viewModel.toastMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(playbackState.errorMessage) {
        playbackState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearPlaybackError()
        }
    }

    val requestAudioPermissions: () -> Unit = {
        val perms = buildList {
            add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }

    val launchImportPicker: () -> Unit = {
        filePickerLauncher.launch(arrayOf("audio/*"))
    }

    val cycleSpeed: () -> Unit = {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val currentIdx = speeds.indexOfFirst { kotlin.math.abs(it - playbackState.playbackSpeed) < 0.05f }
        val next = speeds[(currentIdx + 1) % speeds.size]
        viewModel.setPlaybackSpeed(next)
    }

    val hasMiniPlayer = playbackState.currentTrack != null
    val miniPlayerSpace = if (hasMiniPlayer) 78.dp else 0.dp

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useRail) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedVisibility(
                                visible = hasMiniPlayer,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                FloatingMiniPlayer(
                                    playbackState = playbackState,
                                    onExpand = { showNowPlaying = true },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSkipNext = viewModel::skipNext
                                )
                            }
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                OndaDestination.entries.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            OndaDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        val contentBottomPadding = if (useRail) miniPlayerSpace else innerPadding.calculateBottomPadding()

                        when (currentDestination) {
                            OndaDestination.HOME -> HomeScreen(
                                libraryState = libraryState,
                                playbackState = playbackState,
                                bottomPadding = contentBottomPadding,
                                onRequestPermission = requestAudioPermissions,
                                onImportFiles = launchImportPicker,
                                onRescan = viewModel::rescanDevice,
                                onPlayTracks = viewModel::playTracks,
                                onShuffleAll = viewModel::playShuffleAll,
                                onOpenFavorites = {
                                    pendingSmartPlaylist = SmartPlaylistKind.FAVORITES
                                    currentDestination = OndaDestination.PLAYLISTS
                                },
                                onOpenRecent = {
                                    pendingSmartPlaylist = SmartPlaylistKind.RECENT
                                    currentDestination = OndaDestination.PLAYLISTS
                                },
                                onOpenTop = {
                                    pendingSmartPlaylist = SmartPlaylistKind.MOST_PLAYED
                                    currentDestination = OndaDestination.PLAYLISTS
                                },
                                onOpenEqualizer = { showEqualizerSheet = true },
                                onTrackMoreClick = { track -> actionSheetTarget = track to null },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenNowPlaying = { showNowPlaying = true }
                            )

                            OndaDestination.LIBRARY -> LibraryScreen(
                                libraryState = libraryState,
                                playbackState = playbackState,
                                bottomPadding = contentBottomPadding,
                                onSearchChange = viewModel::setSearchQuery,
                                onTabChange = viewModel::setLibraryTab,
                                onSortChange = viewModel::setSort,
                                onRequestPermission = requestAudioPermissions,
                                onImportFiles = launchImportPicker,
                                onRescan = viewModel::rescanDevice,
                                onPlayTracks = viewModel::playTracks,
                                onTrackMoreClick = { track -> actionSheetTarget = track to null },
                                onToggleFavorite = viewModel::toggleFavorite
                            )

                            OndaDestination.PLAYLISTS -> PlaylistsScreen(
                                libraryState = libraryState,
                                playbackState = playbackState,
                                bottomPadding = contentBottomPadding,
                                initialSmartPlaylist = pendingSmartPlaylist,
                                onConsumeInitialSmartPlaylist = { pendingSmartPlaylist = null },
                                onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                onRenamePlaylist = viewModel::renamePlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onPlayTracks = viewModel::playTracks,
                                onTrackMoreClick = { track, plId -> actionSheetTarget = track to plId },
                                onToggleFavorite = viewModel::toggleFavorite
                            )

                            OndaDestination.SETTINGS -> SettingsScreen(
                                preferences = prefs,
                                playbackState = playbackState,
                                trackCount = libraryState.allTracks.size,
                                bottomPadding = contentBottomPadding,
                                onThemeModeChange = viewModel::setThemeMode,
                                onDynamicColorChange = viewModel::setDynamicColor,
                                onSkipShortClipsChange = viewModel::setSkipShortClips,
                                onOpenEqualizer = { showEqualizerSheet = true },
                                onOpenSleepTimer = { showSleepTimerSheet = true },
                                onSpeedChange = viewModel::setPlaybackSpeed,
                                onRescan = viewModel::rescanDevice,
                                onImportFiles = launchImportPicker
                            )
                        }

                        if (useRail && hasMiniPlayer) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                onExpand = { showNowPlaying = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }

            // Full-screen Now Playing overlay
            AnimatedVisibility(
                visible = showNowPlaying && playbackState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                val activeUri = playbackState.currentTrack?.uri
                NowPlayingScreen(
                    playbackState = playbackState,
                    isFavorite = activeUri != null && activeUri in libraryState.favoriteUris,
                    onCollapse = { showNowPlaying = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSkipNext = viewModel::skipNext,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToPlaylist = { addToPlaylistTarget = it },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenEqualizer = { showEqualizerSheet = true },
                    onOpenSleepTimer = { showSleepTimerSheet = true },
                    onCycleSpeed = cycleSpeed
                )
            }
        }
    }

    // Bottom sheets & dialogs
    actionSheetTarget?.let { (track, playlistId) ->
        TrackActionsSheet(
            track = track,
            isFavorite = track.uri in libraryState.favoriteUris,
            onDismiss = { actionSheetTarget = null },
            onPlayNow = { viewModel.playTracks(listOf(track), 0, false) },
            onPlayNext = { viewModel.addNextInQueue(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onToggleFavorite = { viewModel.toggleFavorite(track) },
            onAddToPlaylist = { addToPlaylistTarget = track },
            onShowDetails = { detailsTarget = track },
            onRemoveFromPlaylist = playlistId?.let { id ->
                { viewModel.removeTrackFromPlaylist(id, track.uri) }
            }
        )
    }

    addToPlaylistTarget?.let { track ->
        AddToPlaylistDialog(
            playlists = libraryState.playlists,
            onDismiss = { addToPlaylistTarget = null },
            onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, track) },
            onCreateNewWithTrack = { name -> viewModel.createPlaylist(name, track.uri) }
        )
    }

    detailsTarget?.let { track ->
        TrackDetailsDialog(
            track = track,
            onDismiss = { detailsTarget = null }
        )
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            playbackState = playbackState,
            onDismiss = { showQueueSheet = false },
            onSelectIndex = viewModel::playQueueItemAt,
            onMoveItem = viewModel::moveQueueItem,
            onRemoveItem = viewModel::removeFromQueue,
            onClearQueue = viewModel::clearQueue
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            state = equalizerState,
            onDismiss = { showEqualizerSheet = false },
            onToggleEnabled = viewModel::setEqEnabled,
            onSelectPreset = viewModel::applyEqPreset,
            onBandChange = viewModel::setEqBandLevel,
            onBassBoostChange = viewModel::setBassBoost,
            onReset = viewModel::resetEq
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingSec = playbackState.sleepTimerRemainingSec,
            endOfTrack = playbackState.sleepTimerEndOfTrack,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = viewModel::setSleepTimerMinutes,
            onSelectEndOfTrack = viewModel::setSleepTimerEndOfTrack,
            onCancel = viewModel::cancelSleepTimer
        )
    }
}
