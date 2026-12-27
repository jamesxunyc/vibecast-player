package com.cartune.player.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cartune.player.CarTuneApplication
import com.cartune.player.ui.components.MiniPlayerBar
import com.cartune.player.ui.screens.EqualizerScreen
import com.cartune.player.ui.screens.LibraryScreen
import com.cartune.player.ui.screens.NowPlayingScreen
import com.cartune.player.ui.theme.CarTuneTheme

private object Routes {
    const val LIBRARY = "library"
    const val NOW_PLAYING = "now_playing"
    const val EQUALIZER = "equalizer"
}

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as CarTuneApplication).container.castManager.initialize()

        setContent {
            CarTuneTheme {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }

                val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
                val visibleSongs by viewModel.visibleSongs.collectAsStateWithLifecycle()
                val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
                val allFolders by viewModel.allFolders.collectAsStateWithLifecycle()
                val visibleFolders by viewModel.visibleFolders.collectAsStateWithLifecycle()
                val minDurationSec by viewModel.minDurationSec.collectAsStateWithLifecycle()
                val autoVolumePercent by viewModel.autoVolumePercent.collectAsStateWithLifecycle()
                val isAndroidAutoConnected by viewModel.isAndroidAutoConnected.collectAsStateWithLifecycle()
                val playlists by viewModel.playlists.collectAsStateWithLifecycle()
                val favoriteSongIds by viewModel.favoriteSongIds.collectAsStateWithLifecycle()
                val favoriteSongIdsOrdered by viewModel.favoriteSongIdsOrdered.collectAsStateWithLifecycle()
                val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
                val discoState by viewModel.discoState.collectAsStateWithLifecycle()
                val castState by viewModel.castState.collectAsStateWithLifecycle()
                val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()

                var hasAudioPermission by remember { mutableStateOf(checkAudioPermission()) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    hasAudioPermission = checkAudioPermission()
                    if (hasAudioPermission) {
                        viewModel.refreshLibrary()
                    }
                }

                val consentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onFileConsentResult(result.resultCode == Activity.RESULT_OK)
                }

                val requestPermissions = {
                    val perms = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.READ_MEDIA_AUDIO)
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            add(Manifest.permission.READ_EXTERNAL_STORAGE)
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                        }
                    }.toTypedArray()
                    permissionLauncher.launch(perms)
                }

                LaunchedEffect(Unit) {
                    if (hasAudioPermission) {
                        viewModel.refreshLibrary()
                    } else {
                        requestPermissions()
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.snackbarMessages.collect { message ->
                        snackbarHostState.showSnackbar(message)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.consentRequests.collect { intentSender ->
                        consentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }
                }

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (currentRoute == Routes.LIBRARY && playbackState.currentSong != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                                onClick = { navController.navigate(Routes.NOW_PLAYING) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.LIBRARY,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(Routes.LIBRARY) {
                                LibraryScreen(
                                    hasAudioPermission = hasAudioPermission,
                                    songs = visibleSongs,
                                    allSongs = allSongs,
                                    allFolders = allFolders,
                                    visibleFolders = visibleFolders,
                                    minDurationSec = minDurationSec,
                                    autoVolumePercent = autoVolumePercent,
                                    isAndroidAutoConnected = isAndroidAutoConnected,
                                    playlists = playlists,
                                    favoriteSongIds = favoriteSongIds,
                                    favoriteSongIdsOrdered = favoriteSongIdsOrdered,
                                    currentPlayingSongId = playbackState.currentSong?.id,
                                    equalizerState = equalizerState,
                                    castState = castState,
                                    isScanning = isScanning,
                                    onRequestPermission = requestPermissions,
                                    onRefresh = viewModel::refreshLibrary,
                                    onSetMinDurationSec = viewModel::setMinDurationSec,
                                    onSetAutoVolumePercent = viewModel::setAutoVolumePercent,
                                    onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                                    onPlaySongs = viewModel::playSongs,
                                    onPlayNext = viewModel::playNext,
                                    onAddToQueue = viewModel::addToQueue,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onToggleFolderExcluded = { folder ->
                                        viewModel.setFolderExcluded(folder.path, !folder.isExcluded)
                                    },
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddSongsToPlaylist = viewModel::addSongsToPlaylist,
                                    onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                                    onMoveSongInPlaylist = viewModel::moveSongInPlaylist,
                                    onRenameSong = viewModel::renameSong,
                                    onDeleteSongs = viewModel::deleteSongs
                                )
                            }

                            composable(Routes.NOW_PLAYING) {
                                val currentSong = playbackState.currentSong
                                NowPlayingScreen(
                                    playbackState = playbackState,
                                    equalizerState = equalizerState,
                                    discoState = discoState,
                                    audioBeatAnalyzer = viewModel.audioBeatAnalyzer,
                                    castState = castState,
                                    isCurrentSongLiked = currentSong != null && currentSong.id in favoriteSongIds,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onBack = { navController.popBackStack() },
                                    onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                                    onToggleDisco = viewModel::toggleDiscoEnabled,
                                    onCycleDiscoStyle = viewModel::cycleDiscoStyle,
                                    onToggleDiscoIntensity = viewModel::toggleDiscoIntensity,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSeekTo = viewModel::seekTo,
                                    onSkipNext = viewModel::skipNext,
                                    onSkipPrevious = viewModel::skipPrevious,
                                    onCycleRepeatMode = viewModel::cycleRepeatMode,
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                                    onMoveQueueItem = viewModel::moveQueueItem,
                                    onRemoveFromQueue = viewModel::removeFromQueue
                                )
                            }

                            composable(Routes.EQUALIZER) {
                                EqualizerScreen(
                                    state = equalizerState,
                                    castState = castState,
                                    onBack = { navController.popBackStack() },
                                    onSetEnabled = viewModel::setEqEnabled,
                                    onSelectPreset = viewModel::selectEqPreset,
                                    onBandGainChange = viewModel::setEqBandGain,
                                    onPreampChange = viewModel::setEqPreamp,
                                    onResetFlat = viewModel::resetEqFlat,
                                    onSaveCustomPreset = viewModel::saveCustomEqPreset,
                                    onDeleteCustomPreset = viewModel::deleteCustomEqPreset
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkAudioPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }
}
