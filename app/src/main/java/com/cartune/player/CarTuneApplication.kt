package com.cartune.player

import android.app.Application
import com.cartune.player.audio.EqualizerAudioProcessor
import com.cartune.player.cast.AndroidCastMediaResolver
import com.cartune.player.cast.CastManager
import com.cartune.player.cast.LocalCastHttpServer
import com.cartune.player.data.local.db.CarTuneDatabase
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.repository.EqualizerRepository
import com.cartune.player.data.repository.FavoriteRepository
import com.cartune.player.data.repository.FileOperationsManager
import com.cartune.player.data.repository.LocalMusicRepository
import com.cartune.player.data.repository.PlaylistRepository

class AppContainer(application: Application) {
    val database: CarTuneDatabase = CarTuneDatabase.create(application)
    val preferencesManager: PreferencesManager = PreferencesManager(application)
    val equalizerAudioProcessor: EqualizerAudioProcessor = EqualizerAudioProcessor()

    val localMusicRepository: LocalMusicRepository = LocalMusicRepository(
        context = application,
        excludedFolderDao = database.excludedFolderDao()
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
