package com.cartune.player.ui.components

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.cartune.player.R
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.AppLanguage
import com.cartune.player.data.model.MusicFolder
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song
import com.cartune.player.data.repository.PlaybackLogic
import com.cartune.player.ui.PlaybackUiState
import kotlin.math.roundToInt

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun AlbumArtImage(
    uri: Uri?,
    size: Dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (uri != null) {
            SubcomposeAsyncImage(
                model = uri,
                contentDescription = "Album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                error = {
                    DefaultArtIcon(size)
                },
                loading = {
                    DefaultArtIcon(size)
                }
            )
        } else {
            DefaultArtIcon(size)
        }
    }
}

@Composable
private fun DefaultArtIcon(containerSize: Dp) {
    Box(
        modifier = Modifier
            .size(containerSize)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size((containerSize * 0.48f).coerceAtLeast(20.dp))
        )
    }
}

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = playbackState.currentSong ?: return
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumArtImage(uri = song.albumArtUri, size = 44.dp, cornerRadius = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (playbackState.isPlaying) R.string.pause else R.string.play)
                    )
                }
                IconButton(onClick = onSkipNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.next)
                    )
                }
            }
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    confirmLabel: String = "Save",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.trim().isNotEmpty()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    songs: List<Song>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val message = if (songs.size == 1) {
        stringResource(R.string.delete_single_msg, songs.first().displayName)
    } else {
        stringResource(R.string.delete_multi_msg, songs.size)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text(stringResource(R.string.delete_audio_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SongDetailsDialog(
    song: Song,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val formattedSize = remember(song.sizeBytes) {
        Formatter.formatShortFileSize(context, song.sizeBytes)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.file_details)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow(stringResource(R.string.detail_title), song.title)
                DetailRow(stringResource(R.string.detail_artist), song.artist)
                DetailRow(stringResource(R.string.detail_album), song.album)
                DetailRow(stringResource(R.string.detail_file_name), song.displayName)
                DetailRow(stringResource(R.string.detail_folder), song.folderPath)
                DetailRow(stringResource(R.string.detail_duration), formatDuration(song.durationMs))
                DetailRow(stringResource(R.string.detail_size), formattedSize)
                if (song.mimeType.isNotBlank()) {
                    DetailRow(stringResource(R.string.detail_format), song.mimeType)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreateNewPlaylist: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    if (showCreate) {
        TextInputDialog(
            title = stringResource(R.string.new_playlist),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                onCreateNewPlaylist(name)
                showCreate = false
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_playlist)) },
        text = {
            if (playlists.isEmpty()) {
                Text(stringResource(R.string.no_playlists_yet))
            } else {
                LazyColumn(modifier = Modifier.height((playlists.size * 56).coerceAtMost(280).dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        ListItem(
                            headlineContent = { Text(playlist.name) },
                            supportingContent = { Text(stringResource(R.string.track_count_fmt, playlist.songIds.size)) },
                            modifier = Modifier.clickable { onSelectPlaylist(playlist) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showCreate = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.new_playlist))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun LanguagePickerDialog(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.select_language)) },
        text = {
            LazyColumn(modifier = Modifier.height(360.dp)) {
                items(AppLanguage.entries) { language ->
                    val label = if (language == AppLanguage.SYSTEM) {
                        stringResource(R.string.language_system_default)
                    } else {
                        language.nativeLabel
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(language) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = language == currentLanguage,
                            onClick = { onSelectLanguage(language) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinDurationFilterDialog(
    currentMinSec: Int,
    allSongs: List<Song>,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draftSec by remember(currentMinSec) {
        mutableStateOf(currentMinSec.coerceIn(0, PreferencesManager.MAX_MIN_DURATION_SEC))
    }
    var textValue by remember(currentMinSec) { mutableStateOf(draftSec.toString()) }
    val hiddenCount = remember(allSongs, draftSec) {
        PlaybackLogic.countShortAudio(allSongs, draftSec)
    }
    val presets = listOf(0, 10, 15, 30, 60)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skip_short_audio)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.skip_short_audio_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (draftSec <= 0) {
                        stringResource(R.string.skip_short_audio_off)
                    } else {
                        stringResource(R.string.skip_short_audio_active_fmt, draftSec, hiddenCount)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (draftSec > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = draftSec == preset,
                            onClick = {
                                draftSec = preset
                                textValue = preset.toString()
                            },
                            label = {
                                Text(
                                    if (preset == 0) stringResource(R.string.skip_short_audio_preset_off)
                                    else stringResource(R.string.skip_short_audio_preset_sec_fmt, preset)
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        textValue = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null) {
                            draftSec = parsed.coerceIn(0, PreferencesManager.MAX_MIN_DURATION_SEC)
                        } else if (digits.isEmpty()) {
                            draftSec = 0
                        }
                    },
                    label = { Text(stringResource(R.string.skip_short_audio_seconds_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = draftSec.coerceAtMost(120).toFloat(),
                    onValueChange = {
                        val sec = it.roundToInt()
                        draftSec = sec
                        textValue = sec.toString()
                    },
                    valueRange = 0f..120f
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draftSec) }) {
                Text(stringResource(R.string.skip_short_audio_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoVolumeDialog(
    currentPercent: Int,
    isAndroidAutoConnected: Boolean,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draftPercent by remember(currentPercent) {
        mutableStateOf(
            currentPercent.coerceIn(
                PreferencesManager.MIN_AUTO_VOLUME_PERCENT,
                PreferencesManager.DEFAULT_AUTO_VOLUME_PERCENT
            )
        )
    }
    val presets = PlaybackLogic.AUTO_VOLUME_PRESETS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auto_volume)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.auto_volume_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        draftPercent >= 100 -> stringResource(R.string.auto_volume_status_off)
                        isAndroidAutoConnected -> stringResource(R.string.auto_volume_status_active_fmt, draftPercent)
                        else -> stringResource(R.string.auto_volume_status_standby_fmt, draftPercent)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (draftPercent < 100) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = draftPercent == preset,
                            onClick = { draftPercent = preset },
                            label = {
                                Text(
                                    if (preset == 100) "100%"
                                    else "$preset%"
                                )
                            }
                        )
                    }
                }
                Slider(
                    value = draftPercent.toFloat(),
                    onValueChange = { draftPercent = it.roundToInt() },
                    valueRange = PreferencesManager.MIN_AUTO_VOLUME_PERCENT.toFloat()..
                        PreferencesManager.DEFAULT_AUTO_VOLUME_PERCENT.toFloat()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draftPercent) }) {
                Text(stringResource(R.string.skip_short_audio_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageFoldersSheet(
    folders: List<MusicFolder>,
    onToggleExcluded: (MusicFolder) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.manage_folders_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.manage_folders_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            if (folders.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_folders_found),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(folders, key = { it.path }) { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            supportingContent = {
                                Text(
                                    "${stringResource(R.string.track_count_fmt, folder.songCount)} • ${folder.path}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { onToggleExcluded(folder) }) {
                                    Icon(
                                        imageVector = if (folder.isExcluded) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(
                                            if (folder.isExcluded) R.string.folder_hidden else R.string.folder_visible
                                        ),
                                        tint = if (folder.isExcluded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            modifier = Modifier.clickable { onToggleExcluded(folder) }
                        )
                    }
                }
            }
        }
    }
}
