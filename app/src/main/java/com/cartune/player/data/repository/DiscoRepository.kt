package com.cartune.player.data.repository

import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.DiscoState
import com.cartune.player.data.model.DiscoStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DiscoRepository(
    private val preferencesManager: PreferencesManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(DiscoState())
    val state: StateFlow<DiscoState> = _state.asStateFlow()

    init {
        scope.launch {
            val prefs = preferencesManager.discoPrefs.first()
            _state.value = DiscoState(
                enabled = prefs.enabled,
                style = DiscoStyle.fromId(prefs.styleId),
                intensity = DiscoIntensity.fromId(prefs.intensityId)
            )
        }
    }

    fun toggleEnabled() {
        setEnabled(!_state.value.enabled)
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        scope.launch {
            preferencesManager.setDiscoEnabled(enabled)
        }
    }

    fun cycleStyle() {
        setStyle(_state.value.style.next())
    }

    fun setStyle(style: DiscoStyle) {
        _state.update { it.copy(style = style) }
        scope.launch {
            preferencesManager.setDiscoStyle(style.id)
        }
    }

    fun toggleIntensity() {
        setIntensity(_state.value.intensity.toggle())
    }

    fun setIntensity(intensity: DiscoIntensity) {
        _state.update { it.copy(intensity = intensity) }
        scope.launch {
            preferencesManager.setDiscoIntensity(intensity.id)
        }
    }
}
