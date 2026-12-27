package com.cartune.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cartune.player.R
import com.cartune.player.audio.EqualizerBands
import com.cartune.player.cast.CastUiState
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.ui.components.TextInputDialog
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    state: EqualizerState,
    castState: CastUiState,
    onBack: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onPreampChange: (Float) -> Unit,
    onResetFlat: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(stringResource(R.string.equalizer))
                        Text(
                            text = if (state.enabled) {
                                stringResource(R.string.eq_active_fmt, state.activePresetName)
                            } else {
                                stringResource(R.string.eq_bypassed)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = onSetEnabled,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (castState.isConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(
                        text = stringResource(
                            R.string.eq_cast_notice_fmt,
                            castState.deviceName ?: "Chromecast"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.eq_presets_header),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.presets.forEach { preset ->
                    val selected = state.enabled && state.activePresetId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset.id) },
                        label = { Text(preset.name) },
                        trailingIcon = if (!preset.isBuiltIn) {
                            {
                                IconButton(
                                    onClick = { onDeleteCustomPreset(preset.id) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.eq_delete_preset),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        } else null
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.eq_save_preset))
                }
                OutlinedButton(
                    onClick = onResetFlat,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.eq_reset_flat))
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.eq_preamp_gain), fontWeight = FontWeight.Medium)
                        Text(
                            text = formatDb(state.preampDb),
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = state.preampDb,
                        onValueChange = { onPreampChange(it.roundToInt().toFloat()) },
                        valueRange = EqualizerBands.MIN_GAIN_DB..EqualizerBands.MAX_GAIN_DB
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.eq_band_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (bandIdx in 0 until EqualizerBands.BAND_COUNT) {
                            val gainDb = state.bandGainsDb.getOrElse(bandIdx) { 0f }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(50.dp)
                            ) {
                                Text(
                                    text = formatDb(gainDb),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.enabled) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                VerticalEqFader(
                                    value = gainDb,
                                    enabled = true,
                                    onValueChange = { onBandGainChange(bandIdx, it) },
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(190.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = EqualizerBands.BAND_LABELS[bandIdx],
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        TextInputDialog(
            title = stringResource(R.string.eq_save_dialog_title),
            label = stringResource(R.string.eq_preset_name_label),
            confirmLabel = stringResource(R.string.save),
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveCustomPreset(name)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun VerticalEqFader(
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val trackColor = MaterialTheme.colorScheme.outline
    val zeroLineColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
    val thumbColor = MaterialTheme.colorScheme.secondary

    fun yToGain(y: Float, height: Float): Float {
        val pad = 12f
        val usable = (height - 2f * pad).coerceAtLeast(1f)
        val fraction = ((height - pad - y) / usable).coerceIn(0f, 1f)
        val raw = EqualizerBands.MIN_GAIN_DB +
            fraction * (EqualizerBands.MAX_GAIN_DB - EqualizerBands.MIN_GAIN_DB)
        return raw.roundToInt().toFloat()
            .coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange(yToGain(offset.y, size.height.toFloat()))
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    onValueChange(yToGain(change.position.y, size.height.toFloat()))
                }
            }
    ) {
        val pad = 12.dp.toPx()
        val centerX = size.width / 2f
        val topY = pad
        val bottomY = size.height - pad
        val zeroY = (topY + bottomY) / 2f
        val fraction = ((value - EqualizerBands.MIN_GAIN_DB) /
            (EqualizerBands.MAX_GAIN_DB - EqualizerBands.MIN_GAIN_DB)).coerceIn(0f, 1f)
        val thumbY = bottomY - fraction * (bottomY - topY)

        drawLine(
            color = trackColor,
            start = Offset(centerX, topY),
            end = Offset(centerX, bottomY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )

        drawLine(
            color = zeroLineColor,
            start = Offset(centerX - 10.dp.toPx(), zeroY),
            end = Offset(centerX + 10.dp.toPx(), zeroY),
            strokeWidth = 1.5.dp.toPx()
        )

        drawLine(
            color = activeColor,
            start = Offset(centerX, zeroY),
            end = Offset(centerX, thumbY),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )

        drawCircle(
            color = thumbColor,
            radius = 9.dp.toPx(),
            center = Offset(centerX, thumbY)
        )
    }
}

private fun formatDb(db: Float): String {
    val rounded = db.roundToInt()
    return when {
        rounded > 0 -> "+$rounded dB"
        else -> "$rounded dB"
    }
}
