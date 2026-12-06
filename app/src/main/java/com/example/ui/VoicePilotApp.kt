package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

const val ROUTE_COCKPIT = "cockpit"
const val ROUTE_COMMANDS = "commands"
const val ROUTE_SETTINGS = "settings"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicePilotApp(
    viewModel: VoicePilotViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val feed by viewModel.feed.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val isBgRunning by viewModel.isBackgroundServiceRunning.collectAsStateWithLifecycle()
    val interactiveNodeCount by viewModel.interactiveNodeCount.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
                viewModel.loadInstalledApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemState()
        if (granted) {
            viewModel.onMicOrbTapped {}
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Ovozli buyruqlar uchun mikrofon ruxsati kerak.")
            }
        }
    }

    val bgPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshSystemState()
        val micOk = results[Manifest.permission.RECORD_AUDIO] ?: permissions.hasMicPermission
        if (micOk) {
            viewModel.toggleBackgroundService(true) {}
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Fon xizmati uchun mikrofon ruxsati zarur.")
            }
        }
    }

    val requestMic: () -> Unit = {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val requestBgPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        bgPermissionsLauncher.launch(perms)
    }

    val openAccessibilitySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Maxsus imkoniyatlar oynasini ochib bo‘lmadi.")
            }
        }
    }

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = ROUTE_COCKPIT,
                labelRes = R.string.nav_cockpit,
                selectedIcon = Icons.Rounded.Mic,
                unselectedIcon = Icons.Outlined.Mic,
                testTag = "nav_cockpit_tab"
            ),
            NavDestinationItem(
                route = ROUTE_COMMANDS,
                labelRes = R.string.nav_commands,
                selectedIcon = Icons.Rounded.ListAlt,
                unselectedIcon = Icons.Outlined.ListAlt,
                testTag = "nav_commands_tab"
            ),
            NavDestinationItem(
                route = ROUTE_SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings_tab"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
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
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_COCKPIT,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(ROUTE_COCKPIT) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                CockpitScreen(
                                    speechState = speechState,
                                    aiState = aiState,
                                    settings = settings,
                                    permissions = permissions,
                                    feed = feed,
                                    onMicClick = { viewModel.onMicOrbTapped(requestMic) },
                                    onRequestMicPermission = requestMic,
                                    onOpenAccessibilitySettings = openAccessibilitySettings,
                                    onSubmitQuery = { viewModel.submitVoiceOrTextQuery(it) },
                                    onModeChange = { viewModel.setAssistantMode(it) },
                                    onToggleTts = { viewModel.setTtsEnabled(it) },
                                    onToggleNumbersOverlay = { viewModel.setShowNumbersOverlay(it) }
                                )
                            }
                        }

                        composable(ROUTE_COMMANDS) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                CommandsScreen(
                                    installedApps = installedApps,
                                    onRefreshApps = { viewModel.loadInstalledApps(forceRefresh = true) },
                                    onLaunchApp = { app ->
                                        viewModel.launchInstalledApp(app)
                                        navigateToTab(ROUTE_COCKPIT)
                                    },
                                    onRunCommand = { phrase ->
                                        viewModel.submitVoiceOrTextQuery(phrase)
                                        navigateToTab(ROUTE_COCKPIT)
                                    }
                                )
                            }
                        }

                        composable(ROUTE_SETTINGS) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                SettingsScreen(
                                    settings = settings,
                                    permissions = permissions,
                                    isBackgroundServiceRunning = isBgRunning,
                                    interactiveNodeCount = interactiveNodeCount,
                                    onRequestMicPermission = requestMic,
                                    onOpenAccessibilitySettings = openAccessibilitySettings,
                                    onSelectLanguage = { viewModel.setSpeechLanguage(it) },
                                    onToggleTts = { viewModel.setTtsEnabled(it) },
                                    onToggleAutoAiRouting = { viewModel.setAutoAiRouting(it) },
                                    onToggleContinuousListening = { viewModel.setContinuousListening(it) },
                                    onToggleNumbersOverlay = { viewModel.setShowNumbersOverlay(it) },
                                    onToggleBackgroundService = { enable ->
                                        viewModel.toggleBackgroundService(enable, requestBgPermissions)
                                    },
                                    onClearHistory = {
                                        viewModel.clearHistory()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Tarix tozalandi.")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
