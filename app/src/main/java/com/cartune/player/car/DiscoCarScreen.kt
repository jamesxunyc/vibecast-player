package com.cartune.player.car

import android.graphics.Rect
import android.view.Surface
import androidx.annotation.OptIn
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.annotations.ExperimentalCarApi
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapTemplate
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.cartune.player.CarTuneApplication
import com.cartune.player.R
import com.cartune.player.audio.AudioBeatAnalyzer
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.localizedContext
import com.cartune.player.disco.DiscoCanvasDrawer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Full-screen 30 FPS Android Auto Disco Effects screen hosted via `category.POI` +
 * `MapWithContentTemplate` so it never displaces Google Maps navigation while driving.
 */
@OptIn(ExperimentalCarApi::class)
class DiscoCarScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val appContainer = (carContext.applicationContext as CarTuneApplication).container
    private val drawer = DiscoCanvasDrawer()

    @Volatile
    private var activeSurface: Surface? = null

    @Volatile
    private var visibleArea: Rect? = null

    private var renderJob: Job? = null

    init {
        lifecycle.addObserver(this)
    }

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            activeSurface = surfaceContainer.surface
            startRenderLoop()
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            this@DiscoCarScreen.visibleArea = if (visibleArea.isEmpty) null else Rect(visibleArea)
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            stopRenderLoop()
            activeSurface = null
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
        lifecycleScope.launch {
            combine(
                appContainer.discoRepository.state,
                appContainer.livePlaybackState
            ) { disco, playback -> disco to playback }
                .collect {
                    invalidate()
                }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stopRenderLoop()
        activeSurface = null
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
    }

    private fun startRenderLoop() {
        if (renderJob?.isActive == true) return
        val startMs = System.currentTimeMillis()
        renderJob = lifecycleScope.launch(Dispatchers.Default) {
            while (isActive) {
                val surface = activeSurface
                val discoState = appContainer.discoRepository.state.value
                val playback = appContainer.livePlaybackState.value
                val isActiveVisual = discoState.enabled && playback.isPlaying

                if (surface != null && surface.isValid) {
                    val nowMs = System.currentTimeMillis()
                    val timeSec = (nowMs - startMs) / 1000f
                    val rawEnergy = appContainer.audioBeatAnalyzer.snapshot()
                    val energy = if (playback.isCasting || nowMs - rawEnergy.timestampMs > 500L) {
                        AudioBeatAnalyzer.syntheticSnapshot(
                            nowMs = nowMs,
                            isParty = discoState.intensity == DiscoIntensity.PARTY
                        )
                    } else {
                        rawEnergy
                    }

                    try {
                        val canvas = surface.lockCanvas(null)
                        try {
                            drawer.drawFrame(
                                canvas = canvas,
                                width = canvas.width,
                                height = canvas.height,
                                timeSec = timeSec,
                                energy = energy,
                                state = discoState,
                                isPlaying = playback.isPlaying,
                                focusRect = visibleArea
                            )
                        } finally {
                            surface.unlockCanvasAndPost(canvas)
                        }
                    } catch (_: IllegalArgumentException) {
                        // Surface torn down concurrently.
                    } catch (_: IllegalStateException) {
                        // Surface already unlocked or released.
                    }
                }

                delay(if (isActiveVisual) 33L else 250L)
            }
        }
    }

    private fun stopRenderLoop() {
        renderJob?.cancel()
        renderJob = null
    }

    override fun onGetTemplate(): Template {
        val ctx = carContext.localizedContext()
        val discoState = appContainer.discoRepository.state.value
        val playback = appContainer.livePlaybackState.value
        val styleName = discoState.style.localizedName(ctx)
        val intensityName = discoState.intensity.localizedName(ctx)

        val header = Header.Builder()
            .setTitle(ctx.getString(R.string.disco_car_app_label))
            .setStartHeaderAction(Action.APP_ICON)
            .build()

        val statusLabel = when {
            !discoState.enabled -> "${ctx.getString(R.string.disco_off)} • $styleName"
            playback.isPlaying -> ctx.getString(R.string.disco_live_fmt, styleName, intensityName)
            else -> ctx.getString(R.string.disco_paused_fmt, styleName, intensityName)
        }

        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(playback.title)
                    .addText(playback.artist)
                    .build()
            )
            .addRow(
                Row.Builder()
                    .setTitle(statusLabel)
                    .addText(
                        ctx.getString(
                            if (discoState.enabled) R.string.disco_car_hint_on
                            else R.string.disco_car_hint_off
                        )
                    )
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(ctx.getString(if (discoState.enabled) R.string.disco_on else R.string.disco_off))
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(
                                carContext,
                                if (discoState.enabled) R.drawable.ic_disco_on else R.drawable.ic_disco_off
                            )
                        ).build()
                    )
                    .setOnClickListener {
                        appContainer.discoRepository.toggleEnabled()
                        invalidate()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(ctx.getString(if (playback.isPlaying) R.string.pause else R.string.play))
                    .setOnClickListener {
                        appContainer.onTogglePlayPauseFromCar?.invoke()
                    }
                    .build()
            )
            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(styleName)
                    .setOnClickListener {
                        appContainer.discoRepository.cycleStyle()
                        invalidate()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(intensityName)
                    .setOnClickListener {
                        appContainer.discoRepository.toggleIntensity()
                        invalidate()
                    }
                    .build()
            )
            .build()

        return if (carContext.carAppApiLevel >= 7) {
            val paneTemplate = PaneTemplate.Builder(pane)
                .setHeader(header)
                .build()
            val mapController = MapController.Builder().build()
            MapWithContentTemplate.Builder()
                .setContentTemplate(paneTemplate)
                .setMapController(mapController)
                .setActionStrip(actionStrip)
                .build()
        } else {
            @Suppress("DEPRECATION")
            MapTemplate.Builder()
                .setPane(pane)
                .setHeader(header)
                .setActionStrip(actionStrip)
                .build()
        }
    }
}
