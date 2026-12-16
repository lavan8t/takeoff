package dev.takeoff

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import dev.takeoff.a11y.AgentRuntimeRegistry
import dev.takeoff.a11y.InstalledAppsHelper
import dev.takeoff.brain.TakeoffHttpClients
import dev.takeoff.service.TakeoffAgentService
import dev.takeoff.ui.animation.TakeoffPageTransitions
import dev.takeoff.ui.screens.HistoryScreen
import dev.takeoff.ui.screens.HomeScreen
import dev.takeoff.ui.screens.SettingsScreen
import dev.takeoff.ui.screens.SetupScreen
import dev.takeoff.ui.theme.TakeoffMotion
import dev.takeoff.ui.theme.TakeoffTheme

sealed interface TakeoffRoute {
    data object Home : TakeoffRoute
    data object History : TakeoffRoute
    data object Setup : TakeoffRoute
    data object Settings : TakeoffRoute
}

class MainActivity : ComponentActivity() {
    private var micGranted by mutableStateOf(false)
    private var notificationsGranted by mutableStateOf(true)
    private var pendingVoiceStart = false
    private var micPromptAttempted = false
    private var notificationPromptAttempted = false

    private val takeoffApp: TakeoffApplication
        get() = application as TakeoffApplication

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
        micPromptAttempted = true
        if (granted && pendingVoiceStart) {
            pendingVoiceStart = false
            requestNotificationPermissionIfNeeded()
            takeoffApp.agentController.startVoiceSession()
        } else {
            pendingVoiceStart = false
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
        notificationPromptAttempted = true
    }

    private val projectionPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            TakeoffAgentService.startProjection(this, result.resultCode, data)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refreshPermissions()

        if (savedInstanceState == null && !AgentRuntimeRegistry.agentActive.value) {
            AgentRuntimeRegistry.startNewChatSession()
        }

        val prefs = takeoffApp.preferences
        val controller = takeoffApp.agentController

        setContent {
            val themeMode by prefs.themeMode.collectAsState()
            val accentPreset by prefs.accentPreset.collectAsState()
            val usePureBlack by prefs.usePureBlack.collectAsState()
            val apiKey by prefs.apiKey.collectAsState()
            val preferredLiveModel by prefs.preferredLiveModel.collectAsState()
            val preferredDecisionsModel by prefs.preferredDecisionsModel.collectAsState()
            val screenStreamEnabled by prefs.screenStreamEnabled.collectAsState()
            val pixelDiffGateEnabled by prefs.pixelDiffGateEnabled.collectAsState()
            val projectionActive by takeoffApp.fastScreenCapturer.projectionActive.collectAsState()
            val discoveredModels by controller.modelRegistry.discovered.collectAsState()
            val uiScope = rememberCoroutineScope()

            LaunchedEffect(apiKey) {
                if (apiKey.isNotBlank()) {
                    TakeoffHttpClients.warmUpAsync()
                    controller.modelRegistry.refreshIfNeeded(force = false)
                }
            }

            val serviceConnected by AgentRuntimeRegistry.serviceConnected.collectAsState()
            val agentActive by AgentRuntimeRegistry.agentActive.collectAsState()
            val statusText by AgentRuntimeRegistry.statusText.collectAsState()
            val lastError by AgentRuntimeRegistry.lastError.collectAsState()
            val latestSnapshot by AgentRuntimeRegistry.latestSnapshot.collectAsState()
            val actionLogs by AgentRuntimeRegistry.actionLogs.collectAsState()
            val savedSessions by AgentRuntimeRegistry.savedSessions.collectAsState()

            val backStack = remember { mutableStateListOf<TakeoffRoute>(TakeoffRoute.Home) }

            TakeoffTheme(
                themeMode = themeMode,
                accentPreset = accentPreset,
                usePureBlack = usePureBlack,
            ) {
                val reducedMotion = TakeoffMotion.rememberReducedMotion()
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    transitionSpec = {
                        if (reducedMotion) {
                            TakeoffPageTransitions.fade<Scene<TakeoffRoute>>().invoke(this)
                        } else {
                            TakeoffPageTransitions.push<Scene<TakeoffRoute>>().invoke(this)
                        }
                    },
                    popTransitionSpec = {
                        if (reducedMotion) {
                            TakeoffPageTransitions.fade<Scene<TakeoffRoute>>().invoke(this)
                        } else {
                            TakeoffPageTransitions.pushPop<Scene<TakeoffRoute>>().invoke(this)
                        }
                    },
                    predictivePopTransitionSpec = { _ ->
                        if (reducedMotion) {
                            TakeoffPageTransitions.fade<Scene<TakeoffRoute>>().invoke(this)
                        } else {
                            TakeoffPageTransitions.predictivePop<Scene<TakeoffRoute>>().invoke(this)
                        }
                    },
                    entryProvider = { route ->
                        when (route) {
                            TakeoffRoute.Home -> NavEntry(route) {
                                HomeScreen(
                                    serviceConnected = serviceConnected,
                                    agentActive = agentActive,
                                    hasApiKey = apiKey.isNotBlank(),
                                    statusText = statusText,
                                    lastError = lastError,
                                    latestSnapshot = latestSnapshot,
                                    actionLogs = actionLogs,
                                    onToggleAgent = { toggleAgentLoop(agentActive) },
                                    onSendCommand = { command -> controller.sendTextCommand(command) },
                                    onNewChat = {
                                        if (agentActive) {
                                            controller.stopSession(reason = "Started new chat")
                                        }
                                        AgentRuntimeRegistry.startNewChatSession()
                                    },
                                    onOpenHistory = { backStack.add(TakeoffRoute.History) },
                                    onOpenSetup = { backStack.add(TakeoffRoute.Setup) },
                                    onOpenSettings = { backStack.add(TakeoffRoute.Settings) },
                                )
                            }
                            TakeoffRoute.History -> NavEntry(route) {
                                HistoryScreen(
                                    sessions = savedSessions,
                                    onSelectSession = { session ->
                                        if (agentActive) {
                                            controller.stopSession(reason = "Switched chat session")
                                        }
                                        AgentRuntimeRegistry.loadSession(session)
                                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                    },
                                    onDeleteSession = { sessionId ->
                                        AgentRuntimeRegistry.deleteHistorySession(sessionId)
                                    },
                                    onClearAll = {
                                        AgentRuntimeRegistry.clearAllHistory()
                                    },
                                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                )
                            }
                            TakeoffRoute.Setup -> NavEntry(route) {
                                SetupScreen(
                                    serviceConnected = serviceConnected,
                                    micGranted = micGranted,
                                    notificationsGranted = notificationsGranted,
                                    hasApiKey = apiKey.isNotBlank(),
                                    fastCaptureActive = projectionActive,
                                    onRequestFastCapture = { toggleFastScreenCapture(projectionActive) },
                                    onRequestMic = { requestMicPermissionFromSetup() },
                                    onRequestNotifications = { requestNotificationsFromSetup() },
                                    onOpenSettings = { backStack.add(TakeoffRoute.Settings) },
                                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                )
                            }
                            TakeoffRoute.Settings -> NavEntry(route) {
                                SettingsScreen(
                                    themeMode = themeMode,
                                    onThemeModeChange = { prefs.setThemeMode(it) },
                                    accentPreset = accentPreset,
                                    onAccentPresetChange = { prefs.setAccentPreset(it) },
                                    usePureBlack = usePureBlack,
                                    onPureBlackChange = { prefs.setUsePureBlack(it) },
                                    apiKey = apiKey,
                                    onApiKeyChange = {
                                        prefs.setApiKey(it)
                                        if (it.isNotBlank()) {
                                            TakeoffHttpClients.warmUpAsync()
                                        }
                                    },
                                    preferredLiveModel = preferredLiveModel,
                                    onPreferredLiveModelChange = { prefs.setPreferredLiveModel(it) },
                                    preferredDecisionsModel = preferredDecisionsModel,
                                    onPreferredDecisionsModelChange = { prefs.setPreferredDecisionsModel(it) },
                                    screenStreamEnabled = screenStreamEnabled,
                                    onScreenStreamEnabledChange = { prefs.setScreenStreamEnabled(it) },
                                    pixelDiffGateEnabled = pixelDiffGateEnabled,
                                    onPixelDiffGateEnabledChange = { prefs.setPixelDiffGateEnabled(it) },
                                    fastCaptureActive = projectionActive,
                                    onToggleFastCapture = { toggleFastScreenCapture(projectionActive) },
                                    discoveredModels = discoveredModels,
                                    onRefreshModels = {
                                        uiScope.launch {
                                            controller.modelRegistry.refreshIfNeeded(force = true)
                                        }
                                    },
                                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        notificationsGranted = InstalledAppsHelper.hasNotificationPermission(this)
    }

    private fun requestMicPermissionFromSetup() {
        if (micGranted) {
            InstalledAppsHelper.openAppDetailsSettings(this)
            return
        }
        val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO,
        )
        if (micPromptAttempted && !canShowRationale) {
            InstalledAppsHelper.openAppDetailsSettings(this)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestNotificationsFromSetup() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationsGranted) {
            InstalledAppsHelper.openAppNotificationSettings(this)
            return
        }
        val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        if (notificationPromptAttempted && !canShowRationale) {
            InstalledAppsHelper.openAppNotificationSettings(this)
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun toggleFastScreenCapture(currentlyActive: Boolean) {
        if (currentlyActive) {
            TakeoffAgentService.stopProjection(this)
            return
        }
        requestNotificationPermissionIfNeeded()
        val mgr = getSystemService(MediaProjectionManager::class.java) ?: return
        projectionPermissionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun toggleAgentLoop(currentlyActive: Boolean) {
        val controller = takeoffApp.agentController
        if (currentlyActive) {
            controller.stopSession(reason = "Stopped by user")
            return
        }

        if (!micGranted) {
            pendingVoiceStart = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        requestNotificationPermissionIfNeeded()
        controller.startVoiceSession()
    }
}
