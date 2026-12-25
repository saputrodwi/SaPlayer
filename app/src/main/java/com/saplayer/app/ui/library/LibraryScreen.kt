package com.saplayer.app.ui.library

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.saplayer.app.R
import com.saplayer.app.data.scanner.AudioPermissions
import com.saplayer.app.domain.LibraryOrganizer
import com.saplayer.app.domain.PlaylistOrganizer
import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.domain.model.Playlist
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField
import com.saplayer.app.domain.model.SongSource
import com.saplayer.app.library.LibraryFailure
import com.saplayer.app.library.LibraryUiState
import com.saplayer.app.library.LibraryViewModel
import com.saplayer.app.player.PlayerUiState
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.player.QueueItem
import com.saplayer.app.ui.components.SaSegmentedControl
import com.saplayer.app.ui.player.MiniPlayerBar
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing
import kotlinx.coroutines.launch

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    GENRE,
    PLAYLISTS,
    FOLDERS,
}

private val COLLECTION_TABS = listOf(LibraryTab.PLAYLISTS, LibraryTab.GENRE, LibraryTab.FOLDERS)
private const val COLLECTION_TAB_COLUMNS = 3

private enum class LibraryNavItem(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    SONGS(R.string.tab_songs, R.drawable.ic_sa_song),
    ALBUMS(R.string.tab_albums, R.drawable.ic_sa_album),
    ARTISTS(R.string.tab_artists, R.drawable.ic_sa_artist),
    COLLECTION(R.string.tab_collection, R.drawable.ic_sa_collection),
}

sealed interface LibraryDetail {
    data class Album(val key: String, val title: String) : LibraryDetail
    data class Artist(val key: String, val name: String) : LibraryDetail
    data class Genre(val key: String, val name: String) : LibraryDetail
    data class Folder(val path: String, val name: String) : LibraryDetail
    data class Playlist(val id: Long) : LibraryDetail
    data class Auto(val type: AutoPlaylist) : LibraryDetail
}

private data class ExportRequest(
    val name: String,
    val songs: List<Song>,
)

@Composable
fun LibraryRoute(
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
    detail: LibraryDetail? = null,
    selectedTab: LibraryTab = LibraryTab.SONGS,
    onTabSelected: (LibraryTab) -> Unit = {},
    onDetailSelected: (LibraryDetail?) -> Unit = {},
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var hasAudioPermission by remember {
        mutableStateOf(AudioPermissions.hasAudioPermission(context))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAudioPermission = AudioPermissions.hasAudioPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val audioPermission = remember { AudioPermissions.readPermission() }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.addFolder(treeUri)
        }
    }
    var exportRequest by remember { mutableStateOf<ExportRequest?>(null) }
    val importPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importPlaylist(uri)
        }
    }
    val exportPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(M3U_MIME_TYPE),
    ) { uri ->
        val request = exportRequest
        exportRequest = null
        if (uri != null && request != null) {
            viewModel.exportPlaylist(uri, request.songs)
        }
    }

    LaunchedEffect(hasAudioPermission) {
        viewModel.onLibraryStarted(hasAudioPermission)
    }

    val failure = state.failure
    LaunchedEffect(failure) {
        if (failure != null) {
            snackbarHostState.showSnackbar(context.getString(failure.messageRes()))
            viewModel.clearFailure()
        }
    }

    if (detail != null) {
        BackHandler { onDetailSelected(null) }
    }

    LibraryScreen(
        state = state,
        playerState = playerState,
        hasAudioPermission = hasAudioPermission,
        selectedTab = selectedTab,
        detail = detail,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::setQuery,
        onSongSortChange = viewModel::setSongSort,
        onSongSortDirectionChange = viewModel::setSongSortDescending,
        onSongFilterChange = viewModel::setSongFilter,
        onAlbumLayoutChange = viewModel::setAlbumLayout,
        onArtistLayoutChange = viewModel::setArtistLayout,
        onArtworkSizeChange = viewModel::setArtworkSize,
        onTabSelected = onTabSelected,
        onDetailSelected = onDetailSelected,
        onRequestPermission = { permissionLauncher.launch(audioPermission) },
        onScan = viewModel::scanNow,
        onAddFolder = { folderPicker.launch(null) },
        onTogglePlay = playerViewModel::togglePlayPause,
        onOpenPlayer = onOpenPlayer,
        onPlaySongs = playerViewModel::playSongs,
        onPlayShuffled = playerViewModel::playSongsShuffled,
        onPlayNext = playerViewModel::playNext,
        onAddToQueue = playerViewModel::addToQueue,
        onOpenSettings = onOpenSettings,
        onToggleFavorite = viewModel::setFavorite,
        onCreatePlaylist = viewModel::createPlaylist,
        onRenamePlaylist = viewModel::renamePlaylist,
        onDeletePlaylist = viewModel::deletePlaylist,
        onAddSongToPlaylist = viewModel::addSongToPlaylist,
        onAddSongsToPlaylist = viewModel::addSongsToPlaylist,
        onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
        onReorderPlaylist = viewModel::reorderPlaylist,
        onRequestImportPlaylist = { importPlaylistLauncher.launch(arrayOf("*/*")) },
        onRequestExportPlaylist = { playlist ->
            exportRequest = ExportRequest(playlist.name, playlist.songs)
            exportPlaylistLauncher.launch("${sanitizeFileName(playlist.name)}.m3u8")
        },
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    playerState: PlayerUiState,
    hasAudioPermission: Boolean,
    selectedTab: LibraryTab,
    detail: LibraryDetail?,
    snackbarHostState: SnackbarHostState,
    onQueryChange: (String) -> Unit,
    onSongSortChange: (SongSortField) -> Unit = {},
    onSongSortDirectionChange: (Boolean) -> Unit = {},
    onSongFilterChange: (LibraryFilter) -> Unit = {},
    onAlbumLayoutChange: (LibraryLayout) -> Unit = {},
    onArtistLayoutChange: (LibraryLayout) -> Unit = {},
    onArtworkSizeChange: (ArtworkSize) -> Unit = {},
    onTabSelected: (LibraryTab) -> Unit,
    onDetailSelected: (LibraryDetail?) -> Unit,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onAddFolder: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayShuffled: (List<Song>) -> Unit = {},
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    onToggleFavorite: (Song, Boolean) -> Unit = { _, _ -> },
    onCreatePlaylist: (String, String?) -> Unit = { _, _ -> },
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onAddSongToPlaylist: (Long, String) -> Unit = { _, _ -> },
    onAddSongsToPlaylist: (Long, List<Song>) -> Unit = { _, _ -> },
    onRemoveSongFromPlaylist: (Long, String) -> Unit = { _, _ -> },
    onReorderPlaylist: (Long, List<String>) -> Unit = { _, _ -> },
    onRequestImportPlaylist: () -> Unit = {},
    onRequestExportPlaylist: (Playlist) -> Unit = {},
) {
    val unknownTitle = stringResource(R.string.unknown_title)
    val localFile = stringResource(R.string.local_file)
    val unknownAlbum = stringResource(R.string.unknown_album)
    val unknownArtist = stringResource(R.string.unknown_artist)
    val unknownGenre = stringResource(R.string.unknown_genre)
    val rootFolder = stringResource(R.string.root_folder)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playNextLabel = stringResource(R.string.action_play_next)
    val addToQueueLabel = stringResource(R.string.action_add_to_queue)
    val playNextConfirmation = stringResource(R.string.queue_play_next_confirmation)
    val addToQueueConfirmation = stringResource(R.string.queue_add_to_queue_confirmation)
    val enqueueNext: (Song) -> Unit = { song ->
        onPlayNext(song)
        scope.launch { snackbarHostState.showSnackbar(playNextConfirmation) }
    }
    val enqueueEnd: (Song) -> Unit = { song ->
        onAddToQueue(song)
        scope.launch { snackbarHostState.showSnackbar(addToQueueConfirmation) }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var createForSong by remember { mutableStateOf<Song?>(null) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var addSongsTarget by remember { mutableStateOf<Playlist?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    val tabStateHolder = rememberSaveableStateHolder()
    var lastCollectionTab by rememberSaveable { mutableStateOf(LibraryTab.PLAYLISTS) }
    val activeCollectionTab = if (selectedTab in COLLECTION_TABS) {
        selectedTab
    } else {
        lastCollectionTab
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab in COLLECTION_TABS) {
            lastCollectionTab = selectedTab
        }
    }
    val selectedNavItem = when (selectedTab) {
        LibraryTab.SONGS -> LibraryNavItem.SONGS
        LibraryTab.ALBUMS -> LibraryNavItem.ALBUMS
        LibraryTab.ARTISTS -> LibraryNavItem.ARTISTS
        LibraryTab.GENRE, LibraryTab.PLAYLISTS, LibraryTab.FOLDERS -> LibraryNavItem.COLLECTION
    }

    val currentDetail = detail
    val manualPlaylist = (currentDetail as? LibraryDetail.Playlist)?.let { playlistDetail ->
        state.playlists.firstOrNull { it.id == playlistDetail.id }
    }
    val playlistMissing = currentDetail is LibraryDetail.Playlist && manualPlaylist == null
    LaunchedEffect(playlistMissing) {
        if (playlistMissing) onDetailSelected(null)
    }
    val detailSongs = remember(state.songs, state.allSongs, manualPlaylist, currentDetail) {
        when (currentDetail) {
            is LibraryDetail.Album -> LibraryOrganizer.songsInAlbum(state.songs, currentDetail.key)
            is LibraryDetail.Artist -> LibraryOrganizer.songsInArtist(state.songs, currentDetail.key)
            is LibraryDetail.Genre -> LibraryOrganizer.songsInGenre(state.songs, currentDetail.key)
            is LibraryDetail.Folder -> LibraryOrganizer.songsInFolder(state.songs, currentDetail.path)
            is LibraryDetail.Playlist -> manualPlaylist?.songs.orEmpty()
            is LibraryDetail.Auto -> PlaylistOrganizer.songsFor(currentDetail.type, state.allSongs)
            null -> emptyList()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Column {
                if (playerState.queue.isNotEmpty()) {
                    val current = playerState.currentItem
                    MiniPlayerBar(
                        title = current?.title?.takeIf { it.isNotBlank() } ?: unknownTitle,
                        subtitle = current?.artist?.takeIf { it.isNotBlank() } ?: localFile,
                        isPlaying = playerState.isPlaying,
                        onTogglePlay = onTogglePlay,
                        onOpen = onOpenPlayer,
                        progress = playerState.progress,
                        artworkRef = playerState.artworkRef,
                    )
                }
                NavigationBar {
                    LibraryNavItem.entries.forEach { item ->
                        val selected = selectedNavItem == item
                        NavigationBarItem(
                            selected = selected,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            onClick = {
                                when (item) {
                                    LibraryNavItem.SONGS -> onTabSelected(LibraryTab.SONGS)
                                    LibraryNavItem.ALBUMS -> onTabSelected(LibraryTab.ALBUMS)
                                    LibraryNavItem.ARTISTS -> onTabSelected(LibraryTab.ARTISTS)
                                    LibraryNavItem.COLLECTION -> {
                                        onTabSelected(activeCollectionTab)
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconMedium),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (currentDetail != null) {
                val title = when (currentDetail) {
                    is LibraryDetail.Album -> currentDetail.title.ifBlank { unknownAlbum }
                    is LibraryDetail.Artist -> currentDetail.name.ifBlank { unknownArtist }
                    is LibraryDetail.Genre -> currentDetail.name.ifBlank { unknownGenre }
                    is LibraryDetail.Folder -> currentDetail.name.ifBlank { rootFolder }
                    is LibraryDetail.Playlist -> manualPlaylist?.name
                        ?: stringResource(R.string.tab_playlists)

                    is LibraryDetail.Auto -> stringResource(currentDetail.type.titleRes())
                }
                val countText = pluralStringResource(
                    R.plurals.song_count,
                    detailSongs.size,
                    detailSongs.size,
                )
                DetailHeader(
                    title = title,
                    subtitle = countText,
                    onBack = { onDetailSelected(null) },
                    trailing = {
                        if (manualPlaylist != null) {
                            val addSongsLabel = stringResource(R.string.playlist_add_songs)
                            val exportLabel = stringResource(R.string.playlist_export)
                            val renameLabel = stringResource(R.string.playlist_rename)
                            val deleteLabel = stringResource(R.string.playlist_delete)
                            SongOverflowMenu(
                                actions = listOf(
                                    SongAction(
                                        label = addSongsLabel,
                                        iconRes = R.drawable.ic_sa_add,
                                    ) { addSongsTarget = manualPlaylist },
                                    SongAction(
                                        label = exportLabel,
                                        iconRes = R.drawable.ic_sa_import,
                                    ) { onRequestExportPlaylist(manualPlaylist) },
                                    SongAction(
                                        label = renameLabel,
                                    ) { renameTarget = manualPlaylist },
                                    SongAction(
                                        label = deleteLabel,
                                        iconRes = R.drawable.ic_sa_delete,
                                    ) { deleteTarget = manualPlaylist },
                                ),
                            )
                        }
                    },
                )
                if (detailSongs.isEmpty()) {
                    if (manualPlaylist != null) {
                        PlaylistDetailEmptyState(
                            message = stringResource(R.string.playlist_screen_empty),
                            actionLabel = stringResource(R.string.playlist_add_songs),
                            onAction = { addSongsTarget = manualPlaylist },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    } else {
                        EmptyLibraryMessage(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                } else {
                    val addToPlaylistLabel = stringResource(R.string.playlist_add_to)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            horizontal = Spacing.lg,
                            vertical = Spacing.xs,
                        ),
                    ) {
                        item(key = "detail_actions") {
                            PlaylistDetailActions(
                                onPlayAll = { onPlaySongs(detailSongs, 0) },
                                onShuffle = { onPlayShuffled(detailSongs) },
                            )
                        }
                        itemsIndexed(
                            items = detailSongs,
                            key = { _, song -> song.uri },
                        ) { index, song ->
                            val playlist = manualPlaylist
                            if (playlist != null) {
                                val moveUpLabel = stringResource(R.string.playlist_move_up)
                                val moveDownLabel = stringResource(R.string.playlist_move_down)
                                val removeLabel = stringResource(R.string.playlist_remove_song)
                                SongRow(
                                    song = song,
                                    onClick = { onPlaySongs(detailSongs, index) },
                                    onToggleFavorite = {
                                        onToggleFavorite(song, !song.isFavorite)
                                    },
                                    showDuration = false,
                                    trailing = {
                                        SongOverflowMenu(
                                            actions = buildList {
                                                add(
                                                    SongAction(
                                                        label = playNextLabel,
                                                        iconRes = R.drawable.ic_sa_play_next,
                                                    ) { enqueueNext(song) },
                                                )
                                                add(
                                                    SongAction(
                                                        label = addToQueueLabel,
                                                        iconRes = R.drawable.ic_sa_add_to_queue,
                                                    ) { enqueueEnd(song) },
                                                )
                                                if (index > 0) {
                                                    add(
                                                        SongAction(
                                                            label = moveUpLabel,
                                                        ) {
                                                            onReorderPlaylist(
                                                                playlist.id,
                                                                PlaylistOrganizer.moveItem(
                                                                    detailSongs.map { it.uri },
                                                                    index,
                                                                    index - 1,
                                                                ),
                                                            )
                                                        },
                                                    )
                                                }
                                                if (index < detailSongs.lastIndex) {
                                                    add(
                                                        SongAction(
                                                            label = moveDownLabel,
                                                        ) {
                                                            onReorderPlaylist(
                                                                playlist.id,
                                                                PlaylistOrganizer.moveItem(
                                                                    detailSongs.map { it.uri },
                                                                    index,
                                                                    index + 1,
                                                                ),
                                                            )
                                                        },
                                                    )
                                                }
                                                add(
                                                    SongAction(
                                                        label = removeLabel,
                                                        iconRes = R.drawable.ic_sa_delete,
                                                    ) {
                                                        onRemoveSongFromPlaylist(
                                                            playlist.id,
                                                            song.uri,
                                                        )
                                                    },
                                                )
                                                add(
                                                    SongAction(
                                                        label = addToPlaylistLabel,
                                                        iconRes = R.drawable.ic_sa_playlist,
                                                    ) {
                                                        addToPlaylistSong = song
                                                    },
                                                )
                                            },
                                        )
                                    },
                                )
                            } else {
                                SongRow(
                                    song = song,
                                    onClick = { onPlaySongs(detailSongs, index) },
                                    onToggleFavorite = {
                                        onToggleFavorite(song, !song.isFavorite)
                                    },
                                    trailing = {
                                        SongOverflowMenu(
                                            actions = listOf(
                                                SongAction(
                                                    label = playNextLabel,
                                                    iconRes = R.drawable.ic_sa_play_next,
                                                ) { enqueueNext(song) },
                                                SongAction(
                                                    label = addToQueueLabel,
                                                    iconRes = R.drawable.ic_sa_add_to_queue,
                                                ) { enqueueEnd(song) },
                                                SongAction(
                                                    label = addToPlaylistLabel,
                                                    iconRes = R.drawable.ic_sa_playlist,
                                                ) {
                                                    addToPlaylistSong = song
                                                },
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
                LibraryHeader(
                    totalSongCount = state.totalSongCount,
                    isScanning = state.isScanning,
                    onScanClick = onScan,
                    onOpenSettings = onOpenSettings,
                )
                LibrarySearchField(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    modifier = Modifier.padding(
                        horizontal = Spacing.lg,
                        vertical = Spacing.md,
                    ),
                )
                if (!hasAudioPermission && state.totalSongCount > 0) {
                    PermissionBanner(
                        onAllowAccess = onRequestPermission,
                        modifier = Modifier.padding(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = Spacing.sm,
                        ),
                    )
                }
                if (selectedTab in COLLECTION_TABS) {
                    SaSegmentedControl(
                        options = COLLECTION_TABS.map { tab ->
                            tab to stringResource(tab.labelRes())
                        },
                        selected = selectedTab,
                        onSelect = onTabSelected,
                        columns = COLLECTION_TAB_COLUMNS,
                        modifier = Modifier.padding(
                            horizontal = Spacing.lg,
                            vertical = Spacing.xs,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    tabStateHolder.SaveableStateProvider(selectedTab.name) {
                        when (selectedTab) {
                            LibraryTab.SONGS -> SongsTab(
                                state = state,
                                hasAudioPermission = hasAudioPermission,
                                onRequestPermission = onRequestPermission,
                                onScan = onScan,
                                onAddFolder = onAddFolder,
                                onPlaySongs = onPlaySongs,
                                onToggleFavorite = onToggleFavorite,
                                onAddToPlaylist = { addToPlaylistSong = it },
                                onPlayNext = enqueueNext,
                                onAddToQueue = enqueueEnd,
                                onSortChange = onSongSortChange,
                                onDirectionChange = onSongSortDirectionChange,
                                onFilterChange = onSongFilterChange,
                                modifier = Modifier.fillMaxSize(),
                            )

                            LibraryTab.ALBUMS -> AlbumsTab(
                                state = state,
                                onDetailSelected = onDetailSelected,
                                onLayoutChange = onAlbumLayoutChange,
                                onArtworkSizeChange = onArtworkSizeChange,
                                modifier = Modifier.fillMaxSize(),
                            )

                            LibraryTab.ARTISTS -> ArtistsTab(
                                state = state,
                                onDetailSelected = onDetailSelected,
                                onLayoutChange = onArtistLayoutChange,
                                onArtworkSizeChange = onArtworkSizeChange,
                                modifier = Modifier.fillMaxSize(),
                            )

                            LibraryTab.GENRE -> GenresTab(
                                state = state,
                                onDetailSelected = onDetailSelected,
                                modifier = Modifier.fillMaxSize(),
                            )

                            LibraryTab.PLAYLISTS -> PlaylistsTab(
                                state = state,
                                onOpenDetail = onDetailSelected,
                                onNewPlaylist = { showCreateDialog = true },
                                onImportM3u = onRequestImportPlaylist,
                                modifier = Modifier.fillMaxSize(),
                            )

                            LibraryTab.FOLDERS -> FoldersTab(
                                state = state,
                                onDetailSelected = onDetailSelected,
                                onAddFolder = onAddFolder,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_new),
            initialName = "",
            confirmLabel = stringResource(R.string.playlist_create_action),
            onConfirm = { name ->
                showCreateDialog = false
                onCreatePlaylist(name, null)
            },
            onDismiss = { showCreateDialog = false },
        )
    }
    createForSong?.let { song ->
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_new),
            initialName = "",
            confirmLabel = stringResource(R.string.playlist_create_action),
            onConfirm = { name ->
                createForSong = null
                onCreatePlaylist(name, song.uri)
            },
            onDismiss = { createForSong = null },
        )
    }
    renameTarget?.let { playlist ->
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_rename),
            initialName = playlist.name,
            confirmLabel = stringResource(R.string.playlist_save_action),
            onConfirm = { name ->
                renameTarget = null
                onRenamePlaylist(playlist.id, name)
            },
            onDismiss = { renameTarget = null },
        )
    }
    deleteTarget?.let { playlist ->
        DeletePlaylistDialog(
            playlist = playlist,
            onConfirm = {
                deleteTarget = null
                onDeletePlaylist(playlist.id)
                if ((currentDetail as? LibraryDetail.Playlist)?.id == playlist.id) {
                    onDetailSelected(null)
                }
            },
            onDismiss = { deleteTarget = null },
        )
    }
    addSongsTarget?.let { playlist ->
        val existingUris = playlist.songs.map { it.uri }.toSet()
        AddSongsToPlaylistDialog(
            songs = state.allSongs.filter { it.uri !in existingUris },
            onAdd = { songs ->
                addSongsTarget = null
                onAddSongsToPlaylist(playlist.id, songs)
            },
            onDismiss = { addSongsTarget = null },
        )
    }
    addToPlaylistSong?.let { song ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onSelect = { playlist ->
                addToPlaylistSong = null
                onAddSongToPlaylist(playlist.id, song.uri)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.playlist_added_to, playlist.name),
                    )
                }
            },
            onNewPlaylist = {
                addToPlaylistSong = null
                createForSong = song
            },
            onDismiss = { addToPlaylistSong = null },
        )
    }
}

@Composable
private fun SongsTab(
    state: LibraryUiState,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onAddFolder: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onToggleFavorite: (Song, Boolean) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSortChange: (SongSortField) -> Unit,
    onDirectionChange: (Boolean) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = remember(state.songs) { state.songs.map { it.title } }
    val showIndex = state.songSort == SongSortField.TITLE && !state.songSortDescending
    Column(modifier = modifier) {
        if (state.totalSongCount > 0) {
            SongSortBar(
                sort = state.songSort,
                descending = state.songSortDescending,
                filter = state.songFilter,
                onSortChange = onSortChange,
                onDirectionChange = onDirectionChange,
                onFilterChange = onFilterChange,
            )
        }
        val contentModifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        when {
            state.songs.isNotEmpty() -> {
                val addToPlaylistLabel = stringResource(R.string.playlist_add_to)
                val playNextLabel = stringResource(R.string.action_play_next)
                val addToQueueLabel = stringResource(R.string.action_add_to_queue)
                AlphabetIndexedLazyList(
                    labels = labels,
                    modifier = contentModifier,
                    showIndex = showIndex,
                ) {
                    itemsIndexed(
                        items = state.songs,
                        key = { _, song -> song.uri },
                    ) { index, song ->
                        SongRow(
                            song = song,
                            onClick = { onPlaySongs(state.songs, index) },
                            onToggleFavorite = { onToggleFavorite(song, !song.isFavorite) },
                            trailing = {
                                SongOverflowMenu(
                                    actions = listOf(
                                        SongAction(
                                            label = playNextLabel,
                                            iconRes = R.drawable.ic_sa_play_next,
                                        ) { onPlayNext(song) },
                                        SongAction(
                                            label = addToQueueLabel,
                                            iconRes = R.drawable.ic_sa_add_to_queue,
                                        ) { onAddToQueue(song) },
                                        SongAction(
                                            label = addToPlaylistLabel,
                                            iconRes = R.drawable.ic_sa_playlist,
                                        ) { onAddToPlaylist(song) },
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            state.query.isNotBlank() -> {
                SearchEmptyMessage(query = state.query, modifier = contentModifier)
            }

            state.songFilter == LibraryFilter.FAVORITES && state.totalSongCount > 0 -> {
                NoFavoritesMessage(modifier = contentModifier)
            }

            else -> {
                LibraryEmptyState(
                    hasAudioPermission = hasAudioPermission,
                    isScanning = state.isScanning,
                    onRequestPermission = onRequestPermission,
                    onScan = onScan,
                    onAddFolder = onAddFolder,
                    modifier = contentModifier,
                )
            }
        }
    }
}

@Composable
private fun AlbumsTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    onLayoutChange: (LibraryLayout) -> Unit,
    onArtworkSizeChange: (ArtworkSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unknownAlbum = stringResource(R.string.unknown_album)
    val labels = remember(state.albums, unknownAlbum) {
        state.albums.map { it.title.ifBlank { unknownAlbum } }
    }
    Column(modifier = modifier) {
        if (state.totalSongCount > 0) {
            LibraryLayoutBar(
                layout = state.albumLayout,
                artworkSize = state.artworkSize,
                onLayoutChange = onLayoutChange,
                onArtworkSizeChange = onArtworkSizeChange,
            )
        }
        val contentModifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        when {
            state.albums.isNotEmpty() -> {
                if (state.albumLayout == LibraryLayout.GRID) {
                    val albums = state.albums
                    AlphabetIndexedGrid(
                        labels = labels,
                        columns = GridCells.Adaptive(state.artworkSize.gridMinSize()),
                        modifier = contentModifier,
                    ) {
                        items(
                            count = albums.size,
                            key = { index -> albums[index].key },
                        ) { index ->
                            val album = albums[index]
                            AlbumGridCard(
                                album = album,
                                onClick = {
                                    onDetailSelected(LibraryDetail.Album(album.key, album.title))
                                },
                            )
                        }
                    }
                } else {
                    val albumArtworkSize = state.artworkSize.listArtworkSize()
                    AlphabetIndexedLazyList(
                        labels = labels,
                        modifier = contentModifier,
                    ) {
                        items(
                            items = state.albums,
                            key = { it.key },
                        ) { album ->
                            AlbumRow(
                                album = album,
                                onClick = {
                                    onDetailSelected(LibraryDetail.Album(album.key, album.title))
                                },
                                artworkSize = albumArtworkSize,
                            )
                        }
                    }
                }
            }

            state.query.isNotBlank() -> {
                SearchEmptyMessage(query = state.query, modifier = contentModifier)
            }

            else -> {
                EmptyLibraryMessage(modifier = contentModifier)
            }
        }
    }
}

@Composable
private fun ArtistsTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    onLayoutChange: (LibraryLayout) -> Unit,
    onArtworkSizeChange: (ArtworkSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unknownArtist = stringResource(R.string.unknown_artist)
    val labels = remember(state.artists, unknownArtist) {
        state.artists.map { it.name.ifBlank { unknownArtist } }
    }
    Column(modifier = modifier) {
        if (state.totalSongCount > 0) {
            LibraryLayoutBar(
                layout = state.artistLayout,
                artworkSize = state.artworkSize,
                onLayoutChange = onLayoutChange,
                onArtworkSizeChange = onArtworkSizeChange,
            )
        }
        val contentModifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        when {
            state.artists.isNotEmpty() -> {
                if (state.artistLayout == LibraryLayout.GRID) {
                    val artists = state.artists
                    AlphabetIndexedGrid(
                        labels = labels,
                        columns = GridCells.Adaptive(state.artworkSize.gridMinSize()),
                        modifier = contentModifier,
                    ) {
                        items(
                            count = artists.size,
                            key = { index -> artists[index].key },
                        ) { index ->
                            val artist = artists[index]
                            ArtistGridCard(
                                artist = artist,
                                onClick = {
                                    onDetailSelected(LibraryDetail.Artist(artist.key, artist.name))
                                },
                            )
                        }
                    }
                } else {
                    AlphabetIndexedLazyList(
                        labels = labels,
                        modifier = contentModifier,
                    ) {
                        items(
                            items = state.artists,
                            key = { it.key },
                        ) { artist ->
                            ArtistRow(
                                artist = artist,
                                onClick = {
                                    onDetailSelected(LibraryDetail.Artist(artist.key, artist.name))
                                },
                            )
                        }
                    }
                }
            }

            state.query.isNotBlank() -> {
                SearchEmptyMessage(query = state.query, modifier = contentModifier)
            }

            else -> {
                EmptyLibraryMessage(modifier = contentModifier)
            }
        }
    }
}

@Composable
private fun GenresTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unknownGenre = stringResource(R.string.unknown_genre)
    val labels = remember(state.genres, unknownGenre) {
        state.genres.map { it.name.ifBlank { unknownGenre } }
    }
    when {
        state.genres.isNotEmpty() -> {
            AlphabetIndexedLazyList(
                labels = labels,
                modifier = modifier,
            ) {
                items(
                    items = state.genres,
                    key = { it.key },
                ) { genre ->
                    GenreRow(
                        genre = genre,
                        onClick = {
                            onDetailSelected(LibraryDetail.Genre(genre.key, genre.name))
                        },
                    )
                }
            }
        }

        state.query.isNotBlank() -> {
            SearchEmptyMessage(query = state.query, modifier = modifier)
        }

        else -> {
            EmptyLibraryMessage(modifier = modifier)
        }
    }
}

@Composable
private fun FoldersTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        AddFolderButton(
            onClick = onAddFolder,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        )
        when {
            state.folders.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        horizontal = Spacing.lg,
                        vertical = Spacing.xs,
                    ),
                ) {
                    items(
                        items = state.folders,
                        key = { it.path },
                    ) { folder ->
                        FolderRow(
                            folder = folder,
                            onClick = {
                                onDetailSelected(
                                    LibraryDetail.Folder(folder.path, folder.name),
                                )
                            },
                        )
                    }
                }
            }

            state.query.isNotBlank() -> {
                SearchEmptyMessage(
                    query = state.query,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }

            else -> {
                EmptyLibraryMessage(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

@StringRes
private fun LibraryTab.labelRes(): Int = when (this) {
    LibraryTab.SONGS -> R.string.tab_songs
    LibraryTab.ALBUMS -> R.string.tab_albums
    LibraryTab.ARTISTS -> R.string.tab_artists
    LibraryTab.GENRE -> R.string.tab_genres
    LibraryTab.PLAYLISTS -> R.string.tab_playlists
    LibraryTab.FOLDERS -> R.string.tab_folders
}

@StringRes
private fun AutoPlaylist.titleRes(): Int = when (this) {
    AutoPlaylist.FAVORITES -> R.string.auto_favorites
    AutoPlaylist.RECENTLY_ADDED -> R.string.auto_recently_added
    AutoPlaylist.MOST_PLAYED -> R.string.auto_most_played
    AutoPlaylist.RECENTLY_PLAYED -> R.string.auto_recently_played
}

@StringRes
private fun LibraryFailure.messageRes(): Int = when (this) {
    LibraryFailure.SCAN_FAILED -> R.string.library_scan_failed
    LibraryFailure.FOLDER_ACCESS -> R.string.library_folder_failed
    LibraryFailure.PLAYLIST_IMPORT_FAILED -> R.string.playlist_import_failed
    LibraryFailure.PLAYLIST_EXPORT_FAILED -> R.string.playlist_export_failed
}

private fun sanitizeFileName(name: String): String =
    name.trim()
        .replace(Regex("[^A-Za-z0-9 _-]"), "_")
        .ifBlank { "playlist" }

private const val M3U_MIME_TYPE = "audio/x-mpegurl"

@Preview(name = "Library Light", showBackground = true)
@Preview(name = "Library Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Library Font 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun LibraryScreenPreview() {
    val songs = listOf(
        Song(
            uri = "content://preview/1",
            source = SongSource.MEDIASTORE,
            title = "Morning Wave",
            artist = "SaPlayer Studio",
            album = "Daily Mix",
            folderKey = "Music/Daily Mix",
            displayName = "01 Morning Wave.mp3",
            durationMs = 193_000L,
            trackNumber = 1,
            year = 2026,
            dateAddedMs = 0L,
            sizeBytes = 0L,
            lastModifiedMs = 0L,
        ),
        Song(
            uri = "content://preview/2",
            source = SongSource.MEDIASTORE,
            title = "Night Drive",
            artist = null,
            album = "Daily Mix",
            folderKey = "Music/Daily Mix",
            displayName = "02 Night Drive.flac",
            durationMs = 245_000L,
            trackNumber = 2,
            year = 2026,
            dateAddedMs = 0L,
            sizeBytes = 0L,
            lastModifiedMs = 0L,
        ),
    )
    SaPlayerTheme {
        LibraryScreen(
            state = LibraryUiState(
                songs = songs,
                allSongs = songs,
                albums = LibraryOrganizer.groupAlbums(songs),
                artists = LibraryOrganizer.groupArtists(songs),
                genres = LibraryOrganizer.groupGenres(songs),
                folders = LibraryOrganizer.buildFolderTree(songs),
                favoriteSongs = emptyList(),
                recentlyAddedSongs = PlaylistOrganizer.songsFor(
                    AutoPlaylist.RECENTLY_ADDED,
                    songs,
                ),
                mostPlayedSongs = emptyList(),
                recentlyPlayedSongs = emptyList(),
                totalSongCount = songs.size,
            ),
            playerState = PlayerUiState(
                isConnected = true,
                queue = listOf(
                    QueueItem(
                        mediaId = songs[0].uri,
                        title = songs[0].title,
                        artist = songs[0].artist,
                    ),
                ),
                currentIndex = 0,
                isPlaying = true,
                hasNext = true,
            ),
            hasAudioPermission = true,
            selectedTab = LibraryTab.SONGS,
            detail = null,
            snackbarHostState = remember { SnackbarHostState() },
            onQueryChange = {},
            onTabSelected = {},
            onDetailSelected = {},
            onRequestPermission = {},
            onScan = {},
            onAddFolder = {},
            onTogglePlay = {},
            onOpenPlayer = {},
            onPlaySongs = { _, _ -> },
        )
    }
}
