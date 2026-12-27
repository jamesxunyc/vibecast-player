package com.cartune.player.service

import android.app.PendingIntent
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.cartune.player.CarTuneApplication
import com.cartune.player.LivePlaybackSnapshot
import com.cartune.player.audio.AudioBeatAnalyzer
import com.cartune.player.audio.CarTuneRenderersFactory
import com.cartune.player.cast.LocalCastMediaItemConverter
import com.cartune.player.data.local.prefs.LastQueueSnapshot
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.Song
import com.cartune.player.data.model.localizedContext
import com.cartune.player.data.repository.PlaybackLogic
import com.cartune.player.ui.MainActivity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var exoPlayer: ExoPlayer
    private var castPlayer: CastPlayer? = null
    private lateinit var activePlayer: Player
    private lateinit var eqMetadataPlayer: EqMetadataPlayer
    private lateinit var mediaLibrarySession: MediaLibrarySession
    private lateinit var artworkProvider: AutoArtworkProvider
    private val discoArtworkRenderer = DiscoArtworkRenderer()

    @Volatile
    private var currentDiscoArtworkBytes: ByteArray? = null
    private var discoArtworkJob: Job? = null

    @Volatile
    private var activeSourceKey: String = ""

    @Volatile
    private var activeSourceLabel: String = ""

    private var carConnection: CarConnection? = null
    private var isCarConnectionActive: Boolean = false
    private val carConnectionObserver = Observer<Int> { type ->
        isCarConnectionActive = type == CarConnection.CONNECTION_TYPE_PROJECTION ||
            type == CarConnection.CONNECTION_TYPE_NATIVE
        refreshAndroidAutoConnectedState()
    }

    private val appContainer
        get() = (application as CarTuneApplication).container

    override fun onCreate() {
        super.onCreate()
        appContainer.castManager.initialize()
        artworkProvider = AutoArtworkProvider(this)

        val renderersFactory = CarTuneRenderersFactory(
            context = this,
            equalizerAudioProcessor = appContainer.equalizerAudioProcessor
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        castPlayer = try {
            val converter = LocalCastMediaItemConverter(
                localMusicRepository = appContainer.localMusicRepository,
                localCastHttpServer = appContainer.localCastHttpServer
            )
            val remoteCastPlayer = RemoteCastPlayer.Builder(this)
                .setMediaItemConverter(converter)
                .build()
            CastPlayer.Builder(this)
                .setLocalPlayer(exoPlayer)
                .setRemotePlayer(remoteCastPlayer)
                .build()
        } catch (_: Exception) {
            null
        }
        activePlayer = castPlayer ?: exoPlayer

        eqMetadataPlayer = EqMetadataPlayer(
            exoPlayer = activePlayer,
            eqStateProvider = { appContainer.equalizerRepository.state.value },
            discoArtworkProvider = { currentDiscoArtworkBytes },
            contextProvider = { uiCtx() }
        )

        appContainer.onTogglePlayPauseFromCar = {
            serviceScope.launch {
                if (activePlayer.isPlaying) {
                    activePlayer.pause()
                } else {
                    if (activePlayer.playbackState == Player.STATE_IDLE && activePlayer.mediaItemCount > 0) {
                        activePlayer.prepare()
                    }
                    activePlayer.play()
                }
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, eqMetadataPlayer, LibrarySessionCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        updateMediaButtonPreferences()

        activePlayer.addListener(object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) {
                serviceScope.launch {
                    appContainer.preferencesManager.setRepeatMode(repeatMode)
                }
                updateMediaButtonPreferences()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                serviceScope.launch {
                    appContainer.preferencesManager.setShuffleEnabled(shuffleModeEnabled)
                }
                updateMediaButtonPreferences()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateMediaButtonPreferences()
                publishLivePlaybackSnapshot()
                persistCurrentQueueSnapshot()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (activePlayer.mediaItemCount > 0) {
                    persistCurrentQueueSnapshot()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                publishLivePlaybackSnapshot()
                syncDiscoArtworkLoop()
                if (!isPlaying && activePlayer.mediaItemCount > 0) {
                    persistCurrentQueueSnapshot()
                }
            }
        })

        serviceScope.launch {
            val prefs = appContainer.preferencesManager.playbackPrefs.first()
            activePlayer.repeatMode = prefs.repeatMode
            activePlayer.shuffleModeEnabled = prefs.shuffleEnabled
            updateMediaButtonPreferences()
            restoreLastQueueIfEmpty()
        }

        serviceScope.launch {
            appContainer.equalizerRepository.state.collect { eqState ->
                updateMediaButtonPreferences()
                eqMetadataPlayer.refreshEqMetadata()
                val eqCount = eqState.presets.size + 5
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_EQUALIZER, eqCount, null)
            }
        }

        serviceScope.launch {
            appContainer.discoRepository.state.collect {
                val eqCount = appContainer.equalizerRepository.state.value.presets.size + 5
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_EQUALIZER, eqCount, null)
                syncDiscoArtworkLoop()
            }
        }

        serviceScope.launch {
            appContainer.preferencesManager.autoVolumePercent.collect { percent ->
                appContainer.autoVolumePercent.value = percent
                applyEffectiveVolume()
                val eqCount = appContainer.equalizerRepository.state.value.presets.size + 5
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_EQUALIZER, eqCount, null)
            }
        }

        try {
            carConnection = CarConnection(this).also { conn ->
                conn.type.observeForever(carConnectionObserver)
            }
        } catch (_: Exception) {
            // Fall back to UiModeManager + connected controller package checks.
        }
        refreshAndroidAutoConnectedState()

        serviceScope.launch {
            appContainer.castManager.castState.collect {
                publishLivePlaybackSnapshot()
            }
        }

        serviceScope.launch {
            appContainer.favoriteRepository.favoriteSongIdsOrdered.collect { favIds ->
                updateMediaButtonPreferences()
                val userCount = appContainer.playlistRepository.playlists.value.size
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.TAB_PLAYLISTS,
                    userCount + 4,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.CAT_PLAYLISTS,
                    userCount + 4,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.RECENT_ROOT_ID,
                    1,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.PREFIX_PLAYLIST + MediaBrowseTree.SMART_PLAYLIST_FAVORITES,
                    favIds.size + 1,
                    null
                )
            }
        }

        serviceScope.launch {
            appContainer.localMusicRepository.visibleSongs.collect { songs ->
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_LIBRARY, 5, null)
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.CAT_ALL_SONGS, songs.size + 1, null)
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.CAT_ALBUMS,
                    MediaBrowseTree.groupByAlbum(songs).size,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.CAT_ARTISTS,
                    MediaBrowseTree.groupByArtist(songs).size,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.PREFIX_PLAYLIST + MediaBrowseTree.SMART_PLAYLIST_RECENT,
                    songs.size + 1,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.PREFIX_PLAYLIST + MediaBrowseTree.SMART_PLAYLIST_ALL,
                    songs.size + 1,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.RECENT_ROOT_ID,
                    if (songs.isNotEmpty()) 1 else 0,
                    null
                )
            }
        }

        serviceScope.launch {
            appContainer.localMusicRepository.visibleFolders.collect { folders ->
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_FOLDERS, folders.size, null)
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.CAT_FOLDERS, folders.size, null)
                mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_LIBRARY, 5, null)
            }
        }

        serviceScope.launch {
            appContainer.playlistRepository.playlists.collect { playlists ->
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.TAB_PLAYLISTS,
                    playlists.size + 4,
                    null
                )
                mediaLibrarySession.notifyChildrenChanged(
                    MediaBrowseTree.CAT_PLAYLISTS,
                    playlists.size + 4,
                    null
                )
                playlists.forEach { playlist ->
                    mediaLibrarySession.notifyChildrenChanged(
                        MediaBrowseTree.PREFIX_PLAYLIST + playlist.id,
                        playlist.songIds.size + 1,
                        null
                    )
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentQueueSnapshot()
        if (!activePlayer.playWhenReady || activePlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        carConnection?.type?.removeObserver(carConnectionObserver)
        carConnection = null
        appContainer.isAndroidAutoConnected.value = false
        exoPlayer.volume = 1.0f
        persistCurrentQueueSnapshot()
        discoArtworkJob?.cancel()
        discoArtworkJob = null
        currentDiscoArtworkBytes = null
        discoArtworkRenderer.release()
        appContainer.onTogglePlayPauseFromCar = null
        mediaLibrarySession.release()
        val cp = castPlayer
        if (cp != null) {
            cp.release()
        } else {
            exoPlayer.release()
        }
        appContainer.localCastHttpServer.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun publishLivePlaybackSnapshot() {
        val currentItem = activePlayer.currentMediaItem
        val meta = currentItem?.mediaMetadata
        appContainer.livePlaybackState.value = LivePlaybackSnapshot(
            title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: "No Track Playing",
            artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "VibeCast Player",
            isPlaying = activePlayer.isPlaying,
            isCasting = appContainer.castManager.castState.value.isConnected
        )
    }

    private fun syncDiscoArtworkLoop() {
        if (!::eqMetadataPlayer.isInitialized) return
        val discoState = appContainer.discoRepository.state.value
        val shouldAnimate = discoState.enabled && activePlayer.isPlaying
        if (!shouldAnimate) {
            discoArtworkJob?.cancel()
            discoArtworkJob = null
            if (currentDiscoArtworkBytes != null) {
                currentDiscoArtworkBytes = null
                eqMetadataPlayer.refreshEqMetadata()
            }
            return
        }
        if (discoArtworkJob?.isActive == true) return

        val startMs = System.currentTimeMillis()
        discoArtworkJob = serviceScope.launch {
            while (isActive) {
                val state = appContainer.discoRepository.state.value
                if (!state.enabled || !activePlayer.isPlaying) break

                val nowMs = System.currentTimeMillis()
                val timeSec = (nowMs - startMs) / 1000f
                val rawEnergy = appContainer.audioBeatAnalyzer.snapshot()
                val isCasting = appContainer.castManager.castState.value.isConnected
                val energy = if (isCasting || nowMs - rawEnergy.timestampMs > 500L) {
                    AudioBeatAnalyzer.syntheticSnapshot(
                        nowMs = nowMs,
                        isParty = state.intensity == DiscoIntensity.PARTY
                    )
                } else {
                    rawEnergy
                }

                val frameBytes = withContext(Dispatchers.Default) {
                    discoArtworkRenderer.renderFrameBytes(
                        timeSec = timeSec,
                        energy = energy,
                        state = state
                    )
                }
                currentDiscoArtworkBytes = frameBytes
                eqMetadataPlayer.refreshEqMetadata()

                val intervalMs = if (state.intensity == DiscoIntensity.PARTY) 650L else 850L
                delay(intervalMs)
            }
            currentDiscoArtworkBytes = null
            eqMetadataPlayer.refreshEqMetadata()
        }
    }

    private fun updateMediaButtonPreferences() {
        if (!::mediaLibrarySession.isInitialized) return
        mediaLibrarySession.setMediaButtonPreferences(buildCommandButtons())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshAndroidAutoConnectedState()
        if (!::mediaLibrarySession.isInitialized) return
        updateMediaButtonPreferences()
        eqMetadataPlayer.refreshEqMetadata()
        mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.ROOT_ID, 4, null)
        mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.TAB_LIBRARY, 5, null)
        mediaLibrarySession.notifyChildrenChanged(
            MediaBrowseTree.TAB_EQUALIZER,
            appContainer.equalizerRepository.state.value.presets.size + 5,
            null
        )
        mediaLibrarySession.notifyChildrenChanged(
            MediaBrowseTree.TAB_PLAYLISTS,
            appContainer.playlistRepository.playlists.value.size + 4,
            null
        )
        mediaLibrarySession.notifyChildrenChanged(MediaBrowseTree.RECENT_ROOT_ID, 1, null)
    }

    private fun refreshAndroidAutoConnectedState() {
        val uiMode = getSystemService(UiModeManager::class.java)
        val inCarMode = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_CAR
        val hasCarController = ::mediaLibrarySession.isInitialized &&
            mediaLibrarySession.connectedControllers.any {
                PlaybackLogic.isAndroidAutoControllerPackage(it.packageName)
            }
        appContainer.isAndroidAutoConnected.value = inCarMode || hasCarController || isCarConnectionActive
        applyEffectiveVolume()
    }

    private fun applyEffectiveVolume() {
        if (!::exoPlayer.isInitialized) return
        exoPlayer.volume = PlaybackLogic.effectiveAutoVolume(
            volumePercent = appContainer.autoVolumePercent.value,
            isAndroidAutoConnected = appContainer.isAndroidAutoConnected.value
        )
    }

    private fun uiCtx(): Context = localizedContext()

    private fun buildCommandButtons(): List<CommandButton> {
        val ctx = uiCtx()
        val repeatMode = activePlayer.repeatMode
        val repeatIconRes = AutoIconResolver.repeatIconRes(repeatMode)
        val repeatLabel = AutoIconResolver.repeatDisplayName(repeatMode, ctx)

        val eqState = appContainer.equalizerRepository.state.value
        val eqIconRes = AutoIconResolver.eqIconRes(eqState.enabled, eqState.activePresetId)
        val eqLabel = AutoIconResolver.eqBadgeLabel(eqState, ctx)

        val currentSongId = activePlayer.currentMediaItem?.let { MediaBrowseTree.extractSongId(it) }
        val isLiked = currentSongId != null && appContainer.favoriteRepository.isFavorite(currentSongId)
        val shuffleEnabled = activePlayer.shuffleModeEnabled

        val buttonByAction = mapOf(
            ACTION_TOGGLE_SHUFFLE to CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(AutoIconResolver.shuffleIconRes(shuffleEnabled))
                .setDisplayName(AutoIconResolver.shuffleDisplayName(shuffleEnabled, ctx))
                .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .build(),
            ACTION_CYCLE_REPEAT to CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(repeatIconRes)
                .setDisplayName(repeatLabel)
                .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .build(),
            ACTION_CYCLE_EQ to CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(eqIconRes)
                .setDisplayName(eqLabel)
                .setSessionCommand(SessionCommand(ACTION_CYCLE_EQ, Bundle.EMPTY))
                .build(),
            ACTION_TOGGLE_LIKE to CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(AutoIconResolver.likeIconRes(isLiked))
                .setDisplayName(AutoIconResolver.likeDisplayName(isLiked, ctx))
                .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .build()
        )

        return AutoIconResolver.orderedActionIds(repeatMode).mapNotNull { buttonByAction[it] }
    }

    private inner class LibrarySessionCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val baseResult = super.onConnect(session, controller)
            val availableCommands = baseResult.availableSessionCommands.buildUpon()
                .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CYCLE_EQ, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(availableCommands)
                .setAvailablePlayerCommands(baseResult.availablePlayerCommands)
                .setMediaButtonPreferences(buildCommandButtons())
                .build()
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            refreshAndroidAutoConnectedState()
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            refreshAndroidAutoConnectedState()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                ACTION_CYCLE_REPEAT -> {
                    activePlayer.repeatMode = PlaybackLogic.nextRepeatMode(activePlayer.repeatMode)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_CYCLE_EQ -> {
                    appContainer.equalizerRepository.cycleNextPreset()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_TOGGLE_SHUFFLE -> {
                    activePlayer.shuffleModeEnabled = !activePlayer.shuffleModeEnabled
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_TOGGLE_LIKE -> {
                    val songId = activePlayer.currentMediaItem?.let { MediaBrowseTree.extractSongId(it) }
                    if (songId == null) {
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    } else {
                        serviceScope.future {
                            appContainer.favoriteRepository.toggleFavorite(songId)
                            updateMediaButtonPreferences()
                            SessionResult(SessionResult.RESULT_SUCCESS)
                        }
                    }
                }
                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            Log.d(
                TAG,
                "onGetLibraryRoot pkg=${browser.packageName} recent=${params?.isRecent} suggested=${params?.isSuggested}"
            )
            val rootExtras = Bundle().apply {
                params?.extras?.let { putAll(it) }
                putBoolean(CONTENT_STYLE_SUPPORTED_KEY, true)
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                )
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                )
            }
            val rootParams = LibraryParams.Builder()
                .setOffline(true)
                .setSuggested(params?.isSuggested == true)
                .setRecent(params?.isRecent == true)
                .setExtras(rootExtras)
                .build()
            val rootItem = if (params?.isRecent == true) {
                MediaBrowseTree.recentRootItem(uiCtx())
            } else {
                MediaBrowseTree.rootItem()
            }
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, rootParams))
        }

        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            return serviceScope.future {
                ensureLibraryLoaded()
                if (MediaBrowseTree.isKnownBrowsableNode(parentId)) {
                    LibraryResult.ofVoid(params)
                } else {
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
                }
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return serviceScope.future {
                ensureLibraryLoaded()
                val allChildren = resolveChildren(parentId)
                val paged = MediaBrowseTree.paginateItems(allChildren, page, pageSize)
                Log.d(TAG, "onGetChildren parent=$parentId total=${allChildren.size} returned=${paged.size}")
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return serviceScope.future {
                ensureLibraryLoaded()
                val item = resolveSingleItem(mediaId)
                if (item != null) {
                    LibraryResult.ofItem(item, null)
                } else {
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
                }
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            return serviceScope.future {
                ensureLibraryLoaded()
                val count = filterSongsByQuery(query).size
                session.notifySearchResultChanged(browser, query, count, params)
                LibraryResult.ofVoid(params)
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return serviceScope.future {
                ensureLibraryLoaded()
                val items = filterSongsByQuery(query).map { song ->
                    MediaBrowseTree.songToMediaItem(song, MediaBrowseTree.PLAY_ALL_PREFIX + song.id)
                }
                val paged = MediaBrowseTree.paginateItems(items, page, pageSize)
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            if (mediaItems.size == 1 && mediaItems[0].localConfiguration == null &&
                (mediaItems[0].requestMetadata.searchQuery != null || mediaItems[0].mediaId.isEmpty())
            ) {
                return serviceScope.future {
                    ensureLibraryLoaded()
                    val voiceResult = handleVoiceSearchRequest(mediaItems[0].requestMetadata)
                    voiceResult?.mediaItems?.toMutableList() ?: mutableListOf()
                }
            }
            val resolved = mediaItems.mapNotNull { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    val songId = MediaBrowseTree.extractSongId(item)
                    songId?.let { appContainer.localMusicRepository.findSongById(it) }
                        ?.let { MediaBrowseTree.songToMediaItem(it, item.mediaId) }
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return serviceScope.future {
                resolveLastQueueForResumption()
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return serviceScope.future {
                resolveLastQueueForResumption()
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return serviceScope.future {
                ensureLibraryLoaded()

                if (mediaItems.size == 1 && mediaItems[0].mediaId.startsWith(MediaBrowseTree.PREFIX_EQ)) {
                    handleEqualizerTap(mediaItems[0].mediaId)
                    return@future preserveCurrentQueue()
                }

                if (mediaItems.size == 1 && mediaItems[0].mediaId.startsWith(MediaBrowseTree.PREFIX_DISCO)) {
                    handleDiscoTap(mediaItems[0].mediaId)
                    return@future preserveCurrentQueue()
                }

                if (mediaItems.size == 1 && mediaItems[0].mediaId.startsWith(MediaBrowseTree.PREFIX_AUTO_VOL)) {
                    val nextPercent = PlaybackLogic.nextAutoVolumePercent(appContainer.autoVolumePercent.value)
                    appContainer.autoVolumePercent.value = nextPercent
                    applyEffectiveVolume()
                    serviceScope.launch {
                        appContainer.preferencesManager.setAutoVolumePercent(nextPercent)
                    }
                    return@future preserveCurrentQueue()
                }

                if (mediaItems.size == 1 && mediaItems[0].localConfiguration == null &&
                    (mediaItems[0].requestMetadata.searchQuery != null || mediaItems[0].mediaId.isEmpty())
                ) {
                    val voiceResult = handleVoiceSearchRequest(mediaItems[0].requestMetadata)
                    if (voiceResult != null) {
                        return@future voiceResult
                    }
                }

                if (mediaItems.size == 1 && mediaItems[0].localConfiguration == null) {
                    val tappedId = mediaItems[0].mediaId
                    val expanded = expandTappedBrowseItem(tappedId)
                    if (expanded != null) {
                        return@future expanded
                    }
                }

                val resolved = mediaItems.mapNotNull { item ->
                    if (item.localConfiguration != null) {
                        item
                    } else {
                        val songId = MediaBrowseTree.extractSongId(item)
                        songId?.let { appContainer.localMusicRepository.findSongById(it) }
                            ?.let { MediaBrowseTree.songToMediaItem(it, item.mediaId) }
                    }
                }
                val safeIndex = if (resolved.isEmpty()) 0 else startIndex.coerceIn(0, resolved.lastIndex)
                MediaSession.MediaItemsWithStartPosition(resolved, safeIndex, startPositionMs)
            }
        }
    }

    private suspend fun ensureLibraryLoaded() {
        if (appContainer.localMusicRepository.allSongs.value.isEmpty()) {
            appContainer.localMusicRepository.refreshSuspend()
        }
        appContainer.favoriteRepository.refreshSnapshot()
    }

    private suspend fun resolveSongsForPlaylistKey(playlistKey: String): List<Song> {
        val visible = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        return when (playlistKey) {
            MediaBrowseTree.SMART_PLAYLIST_FAVORITES -> appContainer.favoriteRepository.getFavoriteSongsSnapshot()
            MediaBrowseTree.SMART_PLAYLIST_RECENT -> visible.sortedByDescending { it.dateAdded }
            MediaBrowseTree.SMART_PLAYLIST_ALL -> visible
            else -> {
                val playlistId = playlistKey.toLongOrNull() ?: return emptyList()
                appContainer.playlistRepository.getSongsForPlaylistSnapshot(playlistId)
            }
        }
    }

    private suspend fun resolveChildren(parentId: String): List<MediaItem> {
        val ctx = uiCtx()
        val visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        val visibleFolders = appContainer.localMusicRepository.getVisibleFoldersSnapshot()
        val playlists = appContainer.playlistRepository.getPlaylistsSnapshot()
        val favIds = appContainer.favoriteRepository.favoriteSongIds.value

        return when {
            parentId == MediaBrowseTree.ROOT_ID -> MediaBrowseTree.rootTabs(artworkProvider, ctx)
            parentId == MediaBrowseTree.RECENT_ROOT_ID -> listOfNotNull(buildResumeMediaItem())
            parentId == MediaBrowseTree.TAB_LIBRARY -> {
                MediaBrowseTree.libraryCategories(
                    folderCount = visibleFolders.size,
                    albumCount = MediaBrowseTree.groupByAlbum(visibleSongs).size,
                    artistCount = MediaBrowseTree.groupByArtist(visibleSongs).size,
                    playlistCount = playlists.size + 3,
                    songCount = visibleSongs.size,
                    artworkProvider = artworkProvider,
                    context = ctx
                )
            }
            parentId == MediaBrowseTree.TAB_FOLDERS || parentId == MediaBrowseTree.CAT_FOLDERS -> {
                MediaBrowseTree.folderItems(visibleFolders, artworkProvider)
            }
            parentId == MediaBrowseTree.CAT_ALBUMS -> {
                MediaBrowseTree.albumItems(visibleSongs, artworkProvider)
            }
            parentId == MediaBrowseTree.CAT_ARTISTS -> {
                MediaBrowseTree.artistItems(visibleSongs, artworkProvider)
            }
            parentId == MediaBrowseTree.TAB_PLAYLISTS || parentId == MediaBrowseTree.CAT_PLAYLISTS -> {
                MediaBrowseTree.playlistItems(
                    playlists = playlists,
                    visibleSongs = visibleSongs,
                    favoriteSongIds = favIds,
                    artworkProvider = artworkProvider,
                    resumeItem = buildResumeMediaItem(),
                    context = ctx
                )
            }
            parentId == MediaBrowseTree.CAT_ALL_SONGS -> {
                MediaBrowseTree.allSongItems(visibleSongs, artworkProvider)
            }
            parentId == MediaBrowseTree.TAB_EQUALIZER -> {
                MediaBrowseTree.equalizerItems(
                    eqState = appContainer.equalizerRepository.state.value,
                    discoState = appContainer.discoRepository.state.value,
                    artworkProvider = artworkProvider,
                    context = ctx,
                    autoVolumePercent = appContainer.autoVolumePercent.value
                )
            }
            parentId.startsWith(MediaBrowseTree.PREFIX_FOLDER) -> {
                val encodedPath = parentId.removePrefix(MediaBrowseTree.PREFIX_FOLDER)
                val folderPath = Uri.decode(encodedPath)
                val songs = appContainer.localMusicRepository.getSongsInFolder(folderPath)
                MediaBrowseTree.folderSongItems(encodedPath, songs, artworkProvider)
            }
            parentId.startsWith(MediaBrowseTree.PREFIX_ALBUM) -> {
                val encodedAlbum = parentId.removePrefix(MediaBrowseTree.PREFIX_ALBUM)
                val albumName = Uri.decode(encodedAlbum)
                val songs = visibleSongs.filter { it.album == albumName }
                MediaBrowseTree.albumSongItems(encodedAlbum, songs, artworkProvider)
            }
            parentId.startsWith(MediaBrowseTree.PREFIX_ARTIST) -> {
                val encodedArtist = parentId.removePrefix(MediaBrowseTree.PREFIX_ARTIST)
                val artistName = Uri.decode(encodedArtist)
                val songs = visibleSongs.filter { it.artist == artistName }
                MediaBrowseTree.artistSongItems(encodedArtist, songs, artworkProvider)
            }
            parentId.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                val playlistKey = parentId.removePrefix(MediaBrowseTree.PREFIX_PLAYLIST)
                val songs = resolveSongsForPlaylistKey(playlistKey)
                MediaBrowseTree.playlistSongItems(playlistKey, songs, artworkProvider)
            }
            else -> emptyList()
        }
    }

    private suspend fun resolveSingleItem(mediaId: String): MediaItem? {
        val ctx = uiCtx()
        val visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        val visibleFolders = appContainer.localMusicRepository.getVisibleFoldersSnapshot()
        val playlists = appContainer.playlistRepository.getPlaylistsSnapshot()
        val favIds = appContainer.favoriteRepository.favoriteSongIds.value

        return when {
            mediaId == MediaBrowseTree.ROOT_ID -> MediaBrowseTree.rootItem()
            mediaId == MediaBrowseTree.RECENT_ROOT_ID -> MediaBrowseTree.recentRootItem(ctx)
            mediaId == MediaBrowseTree.RESUME_LAST_PLAYLIST_ID -> buildResumeMediaItem()
            mediaId == MediaBrowseTree.TAB_LIBRARY ||
                mediaId == MediaBrowseTree.TAB_FOLDERS ||
                mediaId == MediaBrowseTree.TAB_PLAYLISTS ||
                mediaId == MediaBrowseTree.TAB_EQUALIZER -> {
                MediaBrowseTree.rootTabs(artworkProvider, ctx).firstOrNull { it.mediaId == mediaId }
            }
            mediaId == MediaBrowseTree.CAT_FOLDERS ||
                mediaId == MediaBrowseTree.CAT_ALBUMS ||
                mediaId == MediaBrowseTree.CAT_ARTISTS ||
                mediaId == MediaBrowseTree.CAT_PLAYLISTS ||
                mediaId == MediaBrowseTree.CAT_ALL_SONGS -> {
                MediaBrowseTree.libraryCategories(
                    folderCount = visibleFolders.size,
                    albumCount = MediaBrowseTree.groupByAlbum(visibleSongs).size,
                    artistCount = MediaBrowseTree.groupByArtist(visibleSongs).size,
                    playlistCount = playlists.size + 3,
                    songCount = visibleSongs.size,
                    artworkProvider = artworkProvider,
                    context = ctx
                ).firstOrNull { it.mediaId == mediaId }
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_FOLDER) -> {
                MediaBrowseTree.folderItems(visibleFolders, artworkProvider)
                    .firstOrNull { it.mediaId == mediaId }
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_ALBUM) -> {
                MediaBrowseTree.albumItems(visibleSongs, artworkProvider)
                    .firstOrNull { it.mediaId == mediaId }
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_ARTIST) -> {
                MediaBrowseTree.artistItems(visibleSongs, artworkProvider)
                    .firstOrNull { it.mediaId == mediaId }
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                MediaBrowseTree.playlistItems(playlists, visibleSongs, favIds, artworkProvider, context = ctx)
                    .firstOrNull { it.mediaId == mediaId }
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_EQ) ||
                mediaId.startsWith(MediaBrowseTree.PREFIX_DISCO) ||
                mediaId.startsWith(MediaBrowseTree.PREFIX_AUTO_VOL) -> {
                MediaBrowseTree.equalizerItems(
                    eqState = appContainer.equalizerRepository.state.value,
                    discoState = appContainer.discoRepository.state.value,
                    artworkProvider = artworkProvider,
                    context = ctx,
                    autoVolumePercent = appContainer.autoVolumePercent.value
                ).firstOrNull { it.mediaId == mediaId }
            }
            else -> {
                val songId = MediaBrowseTree.extractSongId(
                    MediaItem.Builder().setMediaId(mediaId).build()
                ) ?: return null
                appContainer.localMusicRepository.findSongById(songId)
                    ?.let { MediaBrowseTree.songToMediaItem(it, mediaId) }
            }
        }
    }

    private fun handleEqualizerTap(mediaId: String) {
        when {
            mediaId == MediaBrowseTree.EQ_TOGGLE_ID -> {
                appContainer.equalizerRepository.toggleEnabled()
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_EQ_PRESET) -> {
                val presetId = mediaId.removePrefix(MediaBrowseTree.PREFIX_EQ_PRESET)
                appContainer.equalizerRepository.selectPreset(presetId)
            }
        }
    }

    private fun handleDiscoTap(mediaId: String) {
        when (mediaId) {
            MediaBrowseTree.DISCO_TOGGLE_ID -> appContainer.discoRepository.toggleEnabled()
            MediaBrowseTree.DISCO_STYLE_CYCLE_ID -> appContainer.discoRepository.cycleStyle()
            MediaBrowseTree.DISCO_INTENSITY_TOGGLE_ID -> appContainer.discoRepository.toggleIntensity()
        }
    }

    private fun preserveCurrentQueue(): MediaSession.MediaItemsWithStartPosition {
        val currentItems = (0 until activePlayer.mediaItemCount).map { idx -> activePlayer.getMediaItemAt(idx) }
        return if (currentItems.isEmpty()) {
            MediaSession.MediaItemsWithStartPosition(emptyList(), 0, C.TIME_UNSET)
        } else {
            MediaSession.MediaItemsWithStartPosition(
                currentItems,
                activePlayer.currentMediaItemIndex.coerceIn(0, currentItems.lastIndex),
                activePlayer.currentPosition
            )
        }
    }

    private suspend fun expandTappedBrowseItem(mediaId: String): MediaSession.MediaItemsWithStartPosition? {
        val visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        return when {
            mediaId == MediaBrowseTree.RESUME_LAST_PLAYLIST_ID -> {
                resolveLastQueueForResumption()
            }
            mediaId == MediaBrowseTree.PLAY_ALL_SONGS_ID -> {
                updateActiveSource(
                    "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}",
                    "All Music"
                )
                buildQueueFromGroup(visibleSongs, MediaBrowseTree.PLAY_ALL_PREFIX, null)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_FOLDER_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_FOLDER_PREFIX)
                val encodedFolder = payload.substringBeforeLast(':')
                val songId = payload.substringAfterLast(':').toLongOrNull() ?: return null
                val folderPath = Uri.decode(encodedFolder)
                val songs = appContainer.localMusicRepository.getSongsInFolder(folderPath)
                updateActiveSource(
                    "${MediaBrowseTree.PREFIX_FOLDER}$encodedFolder",
                    songs.firstOrNull()?.folderName ?: folderPath.substringAfterLast('/')
                )
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_FOLDER_PREFIX}$encodedFolder:", songId)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_FOLDER_ALL_PREFIX) -> {
                val encodedFolder = mediaId.removePrefix(MediaBrowseTree.PLAY_FOLDER_ALL_PREFIX)
                val folderPath = Uri.decode(encodedFolder)
                val songs = appContainer.localMusicRepository.getSongsInFolder(folderPath)
                updateActiveSource(
                    "${MediaBrowseTree.PREFIX_FOLDER}$encodedFolder",
                    songs.firstOrNull()?.folderName ?: folderPath.substringAfterLast('/')
                )
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_FOLDER_PREFIX}$encodedFolder:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_FOLDER) -> {
                val encodedFolder = mediaId.removePrefix(MediaBrowseTree.PREFIX_FOLDER)
                val folderPath = Uri.decode(encodedFolder)
                val songs = appContainer.localMusicRepository.getSongsInFolder(folderPath)
                updateActiveSource(
                    "${MediaBrowseTree.PREFIX_FOLDER}$encodedFolder",
                    songs.firstOrNull()?.folderName ?: folderPath.substringAfterLast('/')
                )
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_FOLDER_PREFIX}$encodedFolder:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ALBUM_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_ALBUM_PREFIX)
                val encodedAlbum = payload.substringBeforeLast(':')
                val songId = payload.substringAfterLast(':').toLongOrNull() ?: return null
                val albumName = Uri.decode(encodedAlbum)
                val songs = visibleSongs.filter { it.album == albumName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ALBUM}$encodedAlbum", albumName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ALBUM_PREFIX}$encodedAlbum:", songId)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ALBUM_ALL_PREFIX) -> {
                val encodedAlbum = mediaId.removePrefix(MediaBrowseTree.PLAY_ALBUM_ALL_PREFIX)
                val albumName = Uri.decode(encodedAlbum)
                val songs = visibleSongs.filter { it.album == albumName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ALBUM}$encodedAlbum", albumName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ALBUM_PREFIX}$encodedAlbum:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_ALBUM) -> {
                val encodedAlbum = mediaId.removePrefix(MediaBrowseTree.PREFIX_ALBUM)
                val albumName = Uri.decode(encodedAlbum)
                val songs = visibleSongs.filter { it.album == albumName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ALBUM}$encodedAlbum", albumName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ALBUM_PREFIX}$encodedAlbum:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ARTIST_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_ARTIST_PREFIX)
                val encodedArtist = payload.substringBeforeLast(':')
                val songId = payload.substringAfterLast(':').toLongOrNull() ?: return null
                val artistName = Uri.decode(encodedArtist)
                val songs = visibleSongs.filter { it.artist == artistName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ARTIST}$encodedArtist", artistName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ARTIST_PREFIX}$encodedArtist:", songId)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ARTIST_ALL_PREFIX) -> {
                val encodedArtist = mediaId.removePrefix(MediaBrowseTree.PLAY_ARTIST_ALL_PREFIX)
                val artistName = Uri.decode(encodedArtist)
                val songs = visibleSongs.filter { it.artist == artistName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ARTIST}$encodedArtist", artistName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ARTIST_PREFIX}$encodedArtist:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_ARTIST) -> {
                val encodedArtist = mediaId.removePrefix(MediaBrowseTree.PREFIX_ARTIST)
                val artistName = Uri.decode(encodedArtist)
                val songs = visibleSongs.filter { it.artist == artistName }
                updateActiveSource("${MediaBrowseTree.PREFIX_ARTIST}$encodedArtist", artistName)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_ARTIST_PREFIX}$encodedArtist:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_PLAYLIST_ALL_PREFIX) -> {
                val playlistKey = mediaId.removePrefix(MediaBrowseTree.PLAY_PLAYLIST_ALL_PREFIX)
                val songs = resolveSongsForPlaylistKey(playlistKey)
                updateActiveSourceForPlaylistKey(playlistKey)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}$playlistKey:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                val playlistKey = mediaId.removePrefix(MediaBrowseTree.PREFIX_PLAYLIST)
                val songs = resolveSongsForPlaylistKey(playlistKey)
                updateActiveSourceForPlaylistKey(playlistKey)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}$playlistKey:", null)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_PLAYLIST_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_PLAYLIST_PREFIX)
                val playlistKey = payload.substringBefore(':')
                val songId = payload.substringAfter(':').toLongOrNull() ?: return null
                val songs = resolveSongsForPlaylistKey(playlistKey)
                updateActiveSourceForPlaylistKey(playlistKey)
                buildQueueFromGroup(songs, "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}$playlistKey:", songId)
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ALL_PREFIX) || mediaId.startsWith(MediaBrowseTree.SONG_PREFIX) -> {
                val songId = mediaId.substringAfterLast(':').toLongOrNull() ?: return null
                updateActiveSource(
                    "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}",
                    "All Music"
                )
                buildQueueFromGroup(visibleSongs, MediaBrowseTree.PLAY_ALL_PREFIX, songId)
            }
            else -> null
        }
    }

    private fun updateActiveSource(sourceKey: String, sourceLabel: String) {
        activeSourceKey = sourceKey
        activeSourceLabel = sourceLabel
    }

    private fun updateActiveSourceForPlaylistKey(playlistKey: String) {
        val sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}$playlistKey"
        val label = VoiceSearchResolver.resolveSourceLabel(
            sourceKey = sourceKey,
            playlists = appContainer.playlistRepository.playlists.value,
            visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        )
        updateActiveSource(sourceKey, label)
    }

    private fun persistCurrentQueueSnapshot() {
        val count = activePlayer.mediaItemCount
        if (count <= 0) return

        val songIds = ArrayList<Long>(count.coerceAtMost(PreferencesManager.MAX_SAVED_QUEUE_SONGS))
        for (i in 0 until count.coerceAtMost(PreferencesManager.MAX_SAVED_QUEUE_SONGS)) {
            val item = activePlayer.getMediaItemAt(i)
            MediaBrowseTree.extractSongId(item)?.let { songIds.add(it) }
        }
        if (songIds.isEmpty()) return

        val currentItem = activePlayer.currentMediaItem
        val currentSongId = currentItem?.let { MediaBrowseTree.extractSongId(it) } ?: songIds.first()
        val positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
        val inferredKey = currentItem?.mediaId?.let { VoiceSearchResolver.inferSourceKey(it) } ?: "custom"
        val sourceKey = if (inferredKey != "custom") {
            inferredKey
        } else if (activeSourceKey.isNotBlank()) {
            activeSourceKey
        } else {
            "custom"
        }
        val sourceLabel = if (sourceKey == activeSourceKey && activeSourceLabel.isNotBlank()) {
            activeSourceLabel
        } else {
            VoiceSearchResolver.resolveSourceLabel(
                sourceKey = sourceKey,
                playlists = appContainer.playlistRepository.playlists.value,
                visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
            )
        }
        activeSourceKey = sourceKey
        activeSourceLabel = sourceLabel

        val snapshot = LastQueueSnapshot(
            sourceKey = sourceKey,
            sourceLabel = sourceLabel,
            songIds = songIds,
            currentSongId = currentSongId,
            positionMs = positionMs
        )
        persistScope.launch {
            appContainer.preferencesManager.setLastQueue(snapshot)
        }
    }

    private suspend fun resolveLastQueue(): ResolvedQueue? {
        ensureLibraryLoaded()
        val saved = appContainer.preferencesManager.lastQueuePrefs.first()
        val visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        val playlists = appContainer.playlistRepository.getPlaylistsSnapshot()
        val favIds = appContainer.favoriteRepository.favoriteSongIdsOrdered.value
        return VoiceSearchResolver.resolveRestoredQueue(
            saved = saved,
            visibleSongs = visibleSongs,
            playlists = playlists,
            favoriteSongIdsOrdered = favIds
        )
    }

    private suspend fun resolveLastQueueForResumption(): MediaSession.MediaItemsWithStartPosition {
        val resolved = resolveLastQueue()
            ?: return MediaSession.MediaItemsWithStartPosition(emptyList(), 0, C.TIME_UNSET)
        updateActiveSource(resolved.sourceKey, resolved.sourceLabel)
        val items = resolved.songs.map { MediaBrowseTree.songToMediaItem(it, resolved.mediaIdPrefix + it.id) }
        return MediaSession.MediaItemsWithStartPosition(items, resolved.startIndex, resolved.startPositionMs)
    }

    private suspend fun restoreLastQueueIfEmpty() {
        if (activePlayer.mediaItemCount > 0) return
        val restored = resolveLastQueueForResumption()
        if (activePlayer.mediaItemCount > 0 || restored.mediaItems.isEmpty()) return
        activePlayer.setMediaItems(restored.mediaItems, restored.startIndex, restored.startPositionMs)
        activePlayer.prepare()
        publishLivePlaybackSnapshot()
        updateMediaButtonPreferences()
    }

    private suspend fun buildResumeMediaItem(): MediaItem? {
        val resolved = resolveLastQueue() ?: return null
        val currentSong = resolved.songs.getOrNull(resolved.startIndex)
        return MediaBrowseTree.resumeLastPlaylistItem(
            sourceLabel = resolved.sourceLabel,
            currentSong = currentSong,
            trackCount = resolved.songs.size,
            artworkProvider = artworkProvider,
            context = uiCtx()
        )
    }

    private suspend fun handleVoiceSearchRequest(
        requestMetadata: MediaItem.RequestMetadata
    ): MediaSession.MediaItemsWithStartPosition? {
        val visibleSongs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        val playlists = appContainer.playlistRepository.getPlaylistsSnapshot()
        val favIds = appContainer.favoriteRepository.favoriteSongIdsOrdered.value
        val lastQueue = resolveLastQueue()
        val resolved = VoiceSearchResolver.resolveVoiceSearch(
            query = requestMetadata.searchQuery,
            extras = requestMetadata.extras,
            visibleSongs = visibleSongs,
            playlists = playlists,
            favoriteSongIdsOrdered = favIds,
            lastQueue = lastQueue
        ) ?: return null
        updateActiveSource(resolved.sourceKey, resolved.sourceLabel)
        val items = resolved.songs.map { MediaBrowseTree.songToMediaItem(it, resolved.mediaIdPrefix + it.id) }
        return MediaSession.MediaItemsWithStartPosition(items, resolved.startIndex, resolved.startPositionMs)
    }

    private fun buildQueueFromGroup(
        songs: List<Song>,
        mediaIdPrefix: String,
        startSongId: Long?
    ): MediaSession.MediaItemsWithStartPosition? {
        if (songs.isEmpty()) return null
        val startIdx = if (startSongId != null) {
            songs.indexOfFirst { it.id == startSongId }.coerceAtLeast(0)
        } else {
            0
        }
        val items = songs.map { MediaBrowseTree.songToMediaItem(it, mediaIdPrefix + it.id) }
        return MediaSession.MediaItemsWithStartPosition(items, startIdx, 0L)
    }

    private fun filterSongsByQuery(query: String): List<Song> {
        val q = query.trim().lowercase()
        val songs = appContainer.localMusicRepository.getVisibleSongsSnapshot()
        if (q.isEmpty()) return songs
        return songs.filter { song ->
            song.title.lowercase().contains(q) ||
                song.artist.lowercase().contains(q) ||
                song.album.lowercase().contains(q) ||
                song.folderName.lowercase().contains(q)
        }
    }

    companion object {
        private const val TAG = "CarTuneAuto"
        const val ACTION_CYCLE_REPEAT = "com.cartune.player.ACTION_CYCLE_REPEAT"
        const val ACTION_CYCLE_EQ = "com.cartune.player.ACTION_CYCLE_EQ"
        const val ACTION_TOGGLE_SHUFFLE = "com.cartune.player.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_TOGGLE_LIKE = "com.cartune.player.ACTION_TOGGLE_LIKE"
        private const val CONTENT_STYLE_SUPPORTED_KEY = "android.media.browse.CONTENT_STYLE_SUPPORTED"
    }
}
