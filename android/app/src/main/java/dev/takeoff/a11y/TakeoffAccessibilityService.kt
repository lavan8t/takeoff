package dev.takeoff.a11y

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import dev.takeoff.shared.apps.InstalledApp
import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ScrollDirection
import dev.takeoff.shared.protocol.TrustBoundary
import dev.takeoff.shared.protocol.TrustVerdict
import dev.takeoff.shared.tree.TreeDiff
import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

enum class ChatRole {
    USER,
    MODEL,
    ACTION,
    SYSTEM,
}

data class ActionLogEntry(
    val id: Long,
    val timestampMs: Long,
    val summary: String,
    val source: String,
    val isLocal: Boolean,
    val role: ChatRole = if (isLocal) ChatRole.ACTION else ChatRole.MODEL,
    val isStreaming: Boolean = false,
)

data class ActionExecutionResult(
    val success: Boolean,
    val message: String,
    val snapshot: UiTreeSnapshot,
    val matchedPackage: String? = null,
    val appSuggestions: List<InstalledApp> = emptyList(),
)

object AgentRuntimeRegistry {
    private val nextLogId = AtomicLong(1L)

    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<UiTreeSnapshot?>(null)
    val latestSnapshot: StateFlow<UiTreeSnapshot?> = _latestSnapshot.asStateFlow()

    private val _actionLogs = MutableStateFlow<List<ActionLogEntry>>(emptyList())
    val actionLogs: StateFlow<List<ActionLogEntry>> = _actionLogs.asStateFlow()

    private val _agentActive = MutableStateFlow(false)
    val agentActive: StateFlow<Boolean> = _agentActive.asStateFlow()

    private val _statusText = MutableStateFlow("Idle")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _liveModelTranscript = MutableStateFlow("")
    val liveModelTranscript: StateFlow<String> = _liveModelTranscript.asStateFlow()

    @Volatile
    var activeService: TakeoffAccessibilityService? = null

    @Volatile
    var stopHandler: (() -> Unit)? = null

    fun onServiceStateChanged(connected: Boolean, service: TakeoffAccessibilityService?) {
        _serviceConnected.value = connected
        activeService = if (connected) service else null
    }

    fun updateSnapshot(snapshot: UiTreeSnapshot) {
        _latestSnapshot.value = snapshot
    }

    fun setAgentActive(active: Boolean) {
        _agentActive.value = active
        if (!active) {
            finalizeTranscript()
            _liveUserTranscript.value = ""
            _liveModelTranscript.value = ""
            if (_lastError.value == null) {
                _statusText.value = "Idle"
            }
        }
    }

    fun setStatusText(status: String) {
        _statusText.value = status
    }

    fun setError(error: String?) {
        _lastError.value = error
        if (error != null) {
            _statusText.value = "Error"
        }
    }

    fun clearLogs() {
        _actionLogs.value = emptyList()
    }

    fun requestStop() {
        stopHandler?.invoke()
    }

    @Synchronized
    fun appendLog(
        summary: String,
        source: String,
        isLocal: Boolean,
        role: ChatRole = when {
            source == "System" || source == "Config" || source == "Permission" -> ChatRole.SYSTEM
            isLocal -> ChatRole.ACTION
            else -> ChatRole.MODEL
        },
    ) {
        val current = finalizeList(_actionLogs.value, null)
        val entry = ActionLogEntry(
            id = nextLogId.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            summary = summary,
            source = source,
            isLocal = isLocal,
            role = role,
            isStreaming = false,
        )
        _actionLogs.value = (current + entry).takeLast(100)
    }

    @Synchronized
    fun upsertStreamingTranscript(
        role: ChatRole,
        chunk: String,
        source: String,
        finished: Boolean = false,
    ) {
        if (chunk.isEmpty() && !finished) return
        val otherRole = if (role == ChatRole.USER) ChatRole.MODEL else ChatRole.USER
        val list = finalizeList(_actionLogs.value, otherRole).toMutableList()
        val last = list.lastOrNull()

        val updatedText = if (last != null && last.role == role && last.isStreaming) {
            val merged = mergeTranscriptChunk(last.summary, chunk)
            list[list.lastIndex] = last.copy(
                summary = merged,
                timestampMs = System.currentTimeMillis(),
                isStreaming = !finished,
            )
            merged
        } else {
            val cleaned = chunk.trimStart()
            if (cleaned.isNotEmpty()) {
                list += ActionLogEntry(
                    id = nextLogId.getAndIncrement(),
                    timestampMs = System.currentTimeMillis(),
                    summary = cleaned,
                    source = source,
                    isLocal = false,
                    role = role,
                    isStreaming = !finished,
                )
            }
            cleaned
        }

        _actionLogs.value = list.takeLast(100)
        if (updatedText.isNotEmpty()) {
            when (role) {
                ChatRole.USER -> _liveUserTranscript.value = updatedText
                ChatRole.MODEL -> _liveModelTranscript.value = updatedText
                else -> Unit
            }
        }
    }

    @Synchronized
    fun finalizeTranscript(role: ChatRole? = null) {
        _actionLogs.value = finalizeList(_actionLogs.value, role)
    }

    private fun finalizeList(entries: List<ActionLogEntry>, role: ChatRole?): List<ActionLogEntry> {
        var changed = false
        val updated = entries.map { entry ->
            if (entry.isStreaming && (role == null || entry.role == role)) {
                changed = true
                entry.copy(isStreaming = false)
            } else {
                entry
            }
        }
        return if (changed) updated else entries
    }

    private fun mergeTranscriptChunk(existing: String, incoming: String): String {
        if (incoming.isEmpty()) return existing
        if (existing.isEmpty()) return incoming.trimStart()
        return (existing + incoming).replace(Regex(" {2,}"), " ")
    }
}

class TakeoffAccessibilityService : AccessibilityService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var debounceJob: Job? = null
    private val nodeRefMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var lastSnapshot: UiTreeSnapshot? = null
    private var overlayController: TakeoffOverlayController? = null

    @Volatile
    private var pendingSettleSignal: CompletableDeferred<String>? = null

    @Volatile
    private var expectedSettlePackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlayController = TakeoffOverlayController(this) {
            AgentRuntimeRegistry.requestStop()
        }
        AgentRuntimeRegistry.onServiceStateChanged(true, this)
        AgentRuntimeRegistry.appendLog("Accessibility service connected", "System", isLocal = true)

        val initial = captureTreeSnapshot()
        lastSnapshot = initial
        AgentRuntimeRegistry.updateSnapshot(initial)

        serviceScope.launch {
            AgentRuntimeRegistry.agentActive.collect { active ->
                if (active) {
                    overlayController?.show()
                } else {
                    overlayController?.hide()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return

        val eventPkg = event.packageName?.toString().orEmpty()
        val isOwnApp = eventPkg == packageName
        val isAgentRunning = AgentRuntimeRegistry.agentActive.value

        // Never walk the Compose + IME tree on the UI thread while typing in Takeoff itself.
        if (!isAgentRunning && (isOwnApp || eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)) {
            return
        }
        if (isAgentRunning && isOwnApp && eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }

        val signal = pendingSettleSignal
        if (signal != null && !signal.isCompleted && !isOwnApp) {
            val targetPkg = expectedSettlePackage
            if (targetPkg == null || eventPkg == targetPkg) {
                signal.complete(eventPkg)
            }
        }

        debounceJob?.cancel()
        debounceJob = serviceScope.launch {
            delay(if (isAgentRunning) 120L else 400L)
            val snapshot = captureTreeSnapshot()
            val diff = TreeDiff.diff(lastSnapshot, snapshot)
            if (!diff.isEmpty) {
                lastSnapshot = snapshot
                AgentRuntimeRegistry.updateSnapshot(snapshot)
            }
        }
    }

    override fun onInterrupt() {
        AgentRuntimeRegistry.requestStop()
    }

    override fun onDestroy() {
        overlayController?.hide()
        overlayController = null
        AgentRuntimeRegistry.onServiceStateChanged(false, null)
        serviceScope.cancel()
        nodeRefMap.clear()
        super.onDestroy()
    }

    suspend fun readTreeForAgent(): UiTreeSnapshot = withContext(Dispatchers.Main.immediate) {
        val snapshot = captureTreeSnapshot()
        lastSnapshot = snapshot
        AgentRuntimeRegistry.updateSnapshot(snapshot)
        snapshot
    }

    fun captureTreeSnapshot(): UiTreeSnapshot {
        val updatedRefMap = mutableMapOf<Int, AccessibilityNodeInfo>()
        val collected = mutableListOf<UiNode>()
        var refCounter = 1
        var topPkg = ""
        var title = ""

        val allWindows = windows
            .filter {
                it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                    it.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD
            }
            .sortedByDescending { it.layer }

        for (window in allWindows) {
            if (collected.size >= MAX_COLLECTED_NODES) break
            val root = window.root ?: continue
            val rootPkg = root.packageName?.toString().orEmpty()
            if (topPkg.isEmpty() && rootPkg.isNotEmpty()) {
                topPkg = rootPkg
                title = window.title?.toString().orEmpty()
            }
            refCounter = walkNode(root, collected, updatedRefMap, refCounter)
        }

        if (collected.isEmpty()) {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                topPkg = activeRoot.packageName?.toString().orEmpty()
                walkNode(activeRoot, collected, updatedRefMap, refCounter)
            }
        }

        nodeRefMap.clear()
        nodeRefMap.putAll(updatedRefMap)

        return UiTreeSnapshot(
            packageName = topPkg,
            windowTitle = title,
            nodes = collected,
            timestampMs = System.currentTimeMillis(),
        )
    }

    private fun walkNode(
        node: AccessibilityNodeInfo,
        out: MutableList<UiNode>,
        refMap: MutableMap<Int, AccessibilityNodeInfo>,
        nextRef: Int,
    ): Int {
        if (!node.isVisibleToUser || out.size >= MAX_COLLECTED_NODES) return nextRef

        var ref = nextRef
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val directLabel = sequenceOf(node.text, node.contentDescription, node.hintText)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        val actionable = node.isClickable || node.isEditable || node.isScrollable
        val label = if (directLabel.isNotEmpty() || !actionable) {
            directLabel
        } else {
            collectDescendantLabels(node, maxParts = 5)
        }
        val hasValidBounds = rect.width() > 0 && rect.height() > 0
        if (hasValidBounds && (actionable || label.isNotEmpty())) {
            val assignedRef = ref++
            refMap[assignedRef] = node
            out += UiNode(
                ref = assignedRef,
                role = node.className?.toString()?.substringAfterLast('.') ?: "Node",
                label = label,
                viewId = node.viewIdResourceName.orEmpty(),
                packageName = node.packageName?.toString().orEmpty(),
                bounds = UiBounds(rect.left, rect.top, rect.right, rect.bottom),
                clickable = node.isClickable,
                editable = node.isEditable,
                scrollable = node.isScrollable,
                focused = node.isFocused,
            )
        }

        for (i in 0 until node.childCount) {
            if (out.size >= MAX_COLLECTED_NODES) break
            val child = node.getChild(i) ?: continue
            ref = walkNode(child, out, refMap, ref)
        }
        return ref
    }

    private fun collectDescendantLabels(root: AccessibilityNodeInfo, maxParts: Int): String {
        val parts = LinkedHashSet<String>()
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (parts.size >= maxParts || depth > 5) return
            if (!node.isVisibleToUser) return
            val own = sequenceOf(node.text, node.contentDescription, node.hintText)
                .mapNotNull { it?.toString()?.trim() }
                .firstOrNull { it.isNotEmpty() }
            if (!own.isNullOrEmpty()) {
                parts += own.take(48)
            }
            for (i in 0 until node.childCount) {
                if (parts.size >= maxParts) break
                val child = node.getChild(i) ?: continue
                visit(child, depth + 1)
            }
        }
        for (i in 0 until root.childCount) {
            if (parts.size >= maxParts) break
            val child = root.getChild(i) ?: continue
            visit(child, 1)
        }
        return parts.joinToString(" | ")
    }

    suspend fun executeActionAndSettle(
        action: AgentAction,
        micConfirmed: Boolean = false,
    ): ActionExecutionResult = withContext(Dispatchers.Main.immediate) {
        val snapshot = lastSnapshot ?: captureTreeSnapshot()
        when (val verdict = TrustBoundary.evaluate(action, snapshot, micConfirmed)) {
            is TrustVerdict.Blocked -> {
                AgentRuntimeRegistry.appendLog(verdict.reason, "TrustBoundary", isLocal = true)
                return@withContext ActionExecutionResult(false, verdict.reason, snapshot)
            }
            is TrustVerdict.RequiresMicConfirmation -> {
                AgentRuntimeRegistry.appendLog(verdict.reason, "TrustBoundary", isLocal = true)
                return@withContext ActionExecutionResult(
                    success = false,
                    message = "${verdict.reason}. Ask the user aloud for explicit confirmation before calling tap with confirmed=true.",
                    snapshot = snapshot,
                )
            }
            TrustVerdict.Allowed -> Unit
        }

        var matchedPkg: String? = null
        var suggestions: List<InstalledApp> = emptyList()

        val (ok, msg, settleDelayMs) = when (action) {
            is AgentAction.Tap -> {
                val tapped = dispatchTap(action.ref, snapshot)
                val targetLabel = snapshot.findByRef(action.ref)?.label?.ifEmpty { "ref ${action.ref}" }
                    ?: "ref ${action.ref}"
                Triple(
                    tapped,
                    if (tapped) "Tapped [$targetLabel]" else "Failed to tap [$targetLabel]",
                    220L,
                )
            }
            is AgentAction.SetText -> {
                val entered = executeTextLadder(action.ref, action.text)
                Triple(
                    entered,
                    if (entered) "Entered text on ref ${action.ref}" else "Failed to enter text on ref ${action.ref}",
                    150L,
                )
            }
            is AgentAction.Scroll -> {
                val scrolled = dispatchScroll(action.direction)
                AgentRuntimeRegistry.appendLog("Scroll ${action.direction.name}", "Executor", isLocal = true)
                Triple(
                    scrolled,
                    if (scrolled) "Scrolled ${action.direction.name}" else "Scroll failed",
                    220L,
                )
            }
            AgentAction.Back -> {
                val backed = performGlobalAction(GLOBAL_ACTION_BACK)
                AgentRuntimeRegistry.appendLog("Navigate Back", "Executor", isLocal = true)
                Triple(backed, if (backed) "Navigated back" else "Back action failed", 220L)
            }
            AgentAction.Home -> {
                val homed = performGlobalAction(GLOBAL_ACTION_HOME)
                AgentRuntimeRegistry.appendLog("Navigate Home", "Executor", isLocal = true)
                Triple(homed, if (homed) "Navigated to Home screen" else "Home action failed", 280L)
            }
            is AgentAction.OpenApp -> {
                val outcome = InstalledAppsHelper.launchByQuery(this@TakeoffAccessibilityService, action.query)
                matchedPkg = outcome.matchedApp?.packageName
                suggestions = outcome.suggestions
                AgentRuntimeRegistry.appendLog(
                    if (outcome.success) "Opened ${outcome.matchedApp?.label ?: action.query}" else outcome.message,
                    "Executor",
                    isLocal = true,
                )
                Triple(
                    outcome.success,
                    outcome.message,
                    if (outcome.success) 380L else 0L,
                )
            }
            is AgentAction.Wait -> {
                val duration = action.durationMs.coerceIn(100L, 3000L)
                delay(duration)
                Triple(true, "Waited ${duration} ms", 0L)
            }
            is AgentAction.Done -> {
                AgentRuntimeRegistry.appendLog("Done: ${action.summary}", "Agent", isLocal = true)
                AgentRuntimeRegistry.setStatusText("Done")
                Triple(true, "Task completed: ${action.summary}", 0L)
            }
            is AgentAction.Ask -> {
                AgentRuntimeRegistry.appendLog("Ask: ${action.question}", "Agent", isLocal = false)
                Triple(true, action.question, 0L)
            }
        }

        if (settleDelayMs > 0L) {
            awaitScreenSettle(
                maxWaitMs = settleDelayMs,
                expectedPackage = if (action is AgentAction.OpenApp) matchedPkg else null,
            )
        }
        val settled = captureTreeSnapshot()
        lastSnapshot = settled
        AgentRuntimeRegistry.updateSnapshot(settled)
        ActionExecutionResult(
            success = ok,
            message = msg,
            snapshot = settled,
            matchedPackage = matchedPkg,
            appSuggestions = suggestions,
        )
    }

    private suspend fun awaitScreenSettle(maxWaitMs: Long, expectedPackage: String?) {
        val signal = CompletableDeferred<String>()
        expectedSettlePackage = expectedPackage
        pendingSettleSignal = signal
        try {
            val changed = withTimeoutOrNull(maxWaitMs) { signal.await() }
            if (changed != null) {
                delay(50L)
            }
        } finally {
            if (pendingSettleSignal === signal) {
                pendingSettleSignal = null
                expectedSettlePackage = null
            }
        }
    }

    private suspend fun dispatchTap(ref: Int, snapshot: UiTreeSnapshot): Boolean {
        val node = snapshot.findByRef(ref) ?: return false
        val path = Path().apply {
            moveTo(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val gestureOk = withTimeoutOrNull(800L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null,
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false

        val finalOk = if (gestureOk) {
            true
        } else {
            nodeRefMap[ref]?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
        AgentRuntimeRegistry.appendLog(
            if (finalOk) "Tap [$ref] ${node.label}" else "Tap failed [$ref] ${node.label}",
            "Executor",
            isLocal = true,
        )
        return finalOk
    }

    private fun executeTextLadder(ref: Int, text: String): Boolean {
        val target = nodeRefMap[ref] ?: return false
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            AgentRuntimeRegistry.appendLog("SetText [$ref] via ACTION_SET_TEXT", "Executor", isLocal = true)
            return true
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("takeoff_input", text))
        val pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        AgentRuntimeRegistry.appendLog(
            if (pasted) "SetText [$ref] via clipboard paste" else "SetText [$ref] failed",
            "Executor",
            isLocal = true,
        )
        return pasted
    }

    private suspend fun dispatchScroll(direction: ScrollDirection): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels / 2f
        val dx = dm.widthPixels * 0.3f
        val dy = dm.heightPixels * 0.25f

        val path = Path().apply {
            when (direction) {
                ScrollDirection.DOWN -> {
                    moveTo(cx, cy + dy)
                    lineTo(cx, cy - dy)
                }
                ScrollDirection.UP -> {
                    moveTo(cx, cy - dy)
                    lineTo(cx, cy + dy)
                }
                ScrollDirection.LEFT -> {
                    moveTo(cx + dx, cy)
                    lineTo(cx - dx, cy)
                }
                ScrollDirection.RIGHT -> {
                    moveTo(cx - dx, cy)
                    lineTo(cx + dx, cy)
                }
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 200L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return withTimeoutOrNull(900L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null,
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    companion object {
        private const val MAX_COLLECTED_NODES = 160
    }
}
