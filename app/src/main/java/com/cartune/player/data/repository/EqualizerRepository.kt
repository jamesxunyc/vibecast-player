package com.cartune.player.data.repository

import com.cartune.player.audio.EqualizerAudioProcessor
import com.cartune.player.audio.EqualizerBands
import com.cartune.player.data.local.db.CustomEqPresetEntity
import com.cartune.player.data.local.db.EqPresetDao
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.EqualizerPreset
import com.cartune.player.data.model.EqualizerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class EqualizerRepository(
    private val preferencesManager: PreferencesManager,
    private val eqPresetDao: EqPresetDao,
    private val audioProcessor: EqualizerAudioProcessor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val state: StateFlow<EqualizerState> = combine(
        preferencesManager.eqPrefs,
        eqPresetDao.observeCustomPresets()
    ) { prefs, customEntities ->
        val customPresets = customEntities.map { entity ->
            EqualizerPreset(
                id = entity.id,
                name = entity.name,
                isBuiltIn = false,
                preampDb = entity.preampDb,
                bandGainsDb = PreferencesManager.parseGainsCsv(entity.bandGainsCsv)
            )
        }
        val allPresets = BuiltInEqPresets.ALL + customPresets
        val matchingPreset = allPresets.firstOrNull { it.id == prefs.activePresetId }

        val effectivePreamp = matchingPreset?.preampDb ?: prefs.preampDb
        val effectiveGains = matchingPreset?.bandGainsDb ?: prefs.bandGainsDb
        val effectiveId = if (matchingPreset != null) {
            matchingPreset.id
        } else {
            EqualizerState.CUSTOM_UNSAVED_ID
        }

        EqualizerState(
            enabled = prefs.enabled,
            activePresetId = effectiveId,
            preampDb = effectivePreamp,
            bandGainsDb = effectiveGains,
            presets = allPresets
        )
    }.onEach { eqState ->
        audioProcessor.updateConfig(
            enabled = eqState.enabled,
            preampDb = eqState.preampDb,
            bandGainsDb = eqState.bandGainsDb
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = EqualizerState(presets = BuiltInEqPresets.ALL)
    )

    fun setEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setEqEnabled(enabled)
        }
    }

    fun toggleEnabled() {
        setEnabled(!state.value.enabled)
    }

    fun selectPreset(presetId: String) {
        scope.launch {
            val preset = state.value.presets.firstOrNull { it.id == presetId } ?: return@launch
            preferencesManager.setEqState(
                enabled = true,
                activePresetId = preset.id,
                preampDb = preset.preampDb,
                bandGainsDb = preset.bandGainsDb
            )
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EqualizerBands.BAND_COUNT) return
        scope.launch {
            val current = state.value
            val updated = current.bandGainsDb.toMutableList()
            updated[bandIndex] = gainDb.coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
            preferencesManager.setEqState(
                enabled = true,
                activePresetId = EqualizerState.CUSTOM_UNSAVED_ID,
                preampDb = current.preampDb,
                bandGainsDb = updated
            )
        }
    }

    fun setPreamp(preampDb: Float) {
        scope.launch {
            val current = state.value
            val clamped = preampDb.coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
            preferencesManager.setEqState(
                enabled = true,
                activePresetId = EqualizerState.CUSTOM_UNSAVED_ID,
                preampDb = clamped,
                bandGainsDb = current.bandGainsDb
            )
        }
    }

    fun resetFlat() {
        selectPreset("flat")
    }

    fun saveCustomPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            val current = state.value
            val id = "custom_${UUID.randomUUID()}"
            eqPresetDao.upsertPreset(
                CustomEqPresetEntity(
                    id = id,
                    name = trimmed,
                    preampDb = current.preampDb,
                    bandGainsCsv = PreferencesManager.encodeGainsCsv(current.bandGainsDb)
                )
            )
            preferencesManager.setEqState(
                enabled = true,
                activePresetId = id,
                preampDb = current.preampDb,
                bandGainsDb = current.bandGainsDb
            )
        }
    }

    fun deleteCustomPreset(presetId: String) {
        scope.launch {
            val current = state.value
            val target = current.presets.firstOrNull { it.id == presetId && !it.isBuiltIn } ?: return@launch
            eqPresetDao.deletePreset(target.id)
            if (current.activePresetId == target.id) {
                preferencesManager.setEqState(
                    enabled = current.enabled,
                    activePresetId = EqualizerState.CUSTOM_UNSAVED_ID,
                    preampDb = current.preampDb,
                    bandGainsDb = current.bandGainsDb
                )
            }
        }
    }

    fun cycleNextPreset() {
        val current = state.value
        val (nextEnabled, nextPreset) = PlaybackLogic.nextEqualizerSelection(current)
        scope.launch {
            if (!nextEnabled || nextPreset == null) {
                preferencesManager.setEqEnabled(false)
            } else {
                preferencesManager.setEqState(
                    enabled = true,
                    activePresetId = nextPreset.id,
                    preampDb = nextPreset.preampDb,
                    bandGainsDb = nextPreset.bandGainsDb
                )
            }
        }
    }
}
