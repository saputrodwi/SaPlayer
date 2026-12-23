package com.saplayer.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.library.LibraryViewModel
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.ui.audio.AudioEffectsRoute
import com.saplayer.app.ui.audio.AudioEffectsViewModel
import com.saplayer.app.ui.library.LibraryDetail
import com.saplayer.app.ui.library.LibraryRoute
import com.saplayer.app.ui.library.LibraryTab
import com.saplayer.app.ui.player.LyricsRoute
import com.saplayer.app.ui.player.PlayerRoute
import com.saplayer.app.ui.settings.SettingsRoute
import com.saplayer.app.ui.settings.SettingsViewModel
import com.saplayer.app.ui.theme.SaPlayerTheme
import kotlinx.coroutines.delay

private object SaPlayerRoutes {
    const val LIBRARY = "library"
    const val PLAYER = "player"
    const val QUEUE = "queue"
    const val LYRICS = "lyrics"
    const val SETTINGS = "settings"
    const val AUDIO_EFFECTS = "audio_effects"

    const val ALBUM = "detail/album/{key}?title={title}"
    const val ARTIST = "detail/artist/{key}?name={name}"
    const val GENRE = "detail/genre/{key}?name={name}"
    const val FOLDER = "detail/folder/{path}?name={name}"
    const val PLAYLIST = "detail/playlist/{playlistId}"
    const val AUTO = "detail/auto/{type}"

    fun detail(detail: LibraryDetail): String = when (detail) {
        is LibraryDetail.Album -> album(detail.key, detail.title)
        is LibraryDetail.Artist -> artist(detail.key, detail.name)
        is LibraryDetail.Genre -> genre(detail.key, detail.name)
        is LibraryDetail.Folder -> folder(detail.path, detail.name)
        is LibraryDetail.Playlist -> "detail/playlist/${detail.id}"
        is LibraryDetail.Auto -> "detail/auto/${detail.type.name}"
    }

    fun album(key: String, title: String): String =
        "detail/album/${Uri.encode(key)}${query("title", title)}"

    fun artist(key: String, name: String): String =
        "detail/artist/${Uri.encode(key)}${query("name", name)}"

    fun genre(key: String, name: String): String =
        "detail/genre/${Uri.encode(key)}${query("name", name)}"

    fun folder(path: String, name: String): String =
        "detail/folder/${Uri.encode(path)}${query("name", name)}"

    private fun query(name: String, value: String): String =
        if (value.isBlank()) "" else "?$name=${Uri.encode(value)}"
}

/**
 * Root of the SaPlayer UI. Applies the persisted theme live and hosts every screen as its own
 * navigation destination so back navigation and saveable screen state survive recreation.
 */
@Composable
fun SaPlayerApp(
    openPlayerRequest: Int = 0,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    SaPlayerTheme(
        themeMode = settings.mode,
        theme = settings.theme,
        gradientIntensity = settings.gradientIntensity,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            SaPlayerRoot(
                settingsViewModel = settingsViewModel,
                openPlayerRequest = openPlayerRequest,
            )
        }
        DebugCrashDialog()
    }
}

@Composable
private fun SaPlayerRoot(
    settingsViewModel: SettingsViewModel,
    openPlayerRequest: Int,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val rootViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.SONGS) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(INITIAL_CONNECT_DELAY_MS)
        playerViewModel.connect()
    }

    NavHost(
        navController = navController,
        startDestination = SaPlayerRoutes.LIBRARY,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable(SaPlayerRoutes.LIBRARY) {
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = null,
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.ALBUM,
            arguments = listOf(
                navArgument("key") { type = NavType.StringType },
                navArgument("title") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = LibraryDetail.Album(
                    key = entry.arguments?.getString("key").orEmpty(),
                    title = entry.arguments?.getString("title").orEmpty(),
                ),
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.ARTIST,
            arguments = listOf(
                navArgument("key") { type = NavType.StringType },
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = LibraryDetail.Artist(
                    key = entry.arguments?.getString("key").orEmpty(),
                    name = entry.arguments?.getString("name").orEmpty(),
                ),
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.GENRE,
            arguments = listOf(
                navArgument("key") { type = NavType.StringType },
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = LibraryDetail.Genre(
                    key = entry.arguments?.getString("key").orEmpty(),
                    name = entry.arguments?.getString("name").orEmpty(),
                ),
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.FOLDER,
            arguments = listOf(
                navArgument("path") { type = NavType.StringType },
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = LibraryDetail.Folder(
                    path = entry.arguments?.getString("path").orEmpty(),
                    name = entry.arguments?.getString("name").orEmpty(),
                ),
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.PLAYLIST,
            arguments = listOf(
                navArgument("playlistId") { type = NavType.LongType },
            ),
        ) { entry ->
            LibraryDestination(
                navController = navController,
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                detail = LibraryDetail.Playlist(
                    id = entry.arguments?.getLong("playlistId") ?: 0L,
                ),
                selectedTab = selectedTab,
                onSelectedTabChange = { selectedTab = it },
            )
        }
        composable(
            route = SaPlayerRoutes.AUTO,
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
            ),
        ) { entry ->
            val typeName = entry.arguments?.getString("type")
            val autoType = AutoPlaylist.entries.firstOrNull { it.name == typeName }
            if (autoType != null) {
                LibraryDestination(
                    navController = navController,
                    libraryViewModel = libraryViewModel,
                    playerViewModel = playerViewModel,
                    detail = LibraryDetail.Auto(autoType),
                    selectedTab = selectedTab,
                    onSelectedTabChange = { selectedTab = it },
                )
            } else {
                LaunchedEffect(Unit) {
                    navController.popBackStack()
                }
            }
        }
        composable(SaPlayerRoutes.PLAYER) {
            PlayerRoute(
                modifier = Modifier.fillMaxSize(),
                viewModel = playerViewModel,
                onBack = { navController.popBackStack() },
                onOpenSettings = {
                    navController.navigate(SaPlayerRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onOpenAudioEffects = {
                    navController.navigate(SaPlayerRoutes.AUDIO_EFFECTS) {
                        launchSingleTop = true
                    }
                },
                onOpenLyrics = {
                    navController.navigate(SaPlayerRoutes.LYRICS) {
                        launchSingleTop = true
                    }
                },
                onOpenQueue = {
                    navController.navigate(SaPlayerRoutes.QUEUE) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(SaPlayerRoutes.QUEUE) {
            PlayerRoute(
                modifier = Modifier.fillMaxSize(),
                viewModel = playerViewModel,
                showQueue = true,
                onBack = { navController.popBackStack() },
                onOpenSettings = {
                    navController.navigate(SaPlayerRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onOpenAudioEffects = {
                    navController.navigate(SaPlayerRoutes.AUDIO_EFFECTS) {
                        launchSingleTop = true
                    }
                },
                onOpenLyrics = {
                    navController.navigate(SaPlayerRoutes.LYRICS) {
                        launchSingleTop = true
                    }
                },
                onOpenQueue = { navController.popBackStack() },
            )
        }
        composable(SaPlayerRoutes.LYRICS) {
            LyricsRoute(
                modifier = Modifier.fillMaxSize(),
                viewModel = playerViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(SaPlayerRoutes.SETTINGS) {
            SettingsRoute(
                modifier = Modifier.fillMaxSize(),
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(SaPlayerRoutes.AUDIO_EFFECTS) {
            val audioEffectsViewModel = hiltViewModel<AudioEffectsViewModel>(
                viewModelStoreOwner = rootViewModelStoreOwner,
            )
            AudioEffectsRoute(
                modifier = Modifier.fillMaxSize(),
                viewModel = audioEffectsViewModel,
                onBack = { navController.popBackStack() },
            )
        }
    }

    LaunchedEffect(openPlayerRequest) {
        if (openPlayerRequest > 0 &&
            navController.currentDestination?.route != SaPlayerRoutes.PLAYER
        ) {
            navController.navigate(SaPlayerRoutes.PLAYER) {
                popUpTo(SaPlayerRoutes.LIBRARY) { inclusive = false }
                launchSingleTop = true
            }
        }
    }
}

@Composable
private fun LibraryDestination(
    navController: NavController,
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    detail: LibraryDetail?,
    selectedTab: LibraryTab,
    onSelectedTabChange: (LibraryTab) -> Unit,
) {
    LibraryRoute(
        modifier = Modifier.fillMaxSize(),
        viewModel = libraryViewModel,
        playerViewModel = playerViewModel,
        detail = detail,
        selectedTab = selectedTab,
        onTabSelected = { tab ->
            onSelectedTabChange(tab)
            if (detail != null) {
                navController.popBackStack()
            }
        },
        onDetailSelected = { target ->
            if (target == null) {
                if (detail != null) navController.popBackStack()
            } else {
                navController.navigate(SaPlayerRoutes.detail(target)) {
                    launchSingleTop = true
                }
            }
        },
        onOpenPlayer = {
            navController.navigate(SaPlayerRoutes.PLAYER) {
                launchSingleTop = true
            }
        },
        onOpenSettings = {
            navController.navigate(SaPlayerRoutes.SETTINGS) {
                launchSingleTop = true
            }
        },
    )
}

private const val INITIAL_CONNECT_DELAY_MS = 150L
