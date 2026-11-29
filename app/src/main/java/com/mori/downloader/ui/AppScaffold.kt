package com.mori.downloader.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.LockTypePreset
import com.mori.downloader.service.DownloadEvent
import com.mori.downloader.service.FloatingIslandOverlayService
import com.mori.downloader.ui.components.AlisaSplashScreen
import com.mori.downloader.ui.components.DownloadsManagerSheet
import com.mori.downloader.ui.components.DynamicIslandOverlay
import com.mori.downloader.ui.components.FloatingQuickSaveWindow
import com.mori.downloader.ui.components.PersistentPlaybackModal
import com.mori.downloader.ui.components.PrivacyLockOverlay
import com.mori.downloader.ui.components.UserGuideDialog
import com.mori.downloader.ui.screens.gallery.GalleryScreen
import com.mori.downloader.ui.screens.gallery.GalleryViewModel
import com.mori.downloader.ui.screens.history.HistoryScreen
import com.mori.downloader.ui.screens.history.HistoryViewModel
import com.mori.downloader.ui.screens.home.HomeScreen
import com.mori.downloader.ui.screens.home.HomeViewModel
import com.mori.downloader.ui.screens.settings.SettingsScreen
import com.mori.downloader.ui.screens.settings.SettingsViewModel
import com.mori.downloader.ui.screens.tools.ToolsScreen
import com.mori.downloader.ui.screens.tools.ToolsViewModel
import com.mori.downloader.ui.theme.AlisaTheme
import com.mori.downloader.ui.theme.LiveBackgroundCanvas
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object GalleryRoute
@Serializable data object ToolsRoute
@Serializable data object HistoryRoute
@Serializable data object SettingsRoute

private data class NavTab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val match: (androidx.navigation.NavDestination?) -> Boolean,
)

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun MoriAppRoot(
    activity: AppCompatActivity,
    incomingSharedUrl: String? = null,
    onConsumeSharedUrl: () -> Unit = {},
    onEnterPip: () -> Unit = {},
) {
    val app = activity.application as MoriApplication
    val container = app.container
    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = AppSettings()
    )
    val downloadTasks by container.downloadManager.tasks.collectAsStateWithLifecycle()
    val playbackState by container.playerController.uiState.collectAsStateWithLifecycle()
    val pendingScraperUpdate by container.scraperManifestUpdater.pendingUpdate.collectAsStateWithLifecycle()

    val homeVm: HomeViewModel = viewModel()
    val galleryVm: GalleryViewModel = viewModel()
    val toolsVm: ToolsViewModel = viewModel()
    val historyVm: HistoryViewModel = viewModel()
    val settingsVm: SettingsViewModel = viewModel()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var sessionUnlocked by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var manualGuideOpen by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showQuickSaveWindow by remember { mutableStateOf(false) }
    var splashDismissed by rememberSaveable { mutableStateOf(false) }

    val showSplash = settings.splashScreenEnabled && !splashDismissed

    val widthClass = calculateWindowSizeClass(activity).widthSizeClass
    val useRail = widthClass != WindowWidthSizeClass.Compact

    // Sync contrast bars & keep screen awake
    LaunchedEffect(settings.darkMode, settings.keepScreenAwake) {
        val insetsController = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        insetsController.isAppearanceLightStatusBars = !settings.darkMode
        insetsController.isAppearanceLightNavigationBars = !settings.darkMode
        if (settings.keepScreenAwake) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Sync cross-app Dynamic Island overlay service when enabled & permitted
    LaunchedEffect(settings.dynamicIslandOverlayEnabled) {
        if (settings.dynamicIslandOverlayEnabled && Settings.canDrawOverlays(context)) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, FloatingIslandOverlayService::class.java))
            }
        } else {
            runCatching {
                context.stopService(Intent(context, FloatingIslandOverlayService::class.java))
            }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        container.historyRepository.autoClearOldHistory(settings.autoClearHistoryDays)
        if (settings.autoUpdateCheck) {
            container.scraperManifestUpdater.checkForUpdates()
        }
    }

    // Auto-paste from clipboard on resume
    DisposableEffect(lifecycleOwner, settings.autoPaste) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && settings.autoPaste) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                homeVm.onPasteText(clipText, fromAutoLaunch = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(incomingSharedUrl) {
        val shared = incomingSharedUrl?.trim()
        if (!shared.isNullOrBlank()) {
            navController.navigate(HomeRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            homeVm.analyzeUrlDirectly(shared)
            onConsumeSharedUrl()
        }
    }

    LaunchedEffect(Unit) {
        merge(
            homeVm.toasts,
            galleryVm.toasts,
            toolsVm.toasts,
            settingsVm.toasts,
        ).collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        container.downloadManager.events.collect { event ->
            when (event) {
                is DownloadEvent.ToastMessage -> snackbarHostState.showSnackbar(event.text)
                is DownloadEvent.Finished -> {
                    galleryVm.refreshMedia()
                    snackbarHostState.showSnackbar("Tersimpan: ${event.task.fileName}")
                }
                is DownloadEvent.Failed -> snackbarHostState.showSnackbar("Gagal: ${event.reason}")
            }
        }
    }

    val tabs = remember(settings.showGalleryTab, settings.showToolsTab) {
        buildList {
            add(NavTab(HomeRoute, "Beranda", Icons.Default.Home, "nav_home") { it?.hasRoute<HomeRoute>() == true })
            if (settings.showGalleryTab) {
                add(NavTab(GalleryRoute, "Galeri", Icons.Default.PermMedia, "nav_gallery") { it?.hasRoute<GalleryRoute>() == true })
            }
            if (settings.showToolsTab) {
                add(NavTab(ToolsRoute, "Alat", Icons.Default.Build, "nav_tools") { it?.hasRoute<ToolsRoute>() == true })
            }
            add(NavTab(HistoryRoute, "Riwayat", Icons.Default.History, "nav_history") { it?.hasRoute<HistoryRoute>() == true })
            add(NavTab(SettingsRoute, "Setelan", Icons.Default.Settings, "nav_settings") { it?.hasRoute<SettingsRoute>() == true })
        }
    }

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isProtectedDestination = currentDest?.hasRoute<GalleryRoute>() == true ||
        currentDest?.hasRoute<HistoryRoute>() == true ||
        currentDest?.hasRoute<SettingsRoute>() == true
    val needsLockOverlay = settings.privacyLockEnabled &&
        settings.lockType != LockTypePreset.NONE &&
        isProtectedDestination &&
        !sessionUnlocked

    fun launchBiometricPrompt() {
        val biometricMgr = BiometricManager.from(activity)
        val canAuth = biometricMgr.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            sessionUnlocked = true
            scope.launch { snackbarHostState.showSnackbar("Biometrik tidak tersedia di perangkat ini; kunci dibuka") }
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    sessionUnlocked = true
                    pinError = null
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    pinError = errString.toString()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka Kunci Alisa")
            .setSubtitle("Verifikasi identitas untuk mengakses tab terlindungi")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(needsLockOverlay, settings.lockType) {
        if (needsLockOverlay && settings.lockType == LockTypePreset.BIOMETRIC) {
            launchBiometricPrompt()
        }
    }

    AlisaTheme(settings = settings) {
        Box(modifier = Modifier.fillMaxSize()) {
            LiveBackgroundCanvas(settings = settings, modifier = Modifier.fillMaxSize())

            Scaffold(
                containerColor = if (settings.liveBgEnabled) Color.Transparent else MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    Column {
                        if (playbackState.hasMedia && !playbackState.showFullPlayer) {
                            Surface(
                                onClick = { container.playerController.openFullPlayer(0) },
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        Icons.Default.GraphicEq,
                                        contentDescription = "Pemutar mini",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playbackState.currentTitle.ifBlank { "Media Alisa" },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (playbackState.isVideo) "Video (Klik untuk buka)" else "Audio Latar Belakang",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { container.playerController.togglePlayPause() }) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) "Jeda" else "Putar",
                                        )
                                    }
                                    IconButton(onClick = { container.playerController.skipNext() }) {
                                        Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya")
                                    }
                                    IconButton(onClick = { container.playerController.stopAndClear() }) {
                                        Icon(Icons.Default.Close, contentDescription = "Hentikan pemutar")
                                    }
                                }
                            }
                        }

                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            ) {
                                tabs.forEach { tab ->
                                    val selected = tab.match(currentDest)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            tabs.forEach { tab ->
                                val selected = tab.match(currentDest)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    viewModel = homeVm,
                                    onShowToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                    onToggleFloatingQuickSave = { showQuickSaveWindow = !showQuickSaveWindow },
                                )
                            }
                            composable<GalleryRoute> {
                                GalleryScreen(viewModel = galleryVm)
                            }
                            composable<ToolsRoute> {
                                ToolsScreen(
                                    viewModel = toolsVm,
                                    onShowToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                )
                            }
                            composable<HistoryRoute> {
                                HistoryScreen(
                                    viewModel = historyVm,
                                    onReanalyzeUrl = { url ->
                                        navigateToTab(HomeRoute)
                                        homeVm.analyzeUrlDirectly(url)
                                    },
                                )
                            }
                            composable<SettingsRoute> {
                                SettingsScreen(
                                    viewModel = settingsVm,
                                    onOpenGuide = { manualGuideOpen = true },
                                )
                            }
                        }

                        FloatingQuickSaveWindow(
                            visible = showQuickSaveWindow,
                            initialServer = settings.preferredServer,
                            scraperRepository = container.scraperRepository,
                            onEnqueueDownload = { opt, res ->
                                container.downloadManager.enqueue(
                                    option = opt,
                                    title = opt.title.ifBlank { res.title },
                                    platform = res.platform,
                                    sourceUrl = res.sourceUrl,
                                    thumbnail = res.thumbnail,
                                )
                                scope.launch { snackbarHostState.showSnackbar("Unduhan dimulai: ${opt.quality}") }
                            },
                            onClose = { showQuickSaveWindow = false },
                        )

                        if (needsLockOverlay) {
                            PrivacyLockOverlay(
                                lockType = settings.lockType,
                                errorText = pinError,
                                onPinEntered = { entered ->
                                    scope.launch {
                                        val ok = container.settingsRepository.verifyPin(entered)
                                        if (ok) {
                                            sessionUnlocked = true
                                            pinError = null
                                        } else {
                                            pinError = "PIN salah. Silakan coba lagi."
                                        }
                                    }
                                },
                                onBiometricTrigger = { launchBiometricPrompt() },
                                onBackToHome = { navigateToTab(HomeRoute) },
                            )
                        }
                    }
                }
            }

            // Animated Top Dynamic Island Capsule
            DynamicIslandOverlay(
                tasks = downloadTasks,
                playbackState = playbackState,
                hideProgress = settings.hideProgress,
                onCancelTask = { container.downloadManager.cancel(it) },
                onOpenDownloadsManager = { showDownloadsSheet = true },
                onTogglePlayPause = { container.playerController.togglePlayPause() },
                onSkipNext = { container.playerController.skipNext() },
                onOpenFullPlayer = { container.playerController.openFullPlayer(0) },
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Persistent Audio/Video Full Player Modal
            PersistentPlaybackModal(
                controller = container.playerController,
                onEnterPip = {
                    container.playerController.closeFullPlayer()
                    onEnterPip()
                },
                onDismissToBackground = {
                    container.playerController.closeFullPlayer()
                },
            )

            // Downloads Manager Sheet
            if (showDownloadsSheet) {
                DownloadsManagerSheet(
                    tasks = downloadTasks,
                    onDismiss = { showDownloadsSheet = false },
                    onCancelTask = { container.downloadManager.cancel(it) },
                    onRetryTask = { container.downloadManager.retry(it) },
                    onClearCompleted = { container.downloadManager.clearCompleted() },
                )
            }

            // Scraper Update Confirmation Dialog (asks user before updating!)
            pendingScraperUpdate?.let { proposal ->
                AlertDialog(
                    onDismissRequest = { container.scraperManifestUpdater.dismissPendingUpdate() },
                    title = { Text("Pembaruan Scraper Tersedia") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Versi baru v${proposal.manifest.version} tersedia (saat ini v${settings.scraperManifestVersion}). Apakah Anda ingin mengunduh dan menerapkan pembaruan scraper sekarang?",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (proposal.manifest.changelog.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Catatan Perubahan:\n${proposal.manifest.changelog}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                scope.launch {
                                    val applied = container.scraperManifestUpdater.confirmAndApplyPendingUpdate()
                                    if (applied != null) {
                                        snackbarHostState.showSnackbar("Scraper berhasil diperbarui ke v${applied.version}")
                                    }
                                }
                            },
                            modifier = Modifier.testTag("confirm_scraper_update_btn"),
                        ) {
                            Text("Ya, Perbarui Sekarang")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { container.scraperManifestUpdater.dismissPendingUpdate() }) {
                            Text("Nanti Saja")
                        }
                    },
                )
            }

            if (!settings.hasSeenGuide || manualGuideOpen) {
                UserGuideDialog(
                    onDismiss = { dontShow ->
                        manualGuideOpen = false
                        scope.launch {
                            if (dontShow || !settings.hasSeenGuide) {
                                container.settingsRepository.setHasSeenGuide(true)
                            }
                        }
                    }
                )
            }

            AlisaSplashScreen(
                visible = showSplash,
                onFinished = { splashDismissed = true },
            )
        }
    }
}
