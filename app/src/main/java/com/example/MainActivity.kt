package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutFromBridge
import com.example.bridge.TvActionExecutor
import com.example.data.BridgeSettingsRepository
import com.example.data.CloudBridgeRepository
import com.example.ui.BridgeViewModel
import com.example.ui.CloudStreamState
import com.example.ui.screens.AlexaSetupScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.aliveTvCount
import com.example.ui.screens.computeAlexaConnectionInfo
import com.example.ui.screens.rememberNowMillis
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TclVoiceBridgeTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.example.ui.tv.tvFocusHighlight
import androidx.compose.foundation.shape.RoundedCornerShape

private enum class BridgeTab(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CONTROL(
        routeId = "control",
        labelRes = R.string.nav_control,
        selectedIcon = Icons.Rounded.Tv,
        unselectedIcon = Icons.Outlined.Tv
    ),
    ALEXA_SETUP(
        routeId = "alexa_setup",
        labelRes = R.string.nav_alexa,
        selectedIcon = Icons.Rounded.Hub,
        unselectedIcon = Icons.Outlined.Hub
    ),
    HISTORY(
        routeId = "history",
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            TclVoiceBridgeTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedBridgeApp(user = user)
        }
    }
}

private fun hasPostNotificationsPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun openOverlayPermissionSettings(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val overlayIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(overlayIntent)
    } catch (_: Exception) {
        // Fallback for Google TV devices that route special app access through App Details
        val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(fallbackIntent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        context.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun AuthenticatedBridgeApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BridgeViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val projectId = FirebaseApp.getInstance().options.projectId.orEmpty()
                val deviceLabel = listOfNotNull(
                    Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                    Build.MODEL?.takeIf { it.isNotBlank() }
                ).joinToString(" ").ifBlank { "TCL Google TV" }

                BridgeViewModel(
                    appContext = app.applicationContext,
                    cloudRepository = CloudBridgeRepository(db = db),
                    settingsRepository = BridgeSettingsRepository(app.applicationContext),
                    actionExecutor = TvActionExecutor(app.applicationContext),
                    currentUserId = user.uid,
                    userEmail = user.email.orEmpty(),
                    deviceName = deviceLabel,
                    firebaseProjectId = projectId,
                    firestoreDatabaseId = databaseId
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudCommandsState by viewModel.cloudCommandsState.collectAsStateWithLifecycle()
    val cloudDevicesState by viewModel.cloudDevicesState.collectAsStateWithLifecycle()
    val nowMillis by rememberNowMillis()
    // Si aún no cargan los dispositivos, no alarmar: se asume conectado.
    val isTvAlive = (cloudDevicesState as? CloudStreamState.Success)
        ?.data?.aliveTvCount(nowMillis)?.let { it > 0 } ?: true

    var hasNotifPermission by remember { mutableStateOf(hasPostNotificationsPermission(context)) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || hasPostNotificationsPermission(context)
        if (granted) {
            viewModel.notifyMessage("Permiso de notificaciones concedido")
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotifPermission = hasPostNotificationsPermission(context)
        viewModel.refreshPermissionsAndNetwork()
    }

    var selectedTab by rememberSaveable { mutableStateOf(BridgeTab.CONTROL) }
    val snackbarHostState = remember { SnackbarHostState() }

    val totalLogCount = remember(cloudCommandsState, uiState.localLogs) {
        val cloudCount = (cloudCommandsState as? CloudStreamState.Success)?.data?.size ?: 0
        cloudCount + uiState.localLogs.size
    }
    val cloudError = (cloudCommandsState as? CloudStreamState.Error)?.message
    val alexaConnection = remember(
        cloudCommandsState,
        uiState.localLogs,
        uiState.cloudListenerEnabled,
        cloudError
    ) {
        computeAlexaConnectionInfo(
            cloudCommandsState = cloudCommandsState,
            localLogs = uiState.localLogs,
            cloudListenerEnabled = uiState.cloudListenerEnabled,
            cloudError = cloudError
        )
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    if (selectedTab != BridgeTab.CONTROL) {
        BackHandler {
            selectedTab = BridgeTab.CONTROL
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        val isWideLayout = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            bottomBar = {
                if (!isWideLayout) {
                    NavigationBar(
                        containerColor = MidnightSurface,
                        tonalElevation = 0.dp
                    ) {
                        BridgeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                modifier = Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).testTag("nav_tab_${tab.routeId}"),
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        logCount = totalLogCount
                                    )
                                },
                                label = { Text(text = stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AlexaCyan,
                                    selectedTextColor = AlexaCyan,
                                    indicatorColor = AlexaCyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                    // Margen seguro de TV (overscan): evita que el menú y los bordes
                    // de foco queden cortados en los bordes del televisor.
                    .then(
                        if (uiState.isAndroidTv) {
                            Modifier.padding(horizontal = 32.dp, vertical = 16.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (isWideLayout) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MidnightSurface
                    ) {
                        BridgeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                modifier = Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).testTag("nav_rail_${tab.routeId}"),
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        logCount = totalLogCount
                                    )
                                },
                                label = { Text(text = stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AlexaCyan,
                                    selectedTextColor = AlexaCyan,
                                    indicatorColor = AlexaCyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 880.dp)

                    when (selectedTab) {
                        BridgeTab.CONTROL -> ControlScreen(
                            uiState = uiState,
                            cloudDevicesState = cloudDevicesState,
                            alexaConnection = alexaConnection,
                            cloudError = cloudError,
                            hasNotificationPermission = hasNotifPermission,
                            isWideLayout = isWideLayout,
                            onToggleCloudListener = viewModel::toggleCloudListener,
                            onSelectDeviceRole = viewModel::setDeviceRole,
                            onRequestOverlayPermission = { openOverlayPermissionSettings(context) },
                            onRequestAccessibilityService = { openAccessibilitySettings(context) },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRefreshNetwork = viewModel::refreshNetworkAndApps,
                            onVoiceInputChanged = viewModel::updateVoiceInput,
                            onSendCloudPhrase = { phrase -> viewModel.sendCloudCommand(customPhrase = phrase) },
                            onTriggerAction = viewModel::triggerAction,
                            onNavigateToAlexaSetup = { selectedTab = BridgeTab.ALEXA_SETUP },
                            modifier = contentModifier,
                            onOpenTvApp = viewModel::openTvApp,
                            onTogglePinnedApp = viewModel::togglePinnedApp
                        )

                        BridgeTab.ALEXA_SETUP -> AlexaSetupScreen(
                            uiState = uiState,
                            alexaConnection = alexaConnection,
                            onToggleLocalServer = viewModel::toggleLocalServer,
                            onRegenerateToken = viewModel::regenerateToken,
                            onSavePort = viewModel::savePort,
                            onAutoStartChanged = viewModel::setAutoStart,
                            onAllowQueryTokenChanged = viewModel::setAllowQueryToken,
                            onSignOut = {
                                signOutFromBridge(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    beforeSignOut = { viewModel.prepareForSignOut() }
                                )
                            },
                            onCopied = viewModel::notifyMessage,
                            modifier = contentModifier
                        )

                        BridgeTab.HISTORY -> HistoryScreen(
                            cloudCommandsState = cloudCommandsState,
                            localLogs = uiState.localLogs,
                            onClearAllLogs = viewModel::clearAllHistory,
                            onRunSampleTest = {
                                selectedTab = BridgeTab.CONTROL
                                viewModel.sendCloudCommand(customPhrase = "Abre YouTube")
                            },
                            modifier = contentModifier,
                            isTvAlive = isTvAlive
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: BridgeTab,
    selected: Boolean,
    logCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    val label = stringResource(tab.labelRes)
    if (tab == BridgeTab.HISTORY && logCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = AlexaCyan,
                    contentColor = ObsidianBackground
                ) {
                    Text(text = if (logCount > 99) "99+" else logCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
