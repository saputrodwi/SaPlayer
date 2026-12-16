package com.saplayer.app.ui.library

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.R
import com.saplayer.app.data.scanner.AudioPermissions
import com.saplayer.app.domain.LibraryOrganizer
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import com.saplayer.app.library.LibraryFailure
import com.saplayer.app.library.LibraryUiState
import com.saplayer.app.library.LibraryViewModel
import com.saplayer.app.player.PlayerUiState
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.player.QueueItem
import com.saplayer.app.ui.player.MiniPlayerBar
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    FOLDERS,
}

sealed interface LibraryDetail {
    data class Album(val key: String, val title: String) : LibraryDetail
    data class Artist(val key: String, val name: String) : LibraryDetail
    data class Folder(val path: String, val name: String) : LibraryDetail
}

@Composable
fun LibraryRoute(
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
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

    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.SONGS) }
    var detail by remember { mutableStateOf<LibraryDetail?>(null) }

    if (detail != null) {
        BackHandler { detail = null }
    }

    LibraryScreen(
        state = state,
        playerState = playerState,
        hasAudioPermission = hasAudioPermission,
        selectedTab = selectedTab,
        detail = detail,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::setQuery,
        onTabSelected = { tab ->
            detail = null
            selectedTab = tab
        },
        onDetailSelected = { detail = it },
        onRequestPermission = { permissionLauncher.launch(audioPermission) },
        onScan = viewModel::scanNow,
        onAddFolder = { folderPicker.launch(null) },
        onTogglePlay = playerViewModel::togglePlayPause,
        onOpenPlayer = onOpenPlayer,
        onPlaySongs = playerViewModel::playSongs,
        onOpenSettings = onOpenSettings,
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
    onTabSelected: (LibraryTab) -> Unit,
    onDetailSelected: (LibraryDetail?) -> Unit,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onAddFolder: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val unknownTitle = stringResource(R.string.unknown_title)
    val localFile = stringResource(R.string.local_file)
    val unknownAlbum = stringResource(R.string.unknown_album)
    val unknownArtist = stringResource(R.string.unknown_artist)
    val rootFolder = stringResource(R.string.root_folder)

    val currentDetail = detail
    val detailSongs = remember(state.songs, currentDetail) {
        when (currentDetail) {
            is LibraryDetail.Album -> LibraryOrganizer.songsInAlbum(state.songs, currentDetail.key)
            is LibraryDetail.Artist -> LibraryOrganizer.songsInArtist(state.songs, currentDetail.key)
            is LibraryDetail.Folder -> LibraryOrganizer.songsInFolder(state.songs, currentDetail.path)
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
                    )
                }
                NavigationBar {
                    LibraryTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { onTabSelected(tab) },
                            icon = { LibraryTabIcon(tab) },
                            label = { Text(text = stringResource(tab.labelRes())) },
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
                    is LibraryDetail.Folder -> currentDetail.name.ifBlank { rootFolder }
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
                )
                if (detailSongs.isEmpty()) {
                    EmptyLibraryMessage(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            horizontal = Spacing.lg,
                            vertical = Spacing.xs,
                        ),
                    ) {
                        itemsIndexed(
                            items = detailSongs,
                            key = { _, song -> song.uri },
                        ) { index, song ->
                            SongRow(
                                song = song,
                                onClick = { onPlaySongs(detailSongs, index) },
                            )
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
                    modifier = Modifier.padding(horizontal = Spacing.lg),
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
                when (selectedTab) {
                    LibraryTab.SONGS -> SongsTab(
                        state = state,
                        hasAudioPermission = hasAudioPermission,
                        onRequestPermission = onRequestPermission,
                        onScan = onScan,
                        onAddFolder = onAddFolder,
                        onPlaySongs = onPlaySongs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    LibraryTab.ALBUMS -> AlbumsTab(
                        state = state,
                        onDetailSelected = onDetailSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    LibraryTab.ARTISTS -> ArtistsTab(
                        state = state,
                        onDetailSelected = onDetailSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    LibraryTab.FOLDERS -> FoldersTab(
                        state = state,
                        onDetailSelected = onDetailSelected,
                        onAddFolder = onAddFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryTabIcon(tab: LibraryTab) {
    when (tab) {
        LibraryTab.SONGS -> Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
        )

        LibraryTab.ALBUMS -> Icon(
            painter = painterResource(R.drawable.ic_album),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
        )

        LibraryTab.ARTISTS -> Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
        )

        LibraryTab.FOLDERS -> Icon(
            painter = painterResource(R.drawable.ic_folder),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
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
    modifier: Modifier = Modifier,
) {
    when {
        state.songs.isNotEmpty() -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(
                    horizontal = Spacing.lg,
                    vertical = Spacing.xs,
                ),
            ) {
                itemsIndexed(
                    items = state.songs,
                    key = { _, song -> song.uri },
                ) { index, song ->
                    SongRow(
                        song = song,
                        onClick = { onPlaySongs(state.songs, index) },
                    )
                }
            }
        }

        state.query.isNotBlank() -> {
            SearchEmptyMessage(query = state.query, modifier = modifier)
        }

        else -> {
            LibraryEmptyState(
                hasAudioPermission = hasAudioPermission,
                isScanning = state.isScanning,
                onRequestPermission = onRequestPermission,
                onScan = onScan,
                onAddFolder = onAddFolder,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun AlbumsTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.albums.isNotEmpty() -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(
                    horizontal = Spacing.lg,
                    vertical = Spacing.xs,
                ),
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
private fun ArtistsTab(
    state: LibraryUiState,
    onDetailSelected: (LibraryDetail?) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.artists.isNotEmpty() -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(
                    horizontal = Spacing.lg,
                    vertical = Spacing.xs,
                ),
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
    LibraryTab.FOLDERS -> R.string.tab_folders
}

@StringRes
private fun LibraryFailure.messageRes(): Int = when (this) {
    LibraryFailure.SCAN_FAILED -> R.string.library_scan_failed
    LibraryFailure.FOLDER_ACCESS -> R.string.library_folder_failed
}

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
                albums = LibraryOrganizer.groupAlbums(songs),
                artists = LibraryOrganizer.groupArtists(songs),
                folders = LibraryOrganizer.buildFolderTree(songs),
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
