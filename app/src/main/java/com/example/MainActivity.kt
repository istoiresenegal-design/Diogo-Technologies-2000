package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.local.SmsSyncDatabase
import com.example.data.model.UiState
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.SyncSettingsSnapshot
import com.example.data.preferences.ThemeMode
import com.example.data.remote.FirestoreRepository
import com.example.notifications.AdminNotificationHelper
import com.example.sms.DefaultSmsSupport
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AdminMessagesScreen
import com.example.ui.screens.AdminOverviewScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DeviceDashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.LocalSmsScreen
import com.example.ui.screens.MediaHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.SmsSyncTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PreferencesViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private object Routes {
    const val HOME = "home"
    const val LOCAL_SMS = "local_sms"
    const val DEVICES = "devices"
    const val ADMIN_OVERVIEW = "admin_overview"
    const val ADMIN_MESSAGES = "admin_messages"
    const val MEDIA = "media"
    const val SETTINGS = "settings"
}

private data class NavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var openAdminMessagesSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(AdminNotificationHelper.EXTRA_OPEN_ADMIN_MESSAGES, false) == true) {
            openAdminMessagesSignal++
            intent.removeExtra(AdminNotificationHelper.EXTRA_OPEN_ADMIN_MESSAGES)
        }
        enableEdgeToEdge()
        setContent {
            val prefsViewModel: PreferencesViewModel = viewModel()
            val settings by prefsViewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val strings = remember(settings.language) { stringsFor(settings.language) }

            CompositionLocalProvider(LocalAppStrings provides strings) {
                SmsSyncTheme(
                    darkTheme = darkTheme,
                    isRtl = settings.language.isRtl
                ) {
                    SmsSyncRoot(
                        settings = settings,
                        openAdminMessagesSignal = openAdminMessagesSignal,
                        onLanguageChange = prefsViewModel::setLanguage,
                        onThemeModeChange = prefsViewModel::setThemeMode
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AdminNotificationHelper.EXTRA_OPEN_ADMIN_MESSAGES, false)) {
            openAdminMessagesSignal++
            intent.removeExtra(AdminNotificationHelper.EXTRA_OPEN_ADMIN_MESSAGES)
        }
    }
}

@Composable
private fun SmsSyncRoot(
    settings: SyncSettingsSnapshot,
    openAdminMessagesSignal: Int,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf<com.google.firebase.auth.FirebaseUser?>(null) }
    var hasPromptedPermissions by rememberSaveable { mutableStateOf(false) }
    var firstFrameReady by remember { mutableStateOf(false) }
    var waitingForInitialPermission by remember { mutableStateOf(false) }
    var permissionCheckTick by remember { mutableIntStateOf(0) }

    val launchPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        waitingForInitialPermission = false
        permissionCheckTick++
    }

    LaunchedEffect(Unit) {
        // Let the initial frame commit before launching permission dialog or lazy FirebaseAuth IPC
        withFrameNanos { }

        if (!hasPromptedPermissions && !DefaultSmsSupport.hasSmsPermissions(context)) {
            hasPromptedPermissions = true
            waitingForInitialPermission = true
            launchPermissionLauncher.launch(DefaultSmsSupport.requiredRuntimePermissions())
        }

        val auth = Firebase.auth
        currentUser = auth.currentUser
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        firstFrameReady = true
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(firstFrameReady, waitingForInitialPermission, currentUser) {
        if (!firstFrameReady || waitingForInitialPermission || currentUser != null) return@LaunchedEffect
        val auth = Firebase.auth
        if (auth.currentUser == null) {
            delay(600L)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            currentLanguage = settings.language,
            credentialManager = credentialManager,
            onLanguageChange = onLanguageChange,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedShell(
                currentUserId = uid,
                currentUserEmail = user.email.orEmpty(),
                settings = settings,
                permissionCheckTick = permissionCheckTick,
                openAdminMessagesSignal = openAdminMessagesSignal,
                onLanguageChange = onLanguageChange,
                onThemeModeChange = onThemeModeChange,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    currentUserEmail: String,
    settings: SyncSettingsSnapshot,
    permissionCheckTick: Int,
    openAdminMessagesSignal: Int,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = FirestoreRepository(db)
                val prefs = AppPreferences(app.applicationContext)
                val dao = SmsSyncDatabase.getInstance(app.applicationContext).localSmsDao()
                MainViewModel(
                    appContext = app.applicationContext,
                    repository = repo,
                    preferences = prefs,
                    smsDao = dao,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val isAdmin by mainViewModel.isAdmin.collectAsStateWithLifecycle()
    mainViewModel.userProfile.collectAsStateWithLifecycle()
    val deviceId by mainViewModel.deviceId.collectAsStateWithLifecycle()
    val myDevicesState by mainViewModel.myDevices.collectAsStateWithLifecycle()
    val adminDevicesState by mainViewModel.adminDevices.collectAsStateWithLifecycle()
    val adminMessagesState by mainViewModel.adminMessages.collectAsStateWithLifecycle()
    val localMessages by mainViewModel.localMessages.collectAsStateWithLifecycle()
    val pendingCount by mainViewModel.pendingCount.collectAsStateWithLifecycle()
    val syncedLocalCount by mainViewModel.syncedLocalCount.collectAsStateWithLifecycle()
    val failedLocalCount by mainViewModel.failedLocalCount.collectAsStateWithLifecycle()
    val actionMessage by mainViewModel.actionMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        val localized = when (msg) {
            "SYNC_TRIGGERED" -> strings.syncTriggered
            "REVOKED" -> strings.revokedBannerTitle
            else -> msg
        }
        snackbarHostState.showSnackbar(localized)
        mainViewModel.clearActionMessage()
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val currentDevice = (myDevicesState as? UiState.Success)?.data
        ?.firstOrNull { it.deviceId == deviceId || it.deviceId == settings.deviceId }

    val navItems = remember(isAdmin, strings) {
        if (isAdmin) {
            listOf(
                NavItem(
                    route = Routes.ADMIN_OVERVIEW,
                    label = strings.navAdmin,
                    selectedIcon = Icons.Filled.AdminPanelSettings,
                    unselectedIcon = Icons.Outlined.AdminPanelSettings,
                    testTag = "nav_admin"
                ),
                NavItem(
                    route = Routes.ADMIN_MESSAGES,
                    label = strings.navAdminMessages,
                    selectedIcon = Icons.Filled.Forum,
                    unselectedIcon = Icons.Outlined.Forum,
                    testTag = "nav_admin_messages"
                ),
                NavItem(
                    route = Routes.DEVICES,
                    label = strings.navDevices,
                    selectedIcon = Icons.Filled.Devices,
                    unselectedIcon = Icons.Outlined.Devices,
                    testTag = "nav_devices"
                ),
                NavItem(
                    route = Routes.HOME,
                    label = strings.navHome,
                    selectedIcon = Icons.Filled.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    testTag = "nav_home"
                ),
                NavItem(
                    route = Routes.SETTINGS,
                    label = strings.navSettings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                )
            )
        } else {
            listOf(
                NavItem(
                    route = Routes.HOME,
                    label = strings.navHome,
                    selectedIcon = Icons.Filled.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    testTag = "nav_home"
                ),
                NavItem(
                    route = Routes.LOCAL_SMS,
                    label = strings.navSms,
                    selectedIcon = Icons.Filled.Sms,
                    unselectedIcon = Icons.Outlined.Sms,
                    testTag = "nav_local_sms"
                ),
                NavItem(
                    route = Routes.MEDIA,
                    label = strings.navMedia,
                    selectedIcon = Icons.Filled.PermMedia,
                    unselectedIcon = Icons.Outlined.PermMedia,
                    testTag = "nav_media"
                ),
                NavItem(
                    route = Routes.SETTINGS,
                    label = strings.navSettings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                )
            )
        }
    }

    val startDestination = if (isAdmin) Routes.ADMIN_OVERVIEW else Routes.HOME

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    var lastHandledNotifSignal by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openAdminMessagesSignal, isAdmin) {
        if (isAdmin && openAdminMessagesSignal > lastHandledNotifSignal) {
            withFrameNanos { }
            lastHandledNotifSignal = openAdminMessagesSignal
            navigateTab(Routes.ADMIN_MESSAGES)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    navigationIcon = {
                        if (isAdmin && currentRoute == Routes.MEDIA) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = strings.close
                                )
                            }
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = strings.appName,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (currentRoute == Routes.MEDIA) strings.mediaScreenTitle else strings.appName,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        if (isAdmin && currentRoute != Routes.MEDIA) {
                            IconButton(
                                onClick = { navigateTab(Routes.MEDIA) },
                                modifier = Modifier.testTag("top_bar_media_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PermMedia,
                                    contentDescription = strings.openMediaHub
                                )
                            }
                        }
                        StatusPill(
                            label = if (isAdmin) strings.roleAdmin else strings.roleDeviceUser,
                            dotColor = if (isAdmin) statusColors.online else MaterialTheme.colorScheme.primary,
                            containerColor = if (isAdmin) statusColors.onlineContainer else MaterialTheme.colorScheme.primaryContainer,
                            textColor = if (isAdmin) statusColors.online else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            navItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = startDestination
                            ) {
                                composable(Routes.HOME) {
                                    DeviceDashboardScreen(
                                        deviceName = settings.deviceName,
                                        syncEnabled = settings.syncEnabled,
                                        currentDevice = currentDevice,
                                        totalLocal = localMessages.size,
                                        syncedCount = syncedLocalCount,
                                        pendingCount = pendingCount,
                                        failedCount = failedLocalCount,
                                        permissionCheckTick = permissionCheckTick,
                                        onToggleSync = mainViewModel::setSyncEnabled,
                                        onSyncNow = mainViewModel::triggerManualSync,
                                        onOpenLocalSms = { navigateTab(Routes.LOCAL_SMS) }
                                    )
                                }
                                composable(Routes.LOCAL_SMS) {
                                    LocalSmsScreen(
                                        messages = localMessages,
                                        onSyncSingle = mainViewModel::queueSingleMessageForSync,
                                        onDeleteLocal = mainViewModel::deleteLocalMessage
                                    )
                                }
                                composable(Routes.DEVICES) {
                                    if (isAdmin) {
                                        DevicesScreen(
                                            devicesState = adminDevicesState,
                                            currentDeviceId = deviceId.ifBlank { settings.deviceId },
                                            isAdminView = true,
                                            onRenameCurrentDevice = mainViewModel::renameCurrentDevice,
                                            onRemoveOwnDevice = mainViewModel::removeMyDevice,
                                            onAdminSetRevoked = mainViewModel::adminSetDeviceRevoked
                                        )
                                    } else {
                                        EmptyStateView(
                                            title = strings.adminAccessOnly,
                                            body = ""
                                        )
                                    }
                                }
                                composable(Routes.ADMIN_OVERVIEW) {
                                    if (isAdmin) {
                                        AdminOverviewScreen(
                                            devicesState = adminDevicesState,
                                            messagesState = adminMessagesState,
                                            onOpenAllMessages = { navigateTab(Routes.ADMIN_MESSAGES) },
                                            onOpenDevices = { navigateTab(Routes.DEVICES) }
                                        )
                                    } else {
                                        EmptyStateView(
                                            title = strings.adminAccessOnly,
                                            body = ""
                                        )
                                    }
                                }
                                composable(Routes.ADMIN_MESSAGES) {
                                    if (isAdmin) {
                                        AdminMessagesScreen(
                                            messagesState = adminMessagesState,
                                            devicesState = adminDevicesState,
                                            onMarkRead = mainViewModel::adminMarkMessageRead,
                                            onDeleteMessage = mainViewModel::adminDeleteMessage
                                        )
                                    } else {
                                        EmptyStateView(
                                            title = strings.adminAccessOnly,
                                            body = ""
                                        )
                                    }
                                }
                                composable(Routes.MEDIA) {
                                    MediaHubScreen()
                                }
                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        userEmail = currentUserEmail,
                                        isAdmin = isAdmin,
                                        deviceId = deviceId.ifBlank { settings.deviceId },
                                        language = settings.language,
                                        themeMode = settings.themeMode,
                                        syncEnabled = settings.syncEnabled,
                                        onLanguageChange = onLanguageChange,
                                        onThemeModeChange = onThemeModeChange,
                                        onDisableSync = { mainViewModel.setSyncEnabled(false) },
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
