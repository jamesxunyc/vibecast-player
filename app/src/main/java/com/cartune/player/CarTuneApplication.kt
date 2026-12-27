package com.cartune.player

import android.app.Application
import com.cartune.player.audio.AudioBeatAnalyzer
import com.cartune.player.audio.EqualizerAudioProcessor
import com.cartune.player.cast.AndroidCastMediaResolver
import com.cartune.player.cast.CastManager
import com.cartune.player.cast.LocalCastHttpServer
import com.cartune.player.data.local.db.CarTuneDatabase
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.repository.DiscoRepository
import com.cartune.player.data.repository.EqualizerRepository
import com.cartune.player.data.repository.FavoriteRepository
import com.cartune.player.data.repository.FileOperationsManager
import com.cartune.player.data.repository.LocalMusicRepository
import com.cartune.player.data.repository.PlaylistRepository
import kotlinx.coroutines.flow.MutableStateFlow

data class LivePlaybackSnapshot(
    val title: String = "No Track Playing",
    val artist: String = "VibeCast Player",
    val isPlaying: Boolean = false,
    val isCasting: Boolean = false
)

class AppContainer(application: Application) {
    val database: CarTuneDatabase = CarTuneDatabase.create(application)
    val preferencesManager: PreferencesManager = PreferencesManager(application)
    val audioBeatAnalyzer: AudioBeatAnalyzer = AudioBeatAnalyzer()
    val equalizerAudioProcessor: EqualizerAudioProcessor = EqualizerAudioProcessor(audioBeatAnalyzer)
    val discoRepository: DiscoRepository = DiscoRepository(preferencesManager)
    val livePlaybackState = MutableStateFlow(LivePlaybackSnapshot())
    val autoVolumePercent = MutableStateFlow(PreferencesManager.DEFAULT_AUTO_VOLUME_PERCENT)
    val isAndroidAutoConnected = MutableStateFlow(false)
    @Volatile
    var onTogglePlayPauseFromCar: (() -> Unit)? = null

    val localMusicRepository: LocalMusicRepository = LocalMusicRepository(
        context = application,
        excludedFolderDao = database.excludedFolderDao(),
        preferencesManager = preferencesManager
    )

    val playlistRepository: PlaylistRepository = PlaylistRepository(
        playlistDao = database.playlistDao(),
        localMusicRepository = localMusicRepository
    )

    val favoriteRepository: FavoriteRepository = FavoriteRepository(
        favoriteDao = database.favoriteDao(),
        localMusicRepository = localMusicRepository
    )

    val equalizerRepository: EqualizerRepository = EqualizerRepository(
        preferencesManager = preferencesManager,
        eqPresetDao = database.eqPresetDao(),
        audioProcessor = equalizerAudioProcessor
    )

    val fileOperationsManager: FileOperationsManager = FileOperationsManager(
        context = application,
        localMusicRepository = localMusicRepository,
        playlistRepository = playlistRepository,
        favoriteRepository = favoriteRepository
    )

    val localCastHttpServer: LocalCastHttpServer = LocalCastHttpServer(
        resolver = AndroidCastMediaResolver(
            context = application,
            localMusicRepository = localMusicRepository
        )
    )

    val castManager: CastManager = CastManager(
        context = application,
        localCastHttpServer = localCastHttpServer
    )
}

class CarTuneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
