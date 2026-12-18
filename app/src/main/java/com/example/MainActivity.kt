package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.chess.EngineCoordinator
import com.example.chess.PieceColor
import com.example.data.ChessRepository
import com.example.data.LichessPuzzleRepository
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.OpeningsScreen
import com.example.ui.screens.PlayScreen
import com.example.ui.screens.PuzzlesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.StauntonTheme
import com.example.ui.viewmodel.AppSessionViewModel
import com.example.ui.viewmodel.PlayMode
import com.example.ui.viewmodel.PlayViewModel
import com.example.ui.viewmodel.PuzzleViewModel
import com.example.ui.viewmodel.TimeControl
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_PLAY = "play"
const val ROUTE_PUZZLES = "puzzles"
const val ROUTE_OPENINGS = "openings"
const val ROUTE_ARCHIVE = "archive"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ANALYSIS = "analysis/{gameId}"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_TABS = listOf(
    NavTab(ROUTE_PLAY, R.string.nav_play, Icons.Rounded.GridOn, Icons.Outlined.GridOn),
    NavTab(ROUTE_PUZZLES, R.string.nav_puzzles, Icons.Rounded.Extension, Icons.Outlined.Extension),
    NavTab(ROUTE_OPENINGS, R.string.nav_openings, Icons.Rounded.AutoStories, Icons.Outlined.AutoStories),
    NavTab(ROUTE_ARCHIVE, R.string.nav_archive, Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StauntonRoot()
        }
    }
}

@Composable
private fun StauntonRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        StauntonTheme(appearance = AppAppearance.DARK) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            AuthenticatedStauntonApp(
                currentUserId = user.uid,
                initialDisplayName = user.displayName ?: "Player",
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedStauntonApp(
    currentUserId: String,
    initialDisplayName: String,
    onSignedOut: () -> Unit
) {
    val sessionVm: AppSessionViewModel = viewModel(
        key = "session_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = ChessRepository(db)
                val coordinator = EngineCoordinator(app.applicationContext)
                AppSessionViewModel(app.applicationContext, repo, coordinator, currentUserId, initialDisplayName)
            }
        }
    )

    val playVm: PlayViewModel = viewModel(
        key = "play_$currentUserId",
        factory = viewModelFactory {
            initializer {
                PlayViewModel(sessionVm.engineCoordinator)
            }
        }
    )

    val puzzleVm: PuzzleViewModel = viewModel(
        key = "puzzles_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                PuzzleViewModel(LichessPuzzleRepository(app.applicationContext), currentUserId)
            }
        }
    )

    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: ROUTE_PLAY
    val showTopLevelNav = currentRoute in TOP_TABS.map { it.route }

    LaunchedEffect(sessionVm) {
        sessionVm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    StauntonTheme(appearance = profile.appearanceEnum()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp || (maxWidth > maxHeight && maxHeight < 500.dp)
            val compactRail = maxHeight < 440.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showTopLevelNav && !useRail) {
                        val navItemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                                TOP_TABS.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        colors = navItemColors,
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showTopLevelNav && useRail) {
                        val railItemColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier.widthIn(min = if (compactRail) 68.dp else 80.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = if (compactRail) {
                                    Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                                } else {
                                    Arrangement.spacedBy(8.dp, Alignment.Top)
                                },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                TOP_TABS.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        colors = railItemColors,
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_rail_${tab.route}")
                                    )
                                }
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_PLAY,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_PLAY) {
                                PlayScreen(
                                    sessionVm = sessionVm,
                                    playVm = playVm,
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenAnalysis = { gameId -> navController.navigate("analysis/$gameId") }
                                )
                            }
                            composable(ROUTE_PUZZLES) {
                                PuzzlesScreen(
                                    sessionVm = sessionVm,
                                    puzzleVm = puzzleVm,
                                    onAnalyzeFen = { fen ->
                                        playVm.loadFromFen(fen, profile.displayName)
                                        navigateToTab(ROUTE_PLAY)
                                    }
                                )
                            }
                            composable(ROUTE_OPENINGS) {
                                OpeningsScreen(
                                    sessionVm = sessionVm,
                                    onPlayFromLine = { line, ply ->
                                        playVm.startNewGame(
                                            mode = PlayMode.VS_ENGINE,
                                            humanSide = line.side,
                                            timeControl = TimeControl.UNLIMITED,
                                            playerName = profile.displayName,
                                            presetMovesSan = line.movesSan.take(ply.coerceAtLeast(1)),
                                            eventName = "${line.eco} Practice"
                                        )
                                        navigateToTab(ROUTE_PLAY)
                                    },
                                    onAnalyzeFromLine = { line, ply ->
                                        playVm.startNewGame(
                                            mode = PlayMode.ANALYSIS,
                                            humanSide = PieceColor.WHITE,
                                            timeControl = TimeControl.UNLIMITED,
                                            playerName = profile.displayName,
                                            presetMovesSan = line.movesSan.take(ply.coerceAtLeast(1)),
                                            eventName = "${line.eco} Study"
                                        )
                                        navigateToTab(ROUTE_PLAY)
                                    }
                                )
                            }
                            composable(ROUTE_ARCHIVE) {
                                ArchiveScreen(
                                    sessionVm = sessionVm,
                                    onOpenAnalysis = { gameId -> navController.navigate("analysis/$gameId") },
                                    onLoadOnBoard = { game ->
                                        playVm.loadSavedGame(game, profile.displayName)
                                        navigateToTab(ROUTE_PLAY)
                                    }
                                )
                            }
                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    sessionVm = sessionVm,
                                    onBack = { navController.popBackStack() },
                                    onSignedOut = onSignedOut
                                )
                            }
                            composable(
                                route = ROUTE_ANALYSIS,
                                arguments = listOf(navArgument("gameId") { type = NavType.StringType })
                            ) { entry ->
                                val gameId = entry.arguments?.getString("gameId").orEmpty()
                                AnalysisScreen(
                                    gameId = gameId,
                                    sessionVm = sessionVm,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
