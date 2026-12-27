package com.cartune.player.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cartune.player.BuildConfig
import com.cartune.player.R
import com.cartune.player.cast.CastUiState
import com.cartune.player.data.model.AppLanguage
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.MusicFolder
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song
import com.cartune.player.ui.components.AddToPlaylistDialog
import com.cartune.player.ui.components.AlbumArtImage
import com.cartune.player.ui.components.AutoVolumeDialog
import com.cartune.player.ui.components.CastRouteButton
import com.cartune.player.ui.components.CastingStatusBanner
import com.cartune.player.ui.components.ConfirmDeleteDialog
import com.cartune.player.ui.components.LanguagePickerDialog
import com.cartune.player.ui.components.ManageFoldersSheet
import com.cartune.player.ui.components.MinDurationFilterDialog
import com.cartune.player.ui.components.SongDetailsDialog
import com.cartune.player.ui.components.TextInputDialog
import com.cartune.player.ui.components.formatDuration

private enum class LibraryTab(val labelRes: Int) {
    FOLDERS(R.string.tab_folders),
    SONGS(R.string.tab_songs),
    ALBUMS(R.string.tab_albums),
    ARTISTS(R.string.tab_artists),
    PLAYLISTS(R.string.tab_playlists)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    hasAudioPermission: Boolean,
    songs: List<Song>,
    allSongs: List<Song>,
    allFolders: List<MusicFolder>,
    visibleFolders: List<MusicFolder>,
    minDurationSec: Int,
    autoVolumePercent: Int,
    isAndroidAutoConnected: Boolean,
    playlists: List<Playlist>,
    favoriteSongIds: Set<Long>,
    favoriteSongIdsOrdered: List<Long>,
    currentPlayingSongId: Long?,
    equalizerState: EqualizerState,
    castState: CastUiState,
    isScanning: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSetMinDurationSec: (Int) -> Unit,
    onSetAutoVolumePercent: (Int) -> Unit,
    onOpenEqualizer: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onToggleFolderExcluded: (MusicFolder) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddSongsToPlaylist: (Long, List<Song>) -> Unit,
    onRemoveSongFromPlaylist: (Long, Long) -> Unit,
    onMoveSongInPlaylist: (Long, Int, Int) -> Unit,
    onRenameSong: (Song, String) -> Unit,
    onDeleteSongs: (List<Song>) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var openedFolderPath by remember { mutableStateOf<String?>(null) }
    var openedAlbumName by remember { mutableStateOf<String?>(null) }
    var openedArtistName by remember { mutableStateOf<String?>(null) }
    var openedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var openedFavorites by remember { mutableStateOf(false) }

    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showManageFolders by remember { mutableStateOf(false) }
    var showMinDurationDialog by remember { mutableStateOf(false) }
    var showAutoVolumeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var songToRename by remember { mutableStateOf<Song?>(null) }
    var songForDetails by remember { mutableStateOf<Song?>(null) }
    var songsPendingDelete by remember { mutableStateOf<List<Song>?>(null) }
    var songsPendingPlaylist by remember { mutableStateOf<List<Song>?>(null) }

    val excludedCount = remember(allFolders) { allFolders.count { it.isExcluded } }
    val songsById = remember(songs) { songs.associateBy { it.id } }

    val filteredSongs = remember(songs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) songs
        else songs.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.folderName.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q)
        }
    }

    val selectedSongs = remember(selectedSongIds, songsById) {
        selectedSongIds.mapNotNull { songsById[it] }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (selectedSongIds.isNotEmpty()) {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = stringResource(R.string.selected_count_fmt, selectedSongIds.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { selectedSongIds = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_selection))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        onPlaySongs(selectedSongs, 0)
                        selectedSongIds = emptySet()
                    }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_selected))
                    }
                    IconButton(onClick = {
                        onAddToQueue(selectedSongs)
                        selectedSongIds = emptySet()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = stringResource(R.string.queue_selected))
                    }
                    IconButton(onClick = { songsPendingPlaylist = selectedSongs }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = stringResource(R.string.add_to_playlist))
                    }
                    IconButton(onClick = { songsPendingDelete = selectedSongs }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.delete_selected),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        } else {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val versionTag = "v${BuildConfig.VERSION_NAME}"
                        Text(
                            text = if (equalizerState.enabled) {
                                stringResource(R.string.library_subtitle_eq, versionTag, equalizerState.activePresetName)
                            } else {
                                stringResource(R.string.library_subtitle_default, versionTag)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (equalizerState.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    CastRouteButton()
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.equalizer),
                            tint = if (equalizerState.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.language)) },
                                leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showLanguageDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    val base = stringResource(R.string.auto_volume)
                                    Text(if (autoVolumePercent < 100) "$base ($autoVolumePercent%)" else base)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.VolumeDown,
                                        contentDescription = null,
                                        tint = if (autoVolumePercent < 100) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showAutoVolumeDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    val base = stringResource(R.string.skip_short_audio)
                                    Text(if (minDurationSec > 0) "$base (${minDurationSec}s)" else base)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = if (minDurationSec > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showMinDurationDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    val base = stringResource(R.string.manage_folders)
                                    Text(if (excludedCount > 0) "$base ($excludedCount)" else base)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.FolderOff,
                                        contentDescription = null,
                                        tint = if (excludedCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showManageFolders = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rescan_library)) },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRefresh()
                                }
                            )
                        }
                    }
                }
            )
        }

        if (isScanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (castState.isConnected) {
            CastingStatusBanner(
                deviceName = castState.deviceName,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (!hasAudioPermission) {
            PermissionPromptCard(
                onRequestPermission = onRequestPermission,
                modifier = Modifier.padding(16.dp)
            )
            return
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        val tabs = LibraryTab.entries
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = {
                        selectedTabIndex = idx
                        openedFolderPath = null
                        openedAlbumName = null
                        openedArtistName = null
                        openedPlaylistId = null
                        openedFavorites = false
                    },
                    text = { Text(stringResource(tab.labelRes)) }
                )
            }
        }

        val onToggleSongSelection: (Song) -> Unit = { song ->
            selectedSongIds = if (song.id in selectedSongIds) {
                selectedSongIds - song.id
            } else {
                selectedSongIds + song.id
            }
        }

        when (tabs[selectedTabIndex]) {
            LibraryTab.FOLDERS -> {
                val activeFolderPath = openedFolderPath
                if (activeFolderPath != null) {
                    val folderSongs = remember(filteredSongs, activeFolderPath) {
                        filteredSongs.filter { it.folderPath == activeFolderPath }
                    }
                    val folderName = visibleFolders.firstOrNull { it.path == activeFolderPath }?.name
                        ?: activeFolderPath.substringAfterLast('/')
                    DrillDownSongList(
                        title = folderName,
                        subtitle = "${stringResource(R.string.track_count_fmt, folderSongs.size)} • $activeFolderPath",
                        songs = folderSongs,
                        favoriteSongIds = favoriteSongIds,
                        currentPlayingSongId = currentPlayingSongId,
                        selectedSongIds = selectedSongIds,
                        onBack = { openedFolderPath = null },
                        onPlayAll = { onPlaySongs(folderSongs, 0) },
                        onToggleSelectAll = {
                            val allIds = folderSongs.map { it.id }.toSet()
                            selectedSongIds = if (selectedSongIds.containsAll(allIds) && allIds.isNotEmpty()) {
                                selectedSongIds - allIds
                            } else {
                                selectedSongIds + allIds
                            }
                        },
                        onSongClick = { song, index ->
                            if (selectedSongIds.isNotEmpty()) onToggleSongSelection(song)
                            else onPlaySongs(folderSongs, index)
                        },
                        onSongLongClick = onToggleSongSelection,
                        onPlayNext = onPlayNext,
                        onAddToQueue = { onAddToQueue(listOf(it)) },
                        onAddToPlaylist = { songsPendingPlaylist = listOf(it) },
                        onToggleFavorite = { onToggleFavorite(it.id) },
                        onRename = { songToRename = it },
                        onDelete = { songsPendingDelete = listOf(it) },
                        onDetails = { songForDetails = it }
                    )
                } else {
                    val folders = remember(visibleFolders, searchQuery) {
                        val q = searchQuery.trim().lowercase()
                        if (q.isEmpty()) visibleFolders
                        else visibleFolders.filter {
                            it.name.lowercase().contains(q) || it.path.lowercase().contains(q)
                        }
                    }
                    if (folders.isEmpty()) {
                        EmptyStateMessage(stringResource(R.string.no_folders_found))
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(folders, key = { it.path }) { folder ->
                                FolderRow(
                                    folder = folder,
                                    onClick = { openedFolderPath = folder.path },
                                    onPlayFolder = {
                                        val folderSongs = songs.filter { it.folderPath == folder.path }
                                        onPlaySongs(folderSongs, 0)
                                    },
                                    onExcludeFolder = { onToggleFolderExcluded(folder) }
                                )
                            }
                        }
                    }
                }
            }

            LibraryTab.SONGS -> {
                if (filteredSongs.isEmpty()) {
                    EmptyStateMessage(stringResource(R.string.no_tracks_found))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filteredSongs, key = { _, song -> song.id }) { index, song ->
                            SongRow(
                                song = song,
                                isPlaying = song.id == currentPlayingSongId,
                                isFavorite = song.id in favoriteSongIds,
                                isSelected = song.id in selectedSongIds,
                                inSelectionMode = selectedSongIds.isNotEmpty(),
                                onClick = {
                                    if (selectedSongIds.isNotEmpty()) onToggleSongSelection(song)
                                    else onPlaySongs(filteredSongs, index)
                                },
                                onLongClick = { onToggleSongSelection(song) },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(listOf(song)) },
                                onAddToPlaylist = { songsPendingPlaylist = listOf(song) },
                                onToggleFavorite = { onToggleFavorite(song.id) },
                                onRename = { songToRename = song },
                                onDelete = { songsPendingDelete = listOf(song) },
                                onDetails = { songForDetails = song }
                            )
                        }
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                val activeAlbum = openedAlbumName
                if (activeAlbum != null) {
                    val albumSongs = remember(filteredSongs, activeAlbum) {
                        filteredSongs.filter { it.album == activeAlbum }
                    }
                    DrillDownSongList(
                        title = activeAlbum,
                        subtitle = stringResource(R.string.track_count_fmt, albumSongs.size),
                        songs = albumSongs,
                        favoriteSongIds = favoriteSongIds,
                        currentPlayingSongId = currentPlayingSongId,
                        selectedSongIds = selectedSongIds,
                        onBack = { openedAlbumName = null },
                        onPlayAll = { onPlaySongs(albumSongs, 0) },
                        onToggleSelectAll = {
                            val allIds = albumSongs.map { it.id }.toSet()
                            selectedSongIds = if (selectedSongIds.containsAll(allIds) && allIds.isNotEmpty()) {
                                selectedSongIds - allIds
                            } else {
                                selectedSongIds + allIds
                            }
                        },
                        onSongClick = { song, index ->
                            if (selectedSongIds.isNotEmpty()) onToggleSongSelection(song)
                            else onPlaySongs(albumSongs, index)
                        },
                        onSongLongClick = onToggleSongSelection,
                        onPlayNext = onPlayNext,
                        onAddToQueue = { onAddToQueue(listOf(it)) },
                        onAddToPlaylist = { songsPendingPlaylist = listOf(it) },
                        onToggleFavorite = { onToggleFavorite(it.id) },
                        onRename = { songToRename = it },
                        onDelete = { songsPendingDelete = listOf(it) },
                        onDetails = { songForDetails = it }
                    )
                } else {
                    val albums = remember(filteredSongs) {
                        filteredSongs.groupBy { it.album }
                            .entries
                            .sortedBy { it.key.lowercase() }
                    }
                    if (albums.isEmpty()) {
                        EmptyStateMessage(stringResource(R.string.no_albums_found))
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(albums, key = { it.key }) { (album, albumSongs) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openedAlbumName = album }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArtImage(
                                        uri = albumSongs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                        size = 48.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${albumSongs.firstOrNull()?.artist ?: stringResource(R.string.unknown_artist)} • ${stringResource(R.string.track_count_fmt, albumSongs.size)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onPlaySongs(albumSongs, 0) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_album))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                val activeArtist = openedArtistName
                if (activeArtist != null) {
                    val artistSongs = remember(filteredSongs, activeArtist) {
                        filteredSongs.filter { it.artist == activeArtist }
                    }
                    DrillDownSongList(
                        title = activeArtist,
                        subtitle = stringResource(R.string.track_count_fmt, artistSongs.size),
                        songs = artistSongs,
                        favoriteSongIds = favoriteSongIds,
                        currentPlayingSongId = currentPlayingSongId,
                        selectedSongIds = selectedSongIds,
                        onBack = { openedArtistName = null },
                        onPlayAll = { onPlaySongs(artistSongs, 0) },
                        onToggleSelectAll = {
                            val allIds = artistSongs.map { it.id }.toSet()
                            selectedSongIds = if (selectedSongIds.containsAll(allIds) && allIds.isNotEmpty()) {
                                selectedSongIds - allIds
                            } else {
                                selectedSongIds + allIds
                            }
                        },
                        onSongClick = { song, index ->
                            if (selectedSongIds.isNotEmpty()) onToggleSongSelection(song)
                            else onPlaySongs(artistSongs, index)
                        },
                        onSongLongClick = onToggleSongSelection,
                        onPlayNext = onPlayNext,
                        onAddToQueue = { onAddToQueue(listOf(it)) },
                        onAddToPlaylist = { songsPendingPlaylist = listOf(it) },
                        onToggleFavorite = { onToggleFavorite(it.id) },
                        onRename = { songToRename = it },
                        onDelete = { songsPendingDelete = listOf(it) },
                        onDetails = { songForDetails = it }
                    )
                } else {
                    val artists = remember(filteredSongs) {
                        filteredSongs.groupBy { it.artist }
                            .entries
                            .sortedBy { it.key.lowercase() }
                    }
                    if (artists.isEmpty()) {
                        EmptyStateMessage(stringResource(R.string.no_artists_found))
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(artists, key = { it.key }) { (artist, artistSongs) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openedArtistName = artist }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.track_count_fmt, artistSongs.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onPlaySongs(artistSongs, 0) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_artist))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                val favoriteSongs = remember(favoriteSongIdsOrdered, songsById) {
                    favoriteSongIdsOrdered.mapNotNull { songsById[it] }
                }
                val activePlaylist = playlists.firstOrNull { it.id == openedPlaylistId }
                if (openedFavorites) {
                    FavorListDetailView(
                        songs = favoriteSongs,
                        currentPlayingSongId = currentPlayingSongId,
                        onBack = { openedFavorites = false },
                        onPlayAll = { onPlaySongs(favoriteSongs, 0) },
                        onPlaySongAt = { idx -> onPlaySongs(favoriteSongs, idx) },
                        onUnlike = { songId -> onToggleFavorite(songId) }
                    )
                } else if (activePlaylist != null) {
                    val playlistSongs = remember(activePlaylist, songsById) {
                        activePlaylist.songIds.mapNotNull { songsById[it] }
                    }
                    PlaylistDetailView(
                        playlist = activePlaylist,
                        songs = playlistSongs,
                        currentPlayingSongId = currentPlayingSongId,
                        onBack = { openedPlaylistId = null },
                        onPlayAll = { onPlaySongs(playlistSongs, 0) },
                        onPlaySongAt = { idx -> onPlaySongs(playlistSongs, idx) },
                        onMoveSong = { from, to -> onMoveSongInPlaylist(activePlaylist.id, from, to) },
                        onRemoveSong = { songId -> onRemoveSongFromPlaylist(activePlaylist.id, songId) }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.playlist_count_fmt, playlists.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(onClick = { showCreatePlaylistDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.new_playlist))
                            }
                        }
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item(key = "favor_list_pinned") {
                                FavorListRow(
                                    trackCount = favoriteSongs.size,
                                    onClick = { openedFavorites = true },
                                    onPlay = { onPlaySongs(favoriteSongs, 0) }
                                )
                            }
                            items(playlists, key = { it.id }) { playlist ->
                                PlaylistRow(
                                    playlist = playlist,
                                    onClick = { openedPlaylistId = playlist.id },
                                    onPlay = {
                                        val listSongs = playlist.songIds.mapNotNull { songsById[it] }
                                        onPlaySongs(listSongs, 0)
                                    },
                                    onRename = { playlistToRename = playlist },
                                    onDelete = { onDeletePlaylist(playlist.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManageFolders) {
        ManageFoldersSheet(
            folders = allFolders,
            onToggleExcluded = onToggleFolderExcluded,
            onDismiss = { showManageFolders = false }
        )
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguage = AppLanguage.current(),
            onSelectLanguage = { language ->
                showLanguageDialog = false
                AppLanguage.apply(language)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showMinDurationDialog) {
        MinDurationFilterDialog(
            currentMinSec = minDurationSec,
            allSongs = allSongs,
            onApply = { seconds ->
                onSetMinDurationSec(seconds)
                showMinDurationDialog = false
            },
            onDismiss = { showMinDurationDialog = false }
        )
    }

    if (showAutoVolumeDialog) {
        AutoVolumeDialog(
            currentPercent = autoVolumePercent,
            isAndroidAutoConnected = isAndroidAutoConnected,
            onApply = { percent ->
                onSetAutoVolumePercent(percent)
                showAutoVolumeDialog = false
            },
            onDismiss = { showAutoVolumeDialog = false }
        )
    }

    if (showCreatePlaylistDialog) {
        TextInputDialog(
            title = stringResource(R.string.new_playlist),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }

    playlistToRename?.let { playlist ->
        TextInputDialog(
            title = stringResource(R.string.rename_playlist),
            label = stringResource(R.string.playlist_name),
            initialValue = playlist.name,
            confirmLabel = stringResource(R.string.rename),
            onDismiss = { playlistToRename = null },
            onConfirm = { newName ->
                onRenamePlaylist(playlist.id, newName)
                playlistToRename = null
            }
        )
    }

    songToRename?.let { song ->
        TextInputDialog(
            title = stringResource(R.string.rename_audio_file),
            label = stringResource(R.string.file_name_label),
            initialValue = song.displayName.substringBeforeLast('.'),
            confirmLabel = stringResource(R.string.rename),
            onDismiss = { songToRename = null },
            onConfirm = { newBaseName ->
                onRenameSong(song, newBaseName)
                songToRename = null
            }
        )
    }

    songForDetails?.let { song ->
        SongDetailsDialog(
            song = song,
            onDismiss = { songForDetails = null }
        )
    }

    songsPendingDelete?.let { toDelete ->
        ConfirmDeleteDialog(
            songs = toDelete,
            onDismiss = { songsPendingDelete = null },
            onConfirm = {
                onDeleteSongs(toDelete)
                songsPendingDelete = null
                selectedSongIds = emptySet()
            }
        )
    }

    songsPendingPlaylist?.let { toAdd ->
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { songsPendingPlaylist = null },
            onSelectPlaylist = { playlist ->
                onAddSongsToPlaylist(playlist.id, toAdd)
                songsPendingPlaylist = null
                selectedSongIds = emptySet()
            },
            onCreateNewPlaylist = { name ->
                onCreatePlaylist(name)
            }
        )
    }
}

@Composable
private fun PermissionPromptCard(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRequestPermission) {
                Text(stringResource(R.string.grant_permission))
            }
        }
    }
}

@Composable
private fun EmptyStateMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FolderRow(
    folder: MusicFolder,
    onClick: () -> Unit,
    onPlayFolder: () -> Unit,
    onExcludeFolder: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stringResource(R.string.track_count_fmt, folder.songCount)} • ${folder.path}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPlayFolder) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_folder))
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.folder_options))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.hide_folder)) },
                    leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onExcludeFolder()
                    }
                )
            }
        }
    }
}

@Composable
private fun DrillDownSongList(
    title: String,
    subtitle: String,
    songs: List<Song>,
    favoriteSongIds: Set<Long>,
    currentPlayingSongId: Long?,
    selectedSongIds: Set<Long>,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onSongClick: (Song, Int) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onRename: (Song) -> Unit,
    onDelete: (Song) -> Unit,
    onDetails: (Song) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleSelectAll) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
                FilledTonalButton(onClick = onPlayAll, enabled = songs.isNotEmpty()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.play))
                }
            }
        }

        if (songs.isEmpty()) {
            EmptyStateMessage(stringResource(R.string.folder_empty))
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        song = song,
                        isPlaying = song.id == currentPlayingSongId,
                        isFavorite = song.id in favoriteSongIds,
                        isSelected = song.id in selectedSongIds,
                        inSelectionMode = selectedSongIds.isNotEmpty(),
                        onClick = { onSongClick(song, index) },
                        onLongClick = { onSongLongClick(song) },
                        onPlayNext = { onPlayNext(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                        onToggleFavorite = { onToggleFavorite(song) },
                        onRename = { onRename(song) },
                        onDelete = { onDelete(song) },
                        onDetails = { onDetails(song) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    song: Song,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDetails: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.background
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
        AlbumArtImage(uri = song.albumArtUri, size = 46.dp, cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${song.artist} • ${formatDuration(song.durationMs)} • ${song.folderName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = stringResource(R.string.in_favor_list),
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(18.dp)
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.track_options))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.play_next)) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    onClick = { menuExpanded = false; onPlayNext() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_to_queue)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                    onClick = { menuExpanded = false; onAddToQueue() }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (isFavorite) R.string.remove_from_favor_list
                                else R.string.add_to_favor_list
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null
                        )
                    },
                    onClick = { menuExpanded = false; onToggleFavorite() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_to_playlist)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    onClick = { menuExpanded = false; onAddToPlaylist() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rename_file)) },
                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                    onClick = { menuExpanded = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.file_details)) },
                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    onClick = { menuExpanded = false; onDetails() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete_file), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun FavorListRow(
    trackCount: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.favor_list),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.liked_track_count_fmt, trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onPlay, enabled = trackCount > 0) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_favor_list))
        }
    }
}

@Composable
private fun FavorListDetailView(
    songs: List<Song>,
    currentPlayingSongId: Long?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlaySongAt: (Int) -> Unit,
    onUnlike: (Long) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.favor_list),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.track_count_fmt, songs.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onPlayAll, enabled = songs.isNotEmpty()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.play))
                }
            }
        }

        if (songs.isEmpty()) {
            EmptyStateMessage(stringResource(R.string.favor_empty))
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                    val isPlaying = song.id == currentPlayingSongId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlaySongAt(index) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtImage(uri = song.albumArtUri, size = 44.dp, cornerRadius = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                        IconButton(onClick = { onUnlike(song.id) }) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = stringResource(R.string.remove_from_favor_list),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.track_count_fmt, playlist.songIds.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onPlay, enabled = playlist.songIds.isNotEmpty()) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_playlist))
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.playlist_options))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rename)) },
                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                    onClick = { menuExpanded = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: Playlist,
    songs: List<Song>,
    currentPlayingSongId: Long?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlaySongAt: (Int) -> Unit,
    onMoveSong: (Int, Int) -> Unit,
    onRemoveSong: (Long) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.track_count_fmt, songs.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onPlayAll, enabled = songs.isNotEmpty()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.play))
                }
            }
        }

        if (songs.isEmpty()) {
            EmptyStateMessage(stringResource(R.string.playlist_empty))
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                    val isPlaying = song.id == currentPlayingSongId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlaySongAt(index) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtImage(uri = song.albumArtUri, size = 44.dp, cornerRadius = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                        IconButton(
                            onClick = { onMoveSong(index, index - 1) },
                            enabled = index > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up))
                        }
                        IconButton(
                            onClick = { onMoveSong(index, index + 1) },
                            enabled = index < songs.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down))
                        }
                        IconButton(onClick = { onRemoveSong(song.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.remove_from_playlist))
                        }
                    }
                }
            }
        }
    }
}
