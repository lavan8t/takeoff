package dev.talon

import android.Manifest
import android.content.pm.PackageManager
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
import dev.talon.a11y.AgentRuntimeRegistry
import dev.talon.audio.VoicePipeline
import dev.talon.brain.GeminiLiveClient
import dev.talon.shared.protocol.AgentAction
import dev.talon.shared.protocol.ScrollDirection
import dev.talon.ui.screens.HomeScreen
import dev.talon.ui.screens.SettingsScreen
import dev.talon.ui.screens.SetupScreen
import dev.talon.ui.theme.AccentPreset
import dev.talon.ui.theme.TalonTheme
import dev.talon.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject

sealed interface TalonRoute {
    data object Home : TalonRoute
    data object Setup : TalonRoute
    data object Settings : TalonRoute
}

class MainActivity : ComponentActivity() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var micGranted by mutableStateOf(false)
    private var apiKey by mutableStateOf("")

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
    }

    private val liveClient by lazy { GeminiLiveClient({ apiKey }) }
    private val voicePipeline by lazy {
        VoicePipeline(appScope) { pcmBase64 ->
            liveClient.sendPcmAudioChunk(pcmBase64)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
            var accentPreset by remember { mutableStateOf(AccentPreset.DYNAMIC) }
            var usePureBlack by remember { mutableStateOf(false) }

            val serviceConnected by AgentRuntimeRegistry.serviceConnected.collectAsState()
            val agentActive by AgentRuntimeRegistry.agentActive.collectAsState()
            val latestSnapshot by AgentRuntimeRegistry.latestSnapshot.collectAsState()
            val actionLogs by AgentRuntimeRegistry.actionLogs.collectAsState()

            val backStack = remember { mutableStateListOf<TalonRoute>(TalonRoute.Home) }

            TalonTheme(
                themeMode = themeMode,
                accentPreset = accentPreset,
                usePureBlack = usePureBlack,
            ) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryProvider = { route ->
                        when (route) {
                            TalonRoute.Home -> NavEntry(route) {
                                HomeScreen(
                                    serviceConnected = serviceConnected,
                                    agentActive = agentActive,
                                    latestSnapshot = latestSnapshot,
                                    actionLogs = actionLogs,
                                    onToggleAgent = { toggleAgentLoop(agentActive) },
                                    onOpenSetup = { backStack.add(TalonRoute.Setup) },
                                    onOpenSettings = { backStack.add(TalonRoute.Settings) },
                                )
                            }
                            TalonRoute.Setup -> NavEntry(route) {
                                SetupScreen(
                                    serviceConnected = serviceConnected,
                                    micGranted = micGranted,
                                    onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                )
                            }
                            TalonRoute.Settings -> NavEntry(route) {
                                SettingsScreen(
                                    themeMode = themeMode,
                                    onThemeModeChange = { themeMode = it },
                                    accentPreset = accentPreset,
                                    onAccentPresetChange = { accentPreset = it },
                                    usePureBlack = usePureBlack,
                                    onPureBlackChange = { usePureBlack = it },
                                    apiKey = apiKey,
                                    onApiKeyChange = { apiKey = it },
                                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    private fun toggleAgentLoop(currentlyActive: Boolean) {
        if (currentlyActive) {
            voicePipeline.stopCapture()
            liveClient.disconnect()
            AgentRuntimeRegistry.setAgentActive(false)
            AgentRuntimeRegistry.appendLog("Agent stopped by user", "User", isLocal = true)
            return
        }

        if (!micGranted) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        AgentRuntimeRegistry.setAgentActive(true)
        AgentRuntimeRegistry.appendLog("Voice session started", "LiveAPI", isLocal = false)
        liveClient.connect { name, argsJson ->
            val args = JSONObject(argsJson)
            val service = AgentRuntimeRegistry.activeService ?: return@connect
            when (name) {
                "tap" -> service.executeAction(AgentAction.Tap(args.optInt("ref")))
                "set_text" -> service.executeAction(AgentAction.SetText(args.optInt("ref"), args.optString("text")))
                "scroll" -> service.executeAction(AgentAction.Scroll(ScrollDirection.DOWN))
                "done" -> service.executeAction(AgentAction.Done(args.optString("summary", "Completed")))
            }
        }
        voicePipeline.startCapture()
    }

    override fun onDestroy() {
        voicePipeline.stopCapture()
        liveClient.disconnect()
        appScope.cancel()
        super.onDestroy()
    }
}
