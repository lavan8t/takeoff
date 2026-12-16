package dev.takeoff.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dev.takeoff.a11y.AgentRuntimeRegistry
import dev.takeoff.a11y.ChatRole
import dev.takeoff.a11y.InstalledAppsHelper
import dev.takeoff.audio.VoicePipeline
import dev.takeoff.brain.DecisionsClient
import dev.takeoff.brain.GeminiLiveCallbacks
import dev.takeoff.brain.GeminiLiveClient
import dev.takeoff.brain.LiveSessionState
import dev.takeoff.brain.ModelRegistry
import dev.takeoff.data.TakeoffPreferences
import dev.takeoff.service.TakeoffAgentService
import dev.takeoff.shared.agent.StuckLoopDetector
import dev.takeoff.shared.agent.UndoStack
import dev.takeoff.shared.apps.AppMatcher
import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ScrollDirection
import dev.takeoff.shared.protocol.TrustBoundary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

class TakeoffAgentController(
    private val appContext: Context,
    val preferences: TakeoffPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stuckDetector = StuckLoopDetector(threshold = 3)
    private val undoStack = UndoStack()
    private val recentActions = mutableListOf<String>()
    private var delayedStopJob: Job? = null
    private var latestUserGoal: String = ""
    private var pendingConfirmationForPkg: String? = null
    private var userConfirmedAfterPrompt: Boolean = false
    private var lastScrollReachedEnd: Boolean = false
    private var doneVerifyRetries: Int = 0

    val modelRegistry = ModelRegistry(
        apiKeyProvider = { preferences.currentApiKey() },
    )

    private val liveClient = GeminiLiveClient(
        apiKeyProvider = { preferences.currentApiKey() },
        modelCandidatesProvider = { modelRegistry.resolveLiveCandidates(preferences.preferredLiveModel.value) },
    )
    private val decisionsClient = DecisionsClient(
        apiKeyProvider = { preferences.currentApiKey() },
        modelCandidatesProvider = { modelRegistry.resolveDecisionCandidates(preferences.preferredDecisionsModel.value) },
    )

    val liveState: StateFlow<LiveSessionState> = liveClient.state

    private val voicePipeline = VoicePipeline(
        scope = scope,
        onPcmChunkBase64 = { pcmBase64 ->
            liveClient.sendPcmAudioChunk(pcmBase64)
        },
        onError = { err ->
            AgentRuntimeRegistry.appendLog(err, "Audio", isLocal = true)
            stopSession(errorMessage = err)
        },
    )

    init {
        AgentRuntimeRegistry.stopHandler = {
            scope.launch {
                stopSession(reason = "Stopped by user")
            }
        }
    }

    fun startVoiceSession() {
        startSession(withVoice = true, initialTextPrompt = null)
    }

    fun sendTextCommand(prompt: String) {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) return

        if (pendingConfirmationForPkg != null && isAffirmativeConfirmation(cleaned)) {
            userConfirmedAfterPrompt = true
        } else if (!isAffirmativeConfirmation(cleaned)) {
            latestUserGoal = cleaned
            pendingConfirmationForPkg = null
            userConfirmedAfterPrompt = false
            lastScrollReachedEnd = false
            doneVerifyRetries = 0
        }

        if (liveClient.state.value == LiveSessionState.ACTIVE) {
            AgentRuntimeRegistry.setError(null)
            AgentRuntimeRegistry.setStatusText("Thinking")
            AgentRuntimeRegistry.appendLog(cleaned, "Text", isLocal = false, role = ChatRole.USER)
            liveClient.sendTextPrompt(buildPromptWithScreenContext(cleaned))
            return
        }
        startSession(withVoice = false, initialTextPrompt = cleaned)
    }

    private fun buildPromptWithScreenContext(cleaned: String): String {
        val snap = AgentRuntimeRegistry.latestSnapshot.value
        if (snap != null && snap.packageName.isNotEmpty() && snap.packageName != appContext.packageName) {
            return "$cleaned\n\n${snap.toUntrustedPromptBlock(limit = 35)}"
        }
        return cleaned
    }

    private fun isAffirmativeConfirmation(text: String): Boolean {
        val tokens = text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()
        return tokens.any { it in CONFIRM_KEYWORDS }
    }

    private fun startSession(withVoice: Boolean, initialTextPrompt: String?) {
        delayedStopJob?.cancel()
        delayedStopJob = null

        val key = preferences.currentApiKey()
        if (key.isEmpty()) {
            val msg = "Set your Gemini API key in Settings first."
            AgentRuntimeRegistry.setError(msg)
            AgentRuntimeRegistry.appendLog(msg, "Config", isLocal = true)
            return
        }

        if (!AgentRuntimeRegistry.serviceConnected.value || AgentRuntimeRegistry.activeService == null) {
            val msg = "Enable Takeoff Accessibility Service in Setup first."
            AgentRuntimeRegistry.setError(msg)
            AgentRuntimeRegistry.appendLog(msg, "Accessibility", isLocal = true)
            return
        }

        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (withVoice && !hasMic) {
            val msg = "Microphone permission required for voice mode."
            AgentRuntimeRegistry.setError(msg)
            AgentRuntimeRegistry.appendLog(msg, "Permission", isLocal = true)
            return
        }

        stuckDetector.reset()
        undoStack.clear()
        recentActions.clear()
        pendingConfirmationForPkg = null
        userConfirmedAfterPrompt = false
        lastScrollReachedEnd = false
        doneVerifyRetries = 0
        if (!initialTextPrompt.isNullOrBlank()) {
            latestUserGoal = initialTextPrompt
        }
        AgentRuntimeRegistry.setError(null)
        AgentRuntimeRegistry.setAgentActive(true)
        AgentRuntimeRegistry.setStatusText("Connecting")
        AgentRuntimeRegistry.appendLog(
            if (withVoice) "Connecting Live voice session" else "Connecting Live command session",
            "LiveAPI",
            isLocal = false,
            role = ChatRole.SYSTEM,
        )

        if (withVoice && hasMic) {
            TakeoffAgentService.start(appContext)
        }

        val installedAppNames = InstalledAppsHelper.queryLaunchableApps(appContext)
            .map { it.label }
            .distinct()

        scope.launch {
            withTimeoutOrNull(1800L) {
                modelRegistry.refreshIfNeeded(force = false)
            }
            if (!AgentRuntimeRegistry.agentActive.value) return@launch

            liveClient.connect(
                callbacks = object : GeminiLiveCallbacks {
                    override fun onSetupComplete() {
                        scope.launch {
                            val activeModelLabel = liveClient.activeModelId.removePrefix("models/")
                            AgentRuntimeRegistry.setStatusText(if (withVoice) "Listening" else "Thinking")
                            AgentRuntimeRegistry.appendLog(
                                "Live ready ($activeModelLabel)",
                                "LiveAPI",
                                isLocal = false,
                                role = ChatRole.SYSTEM,
                            )
                            if (withVoice) {
                                voicePipeline.startCapture()
                            } else {
                                voicePipeline.startPlaybackIfNeeded()
                            }
                            if (preferences.screenStreamEnabled.value) {
                                AgentRuntimeRegistry.activeService?.startScreenStream(
                                    intervalMs = 220L,
                                    pixelDiffGate = preferences.pixelDiffGateEnabled.value,
                                ) { frameB64 ->
                                    liveClient.sendVideoFrameBase64(frameB64)
                                }
                            }
                            if (!initialTextPrompt.isNullOrBlank()) {
                                AgentRuntimeRegistry.appendLog(initialTextPrompt, "Text", isLocal = false, role = ChatRole.USER)
                                liveClient.sendTextPrompt(buildPromptWithScreenContext(initialTextPrompt))
                            }
                        }
                    }

                    override fun onToolCall(id: String, name: String, argsJson: String) {
                        AgentRuntimeRegistry.finalizeTranscript()
                        scope.launch {
                            handleToolCall(id, name, argsJson)
                        }
                    }

                    override fun onAudioOutput(base64Pcm24k: String) {
                        AgentRuntimeRegistry.setStatusText("Speaking")
                        voicePipeline.enqueuePlaybackPcm(base64Pcm24k)
                    }

                    override fun onInterrupted() {
                        voicePipeline.clearPlaybackBuffer()
                        AgentRuntimeRegistry.finalizeTranscript()
                        AgentRuntimeRegistry.setStatusText(if (withVoice) "Listening" else "Thinking")
                    }

                    override fun onUserTranscript(text: String, finished: Boolean) {
                        AgentRuntimeRegistry.upsertStreamingTranscript(
                            role = ChatRole.USER,
                            chunk = text,
                            source = "Voice",
                            finished = finished,
                        )
                        val fullTurn = AgentRuntimeRegistry.liveUserTranscript.value.trim()
                        if (fullTurn.isNotEmpty()) {
                            if (pendingConfirmationForPkg != null && isAffirmativeConfirmation(fullTurn)) {
                                userConfirmedAfterPrompt = true
                            } else if (finished && !isAffirmativeConfirmation(fullTurn)) {
                                latestUserGoal = fullTurn
                                lastScrollReachedEnd = false
                                doneVerifyRetries = 0
                            }
                        }
                    }

                    override fun onModelTranscript(text: String, finished: Boolean) {
                        AgentRuntimeRegistry.upsertStreamingTranscript(
                            role = ChatRole.MODEL,
                            chunk = text,
                            source = "LiveAPI",
                            finished = finished,
                        )
                    }

                    override fun onTurnComplete() {
                        AgentRuntimeRegistry.finalizeTranscript()
                        if (AgentRuntimeRegistry.agentActive.value) {
                            AgentRuntimeRegistry.setStatusText(if (withVoice) "Listening" else "Ready")
                        }
                    }

                    override fun onError(message: String) {
                        scope.launch {
                            AgentRuntimeRegistry.appendLog(
                                "Live error: $message",
                                "LiveAPI",
                                isLocal = false,
                                role = ChatRole.SYSTEM,
                            )
                            stopSession(errorMessage = message)
                        }
                    }

                    override fun onClosed(code: Int, reason: String) {
                        scope.launch {
                            if (AgentRuntimeRegistry.agentActive.value) {
                                stopSession(reason = if (reason.isNotBlank()) "Session closed: $reason" else "Session closed")
                            }
                        }
                    }
                },
                installedAppNames = installedAppNames,
            )
        }
    }

    private suspend fun handleToolCall(callId: String, name: String, argsJson: String) {
        val service = AgentRuntimeRegistry.activeService
        if (service == null) {
            val out = JSONObject()
                .put("ok", false)
                .put("message", "Accessibility service disconnected")
            liveClient.sendToolResponse(callId, name, out)
            stopSession(errorMessage = "Accessibility service disconnected")
            return
        }

        val args = runCatching { JSONObject(argsJson) }.getOrElse { JSONObject() }
        AgentRuntimeRegistry.setStatusText("Action: $name")

        if (name == "list_installed_apps") {
            val filter = args.optString("filter", "").trim()
            val allApps = InstalledAppsHelper.queryLaunchableApps(appContext)
            val matched = AppMatcher.filter(filter, allApps, limit = 80)
            val appsJson = JSONArray().apply {
                for (app in matched) {
                    put(
                        JSONObject()
                            .put("label", app.label)
                            .put("package_name", app.packageName),
                    )
                }
            }
            AgentRuntimeRegistry.appendLog(
                if (filter.isEmpty()) "Listed ${matched.size} installed apps" else "Filtered apps for '$filter' (${matched.size})",
                "Apps",
                isLocal = true,
            )
            val output = JSONObject()
                .put("ok", true)
                .put("count", matched.size)
                .put("total_installed", allApps.size)
                .put("apps", appsJson)
            liveClient.sendToolResponse(callId, name, output)
            return
        }

        if (name == "plan_with_decisions") {
            val goal = args.optString("goal", "").trim().ifEmpty { latestUserGoal }
            val snapshot = service.readTreeForAgent()
            val screenshotB64 = service.captureScreenJpegBase64()
            if (!screenshotB64.isNullOrEmpty() && preferences.screenStreamEnabled.value) {
                liveClient.sendVideoFrameBase64(screenshotB64)
            }
            val decision = decisionsClient.analyzeScreenAndPlan(
                goal = goal,
                snapshot = snapshot,
                recentActions = recentActions,
                screenshotBase64 = screenshotB64,
            )
            if (decision != null) {
                AgentRuntimeRegistry.appendLog(
                    "Decisions (${decision.modelUsed}): ${decision.recommendedTool}",
                    "Decisions",
                    isLocal = false,
                    role = ChatRole.ACTION,
                )
                val out = decision.toJson()
                    .put("ui_tree", snapshot.toUntrustedPromptBlock(limit = 45))
                liveClient.sendToolResponse(callId, name, out)
            } else {
                val out = JSONObject()
                    .put("ok", false)
                    .put("message", "Decisions planner unavailable; inspect ui_tree and live screen directly.")
                    .put("ui_tree", snapshot.toUntrustedPromptBlock(limit = 45))
                liveClient.sendToolResponse(callId, name, out)
            }
            return
        }

        if (name == "read_ui_tree") {
            val snapshot = service.readTreeForAgent()
            val screenshotB64 = service.captureScreenJpegBase64()
            if (!screenshotB64.isNullOrEmpty() && preferences.screenStreamEnabled.value) {
                liveClient.sendVideoFrameBase64(screenshotB64)
            }
            AgentRuntimeRegistry.appendLog(
                "Read UI tree (${snapshot.nodes.size} nodes in ${snapshot.packageName.ifEmpty { "unknown" }})",
                "Tree",
                isLocal = true,
            )
            val output = JSONObject()
                .put("ok", true)
                .put("package_name", snapshot.packageName)
                .put("window_title", snapshot.windowTitle)
                .put("ui_tree", snapshot.toUntrustedPromptBlock(limit = 45))
            liveClient.sendToolResponse(callId, name, output)
            return
        }

        val action: AgentAction? = when (name) {
            "tap" -> AgentAction.Tap(args.optInt("ref"))
            "tap_point" -> AgentAction.TapPoint(
                xNorm = args.optInt("x_norm"),
                yNorm = args.optInt("y_norm"),
                label = args.optString("label"),
            )
            "set_text" -> AgentAction.SetText(args.optInt("ref"), args.optString("text"))
            "scroll" -> {
                val dir = runCatching {
                    ScrollDirection.valueOf(args.optString("direction", "DOWN").uppercase())
                }.getOrDefault(ScrollDirection.DOWN)
                AgentAction.Scroll(dir, toBoundary = args.optBoolean("to_boundary", false))
            }
            "back" -> AgentAction.Back
            "home" -> AgentAction.Home
            "open_app" -> AgentAction.OpenApp(args.optString("query"))
            "wait_ms" -> AgentAction.Wait(args.optLong("duration_ms", 400L))
            "done" -> AgentAction.Done(args.optString("summary", "Completed"))
            else -> null
        }

        if (action == null) {
            liveClient.sendToolResponse(
                callId,
                name,
                JSONObject().put("ok", false).put("message", "Unknown tool: $name"),
            )
            return
        }

        if (action is AgentAction.Done && latestUserGoal.isNotEmpty() && doneVerifyRetries < 2) {
            val snap = service.readTreeForAgent()
            val screenshotB64 = service.captureScreenJpegBase64()
            val verification = decisionsClient.verifyGoalCompletion(
                goal = latestUserGoal,
                claimedSummary = action.summary,
                snapshot = snap,
                screenshotBase64 = screenshotB64,
                recentActions = recentActions,
                scrollReachedEnd = lastScrollReachedEnd,
            )
            if (verification != null && !verification.verified) {
                doneVerifyRetries++
                AgentRuntimeRegistry.appendLog(
                    "Verify failed (${verification.modelUsed}): ${verification.evidence}",
                    "Verify",
                    isLocal = false,
                    role = ChatRole.ACTION,
                )
                val rejectOut = JSONObject()
                    .put("ok", false)
                    .put("verified", false)
                    .put("model_used", verification.modelUsed)
                    .put("message", "Goal NOT verified yet: ${verification.evidence}. Next step: ${verification.missingStep}")
                    .put("ui_tree", snap.toUntrustedPromptBlock(limit = 45))
                liveClient.sendToolResponse(callId, name, rejectOut)
                return
            } else if (verification != null) {
                AgentRuntimeRegistry.appendLog(
                    "Verified (${verification.modelUsed}): ${verification.evidence}",
                    "Verify",
                    isLocal = false,
                    role = ChatRole.ACTION,
                )
            }
        }

        val requestedConfirmed = args.optBoolean("confirmed", false)
        val micConfirmed = requestedConfirmed &&
            pendingConfirmationForPkg != null &&
            userConfirmedAfterPrompt
        val result = service.executeActionAndSettle(action, micConfirmed = micConfirmed)

        if (action is AgentAction.Scroll) {
            lastScrollReachedEnd = !result.contentChanged || result.message.contains("boundary", ignoreCase = true)
        } else if (action !is AgentAction.Wait) {
            lastScrollReachedEnd = false
        }

        val postActionShot = if (action !is AgentAction.Done && action !is AgentAction.Wait) {
            service.captureScreenJpegBase64(onlyIfChanged = false)?.also { b64 ->
                if (preferences.screenStreamEnabled.value) {
                    liveClient.sendVideoFrameBase64(b64)
                }
            }
        } else {
            null
        }

        if (!result.success && result.message.contains("requires explicit voice confirmation", ignoreCase = true)) {
            pendingConfirmationForPkg = result.snapshot.packageName
            userConfirmedAfterPrompt = false
        } else if (result.success && micConfirmed) {
            pendingConfirmationForPkg = null
            userConfirmedAfterPrompt = false
        }

        recentActions += "$name(${args.optString("query", args.optString("label", args.optString("text", args.optString("direction", ""))))}) -> ${if (result.success) "ok" else "fail"}"
        if (recentActions.size > 12) {
            recentActions.removeAt(0)
        }

        if (result.success) {
            undoStack.push(TrustBoundary.inverseOf(action))
        }
        val stuck = action !is AgentAction.Done &&
            action !is AgentAction.Wait &&
            stuckDetector.record(result.snapshot.signatureHash())

        val output = JSONObject()
            .put("ok", result.success)
            .put("message", result.message)
            .put("content_changed", result.contentChanged)
            .put("stuck_loop_detected", stuck)
            .put("ui_tree", result.snapshot.toUntrustedPromptBlock(limit = 34))

        if (action is AgentAction.Scroll) {
            output.put("reached_scroll_boundary", lastScrollReachedEnd)
        }

        if (stuck && latestUserGoal.isNotEmpty()) {
            val hint = decisionsClient.analyzeScreenAndPlan(
                goal = latestUserGoal,
                snapshot = result.snapshot,
                recentActions = recentActions,
                screenshotBase64 = postActionShot,
            )
            if (hint != null) {
                AgentRuntimeRegistry.appendLog(
                    "Decisions hint (${hint.modelUsed}): ${hint.recommendedTool}",
                    "Decisions",
                    isLocal = false,
                    role = ChatRole.ACTION,
                )
                output.put("decisions_hint", hint.toJson())
            }
        }

        if (!result.matchedPackage.isNullOrEmpty()) {
            output.put("launched_package", result.matchedPackage)
        }
        if (result.appSuggestions.isNotEmpty()) {
            val suggestionsArray = JSONArray().apply {
                for (app in result.appSuggestions) {
                    put(
                        JSONObject()
                            .put("label", app.label)
                            .put("package_name", app.packageName),
                    )
                }
            }
            output.put("suggestions", suggestionsArray)
        }

        liveClient.sendToolResponse(callId, name, output)

        if (action is AgentAction.Done) {
            delayedStopJob?.cancel()
            delayedStopJob = scope.launch {
                delay(2500L)
                stopSession(reason = "Task completed")
            }
        }
    }

    fun stopSession(errorMessage: String? = null, reason: String? = null) {
        delayedStopJob?.cancel()
        delayedStopJob = null
        AgentRuntimeRegistry.activeService?.stopScreenStream()
        voicePipeline.stopCapture()
        liveClient.disconnect()
        TakeoffAgentService.stopVoiceSession(appContext)
        AgentRuntimeRegistry.setAgentActive(false)
        AgentRuntimeRegistry.setError(errorMessage)
        if (!reason.isNullOrBlank()) {
            AgentRuntimeRegistry.appendLog(reason, "System", isLocal = true)
        }
    }

    companion object {
        private val CONFIRM_KEYWORDS = setOf(
            "yes",
            "yeah",
            "yep",
            "confirm",
            "confirmed",
            "send",
            "proceed",
            "ok",
            "okay",
            "sure",
            "do",
            "go",
        )
    }
}
