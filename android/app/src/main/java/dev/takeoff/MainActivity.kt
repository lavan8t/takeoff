package dev.takeoff

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import dev.takeoff.a11y.AgentRuntimeRegistry
import dev.takeoff.ui.screens.HomeScreen
import dev.takeoff.ui.screens.SettingsScreen
import dev.takeoff.ui.screens.SetupScreen
import dev.takeoff.ui.theme.TakeoffTheme

sealed interface TakeoffRoute {
    data object Home : TakeoffRoute
    data object Setup : TakeoffRoute
    data object Settings : TakeoffRoute
}

class MainActivity : ComponentActivity() {
    private var micGranted by mutableStateOf(false)
    private var pendingVoiceStart = false

    private val takeoffApp: TakeoffApplication
        get() = application as TakeoffApplication

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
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
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refreshMicPermission()

        val prefs = takeoffApp.preferences
        val controller = takeoffApp.agentController

        setContent {
            val themeMode by prefs.themeMode.collectAsState()
            val accentPreset by prefs.accentPreset.collectAsState()
            val usePureBlack by prefs.usePureBlack.collectAsState()
            val apiKey by prefs.apiKey.collectAsState()

            val serviceConnected by AgentRuntimeRegistry.serviceConnected.collectAsState()
            val agentActive by AgentRuntimeRegistry.agentActive.collectAsState()
            val statusText by AgentRuntimeRegistry.statusText.collectAsState()
            val lastError by AgentRuntimeRegistry.lastError.collectAsState()
            val latestSnapshot by AgentRuntimeRegistry.latestSnapshot.collectAsState()
            val actionLogs by AgentRuntimeRegistry.actionLogs.collectAsState()

            val backStack = remember { mutableStateListOf<TakeoffRoute>(TakeoffRoute.Home) }

            TakeoffTheme(
                themeMode = themeMode,
                accentPreset = accentPreset,
                usePureBlack = usePureBlack,
            ) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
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
                                    onOpenSetup = { backStack.add(TakeoffRoute.Setup) },
                                    onOpenSettings = { backStack.add(TakeoffRoute.Settings) },
                                )
                            }
                            TakeoffRoute.Setup -> NavEntry(route) {
                                SetupScreen(
                                    serviceConnected = serviceConnected,
                                    micGranted = micGranted,
                                    hasApiKey = apiKey.isNotBlank(),
                                    onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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
                                    onApiKeyChange = { prefs.setApiKey(it) },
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
        refreshMicPermission()
    }

    private fun refreshMicPermission() {
        micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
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
