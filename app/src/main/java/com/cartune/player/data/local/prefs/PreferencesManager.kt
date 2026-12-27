package com.cartune.player.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.Player
import com.cartune.player.audio.EqualizerBands
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.DiscoStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cartune_prefs")

data class EqPrefsSnapshot(
    val enabled: Boolean,
    val activePresetId: String,
    val preampDb: Float,
    val bandGainsDb: List<Float>
)

data class PlaybackPrefsSnapshot(
    val repeatMode: Int,
    val shuffleEnabled: Boolean
)

data class DiscoPrefsSnapshot(
    val enabled: Boolean,
    val styleId: String,
    val intensityId: String
)

data class LastQueueSnapshot(
    val sourceKey: String = "",
    val sourceLabel: String = "",
    val songIds: List<Long> = emptyList(),
    val currentSongId: Long = -1L,
    val positionMs: Long = 0L
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val CUSTOM_PREAMP_DB = floatPreferencesKey("custom_preamp_db")
        val CUSTOM_BAND_GAINS_CSV = stringPreferencesKey("custom_band_gains_csv")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val DISCO_ENABLED = booleanPreferencesKey("disco_enabled")
        val DISCO_STYLE_ID = stringPreferencesKey("disco_style_id")
        val DISCO_INTENSITY_ID = stringPreferencesKey("disco_intensity_id")
        val LAST_QUEUE_SOURCE_KEY = stringPreferencesKey("last_queue_source_key")
        val LAST_QUEUE_SOURCE_LABEL = stringPreferencesKey("last_queue_source_label")
        val LAST_QUEUE_SONG_IDS_CSV = stringPreferencesKey("last_queue_song_ids_csv")
        val LAST_QUEUE_CURRENT_SONG_ID = longPreferencesKey("last_queue_current_song_id")
        val LAST_QUEUE_POSITION_MS = longPreferencesKey("last_queue_position_ms")
        val MIN_DURATION_SEC = intPreferencesKey("min_duration_sec")
        val AUTO_VOLUME_PERCENT = intPreferencesKey("auto_volume_percent")
    }

    val eqPrefs: Flow<EqPrefsSnapshot> = context.dataStore.data.map { prefs ->
        EqPrefsSnapshot(
            enabled = prefs[Keys.EQ_ENABLED] ?: false,
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID] ?: "flat",
            preampDb = prefs[Keys.CUSTOM_PREAMP_DB] ?: 0f,
            bandGainsDb = parseGainsCsv(prefs[Keys.CUSTOM_BAND_GAINS_CSV])
        )
    }

    val playbackPrefs: Flow<PlaybackPrefsSnapshot> = context.dataStore.data.map { prefs ->
        PlaybackPrefsSnapshot(
            repeatMode = prefs[Keys.REPEAT_MODE] ?: Player.REPEAT_MODE_OFF,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false
        )
    }

    val discoPrefs: Flow<DiscoPrefsSnapshot> = context.dataStore.data.map { prefs ->
        DiscoPrefsSnapshot(
            enabled = prefs[Keys.DISCO_ENABLED] ?: false,
            styleId = prefs[Keys.DISCO_STYLE_ID] ?: DiscoStyle.DISCO_BALL.id,
            intensityId = prefs[Keys.DISCO_INTENSITY_ID] ?: DiscoIntensity.AMBIENT.id
        )
    }

    val lastQueuePrefs: Flow<LastQueueSnapshot> = context.dataStore.data.map { prefs ->
        LastQueueSnapshot(
            sourceKey = prefs[Keys.LAST_QUEUE_SOURCE_KEY] ?: "",
            sourceLabel = prefs[Keys.LAST_QUEUE_SOURCE_LABEL] ?: "",
            songIds = parseSongIdsCsv(prefs[Keys.LAST_QUEUE_SONG_IDS_CSV]),
            currentSongId = prefs[Keys.LAST_QUEUE_CURRENT_SONG_ID] ?: -1L,
            positionMs = (prefs[Keys.LAST_QUEUE_POSITION_MS] ?: 0L).coerceAtLeast(0L)
        )
    }

    val minDurationSec: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.MIN_DURATION_SEC] ?: 0).coerceIn(0, MAX_MIN_DURATION_SEC)
    }

    val autoVolumePercent: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.AUTO_VOLUME_PERCENT] ?: DEFAULT_AUTO_VOLUME_PERCENT)
            .coerceIn(MIN_AUTO_VOLUME_PERCENT, DEFAULT_AUTO_VOLUME_PERCENT)
    }

    suspend fun setEqState(
        enabled: Boolean,
        activePresetId: String,
        preampDb: Float,
        bandGainsDb: List<Float>
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = enabled
            prefs[Keys.ACTIVE_PRESET_ID] = activePresetId
            prefs[Keys.CUSTOM_PREAMP_DB] = preampDb
            prefs[Keys.CUSTOM_BAND_GAINS_CSV] = encodeGainsCsv(bandGainsDb)
        }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = enabled
        }
    }

    suspend fun setRepeatMode(repeatMode: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REPEAT_MODE] = repeatMode
        }
    }

    suspend fun setShuffleEnabled(shuffleEnabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = shuffleEnabled
        }
    }

    suspend fun setDiscoEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DISCO_ENABLED] = enabled
        }
    }

    suspend fun setDiscoStyle(styleId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DISCO_STYLE_ID] = styleId
        }
    }

    suspend fun setDiscoIntensity(intensityId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DISCO_INTENSITY_ID] = intensityId
        }
    }

    suspend fun setLastQueue(snapshot: LastQueueSnapshot) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_QUEUE_SOURCE_KEY] = snapshot.sourceKey
            prefs[Keys.LAST_QUEUE_SOURCE_LABEL] = snapshot.sourceLabel
            prefs[Keys.LAST_QUEUE_SONG_IDS_CSV] = encodeSongIdsCsv(snapshot.songIds)
            prefs[Keys.LAST_QUEUE_CURRENT_SONG_ID] = snapshot.currentSongId
            prefs[Keys.LAST_QUEUE_POSITION_MS] = snapshot.positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun setMinDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, MAX_MIN_DURATION_SEC)
        context.dataStore.edit { prefs ->
            prefs[Keys.MIN_DURATION_SEC] = clamped
        }
    }

    suspend fun setAutoVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_AUTO_VOLUME_PERCENT, DEFAULT_AUTO_VOLUME_PERCENT)
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_VOLUME_PERCENT] = clamped
        }
    }

    companion object {
        const val MAX_SAVED_QUEUE_SONGS = 500
        const val MAX_MIN_DURATION_SEC = 300
        const val MIN_AUTO_VOLUME_PERCENT = 10
        const val DEFAULT_AUTO_VOLUME_PERCENT = 100

        fun parseSongIdsCsv(csv: String?): List<Long> {
            if (csv.isNullOrBlank()) return emptyList()
            return csv.split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .take(MAX_SAVED_QUEUE_SONGS)
        }

        fun encodeSongIdsCsv(songIds: List<Long>): String {
            return songIds.take(MAX_SAVED_QUEUE_SONGS).joinToString(",")
        }

        fun parseGainsCsv(csv: String?): List<Float> {
            if (csv.isNullOrBlank()) return EqualizerBands.FLAT_GAINS
            val parsed = csv.split(",").mapNotNull { it.trim().toFloatOrNull() }
            return List(EqualizerBands.BAND_COUNT) { idx ->
                (parsed.getOrNull(idx) ?: 0f)
                    .coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
            }
        }

        fun encodeGainsCsv(gains: List<Float>): String {
            return List(EqualizerBands.BAND_COUNT) { idx ->
                (gains.getOrNull(idx) ?: 0f)
                    .coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
            }.joinToString(",")
        }
    }
}
