package dev.takeoff.a11y

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.io.ByteArrayOutputStream
import dev.takeoff.capture.FastScreenCapturer
import dev.takeoff.data.ChatHistoryStore
import dev.takeoff.data.ChatSessionRecord
import dev.takeoff.shared.apps.InstalledApp
import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ScrollDirection
import dev.takeoff.shared.protocol.TrustBoundary
import dev.takeoff.shared.protocol.TrustVerdict
import dev.takeoff.shared.tree.TreeDiff
import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
import dev.takeoff.shared.vision.FrameFingerprint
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
import java.util.UUID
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
    val contentChanged: Boolean = true,
)

object AgentRuntimeRegistry {
    private val nextLogId = AtomicLong(1L)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Volatile
    private var historyStore: ChatHistoryStore? = null

    @Volatile
    private var currentSessionId: String = UUID.randomUUID().toString()

    @Volatile
    private var currentSessionCreatedAtMs: Long = System.currentTimeMillis()

    private val _savedSessions = MutableStateFlow<List<ChatSessionRecord>>(emptyList())
    val savedSessions: StateFlow<List<ChatSessionRecord>> = _savedSessions.asStateFlow()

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
    var latestScreenshotBase64: String? = null

    @Volatile
    var fastScreenCapturer: FastScreenCapturer? = null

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
            latestScreenshotBase64 = null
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

    @Synchronized
    fun initHistory(store: ChatHistoryStore) {
        historyStore = store
        ioScope.launch {
            _savedSessions.value = store.loadAll()
        }
    }

    @Synchronized
    fun startNewChatSession() {
        persistCurrentSessionSnapshot(_actionLogs.value)
        currentSessionId = UUID.randomUUID().toString()
        currentSessionCreatedAtMs = System.currentTimeMillis()
        _actionLogs.value = emptyList()
        _liveUserTranscript.value = ""
        _liveModelTranscript.value = ""
        _lastError.value = null
        if (!_agentActive.value) {
            _statusText.value = "Idle"
        }
    }

    @Synchronized
    fun loadSession(session: ChatSessionRecord) {
        persistCurrentSessionSnapshot(_actionLogs.value)
        currentSessionId = session.id
        currentSessionCreatedAtMs = session.createdAtMs
        val maxId = session.entries.maxOfOrNull { it.id } ?: 0L
        if (nextLogId.get() <= maxId) {
            nextLogId.set(maxId + 1L)
        }
        _actionLogs.value = session.entries
        _liveUserTranscript.value = ""
        _liveModelTranscript.value = ""
        _lastError.value = null
    }

    fun deleteHistorySession(sessionId: String) {
        val store = historyStore ?: return
        ioScope.launch {
            val updated = store.deleteSession(sessionId)
            _savedSessions.value = updated
        }
        if (currentSessionId == sessionId) {
            currentSessionId = UUID.randomUUID().toString()
            currentSessionCreatedAtMs = System.currentTimeMillis()
            _actionLogs.value = emptyList()
        }
    }

    fun clearAllHistory() {
        val store = historyStore ?: return
        ioScope.launch {
            _savedSessions.value = store.clearAll()
        }
    }

    fun clearLogs() {
        startNewChatSession()
    }

    private fun persistCurrentSessionSnapshot(entries: List<ActionLogEntry>) {
        val store = historyStore ?: return
        val hasMeaningfulContent = entries.any {
            it.role == ChatRole.USER || it.role == ChatRole.MODEL || it.role == ChatRole.ACTION
        }
        if (!hasMeaningfulContent) return

        val snapshotEntries = entries.map { it.copy(isStreaming = false) }
        val sessionId = currentSessionId
        val createdAt = currentSessionCreatedAtMs
        val updatedAt = snapshotEntries.lastOrNull()?.timestampMs ?: System.currentTimeMillis()
        val title = ChatHistoryStore.deriveTitle(snapshotEntries)

        val record = ChatSessionRecord(
            id = sessionId,
            title = title,
            createdAtMs = createdAt,
            updatedAtMs = updatedAt,
            entries = snapshotEntries,
        )
        ioScope.launch {
            _savedSessions.value = store.upsertSession(record)
        }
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
        val updated = (current + entry).takeLast(100)
        _actionLogs.value = updated
        persistCurrentSessionSnapshot(updated)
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

        val finalList = list.takeLast(100)
        _actionLogs.value = finalList
        if (updatedText.isNotEmpty()) {
            when (role) {
                ChatRole.USER -> _liveUserTranscript.value = updatedText
                ChatRole.MODEL -> _liveModelTranscript.value = updatedText
                else -> Unit
            }
        }
        if (finished || role == ChatRole.USER) {
            persistCurrentSessionSnapshot(finalList)
        }
    }

    @Synchronized
    fun finalizeTranscript(role: ChatRole? = null) {
        val finalized = finalizeList(_actionLogs.value, role)
        _actionLogs.value = finalized
        persistCurrentSessionSnapshot(finalized)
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
    private var screenStreamJob: Job? = null
    private val nodeRefMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var lastSnapshot: UiTreeSnapshot? = null
    private var overlayController: TakeoffOverlayController? = null
    private var lastScreenshotAtMs: Long = 0L
    private var lastFallbackFingerprint: FrameFingerprint? = null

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
        stopScreenStream()
        overlayController?.hide()
        overlayController = null
        AgentRuntimeRegistry.onServiceStateChanged(false, null)
        serviceScope.cancel()
        nodeRefMap.clear()
        super.onDestroy()
    }

    fun startScreenStream(
        intervalMs: Long = 220L,
        pixelDiffGate: Boolean = true,
        onFrameBase64: (String) -> Unit,
    ) {
        stopScreenStream()
        lastFallbackFingerprint = null
        AgentRuntimeRegistry.fastScreenCapturer?.resetStreamDeltaGate()
        screenStreamJob = serviceScope.launch {
            while (AgentRuntimeRegistry.agentActive.value) {
                val snap = lastSnapshot ?: captureTreeSnapshot()
                val projectionReady = AgentRuntimeRegistry.fastScreenCapturer?.isReady() == true
                if (snap.packageName.isNotEmpty() && snap.packageName != packageName) {
                    val b64 = captureScreenJpegBase64(onlyIfChanged = pixelDiffGate)
                    if (!b64.isNullOrEmpty()) {
                        AgentRuntimeRegistry.latestScreenshotBase64 = b64
                        onFrameBase64(b64)
                    }
                }
                val stepMs = if (projectionReady) {
                    intervalMs.coerceIn(180L, 400L)
                } else {
                    450L
                }
                delay(stepMs)
            }
        }
    }

    fun stopScreenStream() {
        screenStreamJob?.cancel()
        screenStreamJob = null
        lastFallbackFingerprint = null
    }

    suspend fun captureScreenJpegBase64(onlyIfChanged: Boolean = false): String? {
        val capturer = AgentRuntimeRegistry.fastScreenCapturer
        if (capturer != null && capturer.isReady()) {
            val hwFrame = capturer.captureLatestJpegBase64(
                onlyIfChanged = onlyIfChanged,
                jpegQuality = if (onlyIfChanged) {
                    FastScreenCapturer.STREAM_JPEG_QUALITY
                } else {
                    FastScreenCapturer.DECISION_JPEG_QUALITY
                },
            )
            if (hwFrame != null) {
                AgentRuntimeRegistry.latestScreenshotBase64 = hwFrame.base64Jpeg
                return hwFrame.base64Jpeg
            }
            if (onlyIfChanged) {
                return null
            }
            capturer.cachedBase64()?.let { return it }
        }

        return captureFallbackAccessibilityJpegBase64(onlyIfChanged = onlyIfChanged)
    }

    private suspend fun captureFallbackAccessibilityJpegBase64(onlyIfChanged: Boolean): String? =
        withContext(Dispatchers.Main.immediate) {
            val elapsedSinceLast = SystemClock.elapsedRealtime() - lastScreenshotAtMs
            if (elapsedSinceLast < 360L) {
                return@withContext if (onlyIfChanged) null else AgentRuntimeRegistry.latestScreenshotBase64
            }

            val rawBitmap = withTimeoutOrNull(1100L) {
                suspendCancellableCoroutine<Bitmap?> { cont ->
                    runCatching {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            mainExecutor,
                            object : TakeScreenshotCallback {
                                override fun onSuccess(screenshot: ScreenshotResult) {
                                    val buffer = screenshot.hardwareBuffer
                                    val copied = runCatching {
                                        val hw = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                        val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                        hw?.recycle()
                                        soft
                                    }.getOrNull()
                                    runCatching { buffer.close() }
                                    if (cont.isActive) cont.resume(copied) else copied?.recycle()
                                }

                                override fun onFailure(errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            },
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } ?: return@withContext if (onlyIfChanged) null else AgentRuntimeRegistry.latestScreenshotBase64

            lastScreenshotAtMs = SystemClock.elapsedRealtime()
            val encoded = withContext(Dispatchers.Default) {
                runCatching {
                    val targetW = FastScreenCapturer.TARGET_STREAM_WIDTH
                    val scaled = if (rawBitmap.width > targetW && rawBitmap.height > 0) {
                        val targetH = ((rawBitmap.height.toFloat() / rawBitmap.width.toFloat()) * targetW)
                            .toInt()
                            .coerceAtLeast(1)
                        Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
                    } else {
                        rawBitmap
                    }
                    val fp = FastScreenCapturer.computeFingerprintFromBitmap(scaled)
                    val changed = !onlyIfChanged || FrameFingerprint.hasMeaningfulChange(lastFallbackFingerprint, fp)
                    if (!changed) {
                        if (scaled !== rawBitmap) scaled.recycle()
                        rawBitmap.recycle()
                        return@runCatching null
                    }
                    lastFallbackFingerprint = fp
                    val out = ByteArrayOutputStream(18_432)
                    val q = if (onlyIfChanged) FastScreenCapturer.STREAM_JPEG_QUALITY else FastScreenCapturer.DECISION_JPEG_QUALITY
                    scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                    if (scaled !== rawBitmap) {
                        scaled.recycle()
                    }
                    rawBitmap.recycle()
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }.getOrNull()
            }
            if (!encoded.isNullOrEmpty()) {
                AgentRuntimeRegistry.latestScreenshotBase64 = encoded
            }
            encoded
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

        val hasExternalAppWindow = windows.any {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                it.root?.packageName?.toString() != packageName
        }

        val allWindows = windows
            .filter { win ->
                val winTitle = win.title?.toString().orEmpty()
                val winPkg = win.root?.packageName?.toString().orEmpty()
                win.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                    win.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD &&
                    winTitle != TakeoffOverlayController.OVERLAY_WINDOW_TITLE &&
                    !(hasExternalAppWindow && winPkg == packageName)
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
            val activePkg = activeRoot?.packageName?.toString().orEmpty()
            if (activeRoot != null && !(hasExternalAppWindow && activePkg == packageName)) {
                topPkg = activePkg
                walkNode(activeRoot, collected, updatedRefMap, refCounter)
            }
        }

        nodeRefMap.clear()
        nodeRefMap.putAll(updatedRefMap)

        if (AgentRuntimeRegistry.agentActive.value) {
            overlayController?.avoidBoundsIfNeeded(collected, topPkg, packageName)
        }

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

        val beforeSignature = snapshot.signatureHash()
        val beforeLabels = snapshot.nodes.map { it.label }

        if (action is AgentAction.TapPoint) {
            val dm = resources.displayMetrics
            val px = ((action.xNorm.coerceIn(0, 1000) / 1000f) * dm.widthPixels).toInt()
            val py = ((action.yNorm.coerceIn(0, 1000) / 1000f) * dm.heightPixels).toInt()
            val hitNode = snapshot.nodes.lastOrNull { node ->
                node.clickable &&
                    px in node.bounds.left..node.bounds.right &&
                    py in node.bounds.top..node.bounds.bottom
            }
            if (hitNode != null) {
                when (val hitVerdict = TrustBoundary.evaluate(AgentAction.Tap(hitNode.ref), snapshot, micConfirmed)) {
                    is TrustVerdict.Blocked -> {
                        AgentRuntimeRegistry.appendLog(hitVerdict.reason, "TrustBoundary", isLocal = true)
                        return@withContext ActionExecutionResult(false, hitVerdict.reason, snapshot)
                    }
                    is TrustVerdict.RequiresMicConfirmation -> {
                        AgentRuntimeRegistry.appendLog(hitVerdict.reason, "TrustBoundary", isLocal = true)
                        return@withContext ActionExecutionResult(
                            success = false,
                            message = "${hitVerdict.reason}. Ask the user aloud for explicit confirmation before calling tap with confirmed=true.",
                            snapshot = snapshot,
                        )
                    }
                    TrustVerdict.Allowed -> Unit
                }
            }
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
            is AgentAction.TapPoint -> {
                val dm = resources.displayMetrics
                val px = (action.xNorm.coerceIn(0, 1000) / 1000f) * dm.widthPixels
                val py = (action.yNorm.coerceIn(0, 1000) / 1000f) * dm.heightPixels
                val tapped = dispatchTapCoordinate(px, py, action.label)
                val desc = action.label.ifEmpty { "(${action.xNorm}, ${action.yNorm})" }
                Triple(
                    tapped,
                    if (tapped) "Tapped [$desc]" else "Failed to tap [$desc]",
                    240L,
                )
            }
            is AgentAction.SetText -> {
                val entered = executeTextLadder(action.ref, action.text, snapshot)
                Triple(
                    entered,
                    if (entered) "Entered text on ref ${action.ref}" else "Failed to enter text on ref ${action.ref}",
                    150L,
                )
            }
            is AgentAction.Scroll -> {
                if (action.toBoundary) {
                    val boundaryOutcome = scrollToBoundary(action.direction)
                    Triple(boundaryOutcome.success, boundaryOutcome.message, 0L)
                } else {
                    val scrolled = dispatchScroll(action.direction, strokeMs = 160L)
                    AgentRuntimeRegistry.appendLog("Scroll ${action.direction.name}", "Executor", isLocal = true)
                    Triple(
                        scrolled,
                        if (scrolled) "Scrolled ${action.direction.name}" else "Scroll failed",
                        190L,
                    )
                }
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
        val changed = settled.signatureHash() != beforeSignature ||
            settled.nodes.map { it.label } != beforeLabels
        ActionExecutionResult(
            success = ok,
            message = msg,
            snapshot = settled,
            matchedPackage = matchedPkg,
            appSuggestions = suggestions,
            contentChanged = changed,
        )
    }

    private suspend fun awaitScreenSettle(maxWaitMs: Long, expectedPackage: String?) {
        val signal = CompletableDeferred<String>()
        expectedSettlePackage = expectedPackage
        pendingSettleSignal = signal
        try {
            val changed = withTimeoutOrNull(maxWaitMs) { signal.await() }
            val hwSettled = AgentRuntimeRegistry.fastScreenCapturer?.awaitMotionSettled(120L) == true
            if (changed != null && !hwSettled) {
                delay(45L)
            }
        } finally {
            if (pendingSettleSignal === signal) {
                pendingSettleSignal = null
                expectedSettlePackage = null
            }
        }
    }

    private data class BoundaryScrollResult(val success: Boolean, val message: String)

    private suspend fun scrollToBoundary(direction: ScrollDirection): BoundaryScrollResult {
        val capturer = AgentRuntimeRegistry.fastScreenCapturer
        var consecutiveSame = 0
        var steps = 0
        var prevSnapshot = lastSnapshot ?: captureTreeSnapshot()
        var prevFp = capturer?.currentFingerprint()

        for (i in 0 until MAX_BOUNDARY_SCROLLS) {
            if (!AgentRuntimeRegistry.agentActive.value) break
            val scrolled = dispatchScroll(direction, strokeMs = 135L)
            if (!scrolled) break
            steps++
            if (capturer?.awaitMotionSettled(130L) != true) {
                delay(125L)
            }
            val nextSnapshot = captureTreeSnapshot()
            val nextFp = capturer?.currentFingerprint()
            val treeUnchanged = nextSnapshot.signatureHash() == prevSnapshot.signatureHash() &&
                nextSnapshot.nodes.map { it.label } == prevSnapshot.nodes.map { it.label }
            val pixelsUnchanged = if (prevFp != null && nextFp != null) {
                FrameFingerprint.isSettled(prevFp, nextFp, settleThreshold = 0.01f)
            } else {
                true
            }
            if (treeUnchanged && pixelsUnchanged) {
                consecutiveSame++
                if (consecutiveSame >= 2) {
                    lastSnapshot = nextSnapshot
                    AgentRuntimeRegistry.updateSnapshot(nextSnapshot)
                    AgentRuntimeRegistry.appendLog(
                        "Scrolled ${direction.name} to boundary ($steps flings)",
                        "Executor",
                        isLocal = true,
                    )
                    return BoundaryScrollResult(true, "Reached scroll boundary (${direction.name}) after $steps flings")
                }
            } else {
                consecutiveSame = 0
            }
            prevSnapshot = nextSnapshot
            prevFp = nextFp
        }

        lastSnapshot = prevSnapshot
        AgentRuntimeRegistry.updateSnapshot(prevSnapshot)
        AgentRuntimeRegistry.appendLog(
            "Scrolled ${direction.name} $steps flings",
            "Executor",
            isLocal = true,
        )
        return BoundaryScrollResult(steps > 0, "Scrolled ${direction.name} $steps flings")
    }

    private suspend fun dispatchTap(ref: Int, snapshot: UiTreeSnapshot): Boolean {
        val node = snapshot.findByRef(ref) ?: return false
        val path = Path().apply {
            moveTo(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 48L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val gestureOk = runGestureWithOverlayPassthrough(700L, gesture)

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

    private suspend fun dispatchTapCoordinate(px: Float, py: Float, label: String): Boolean {
        val path = Path().apply {
            moveTo(px, py)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 48L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = runGestureWithOverlayPassthrough(700L, gesture)
        val tag = label.ifEmpty { "${px.toInt()},${py.toInt()}" }
        AgentRuntimeRegistry.appendLog(
            if (ok) "Tap point [$tag]" else "Tap point failed [$tag]",
            "Executor",
            isLocal = true,
        )
        return ok
    }

    private suspend fun executeTextLadder(ref: Int, text: String, snapshot: UiTreeSnapshot): Boolean {
        val target = nodeRefMap[ref] ?: return false
        if (trySetTextOnNode(target, text)) {
            AgentRuntimeRegistry.appendLog("SetText [$ref] via ACTION_SET_TEXT", "Executor", isLocal = true)
            return true
        }

        // If target is a clickable fake search bar (e.g. Contacts/WhatsApp Search), tap it to activate the real EditText.
        if (!target.isEditable && (target.isClickable || snapshot.findByRef(ref)?.clickable == true)) {
            val tapped = dispatchTap(ref, snapshot)
            if (tapped) {
                awaitScreenSettle(maxWaitMs = 280L, expectedPackage = null)
                val refreshed = captureTreeSnapshot()
                lastSnapshot = refreshed
                AgentRuntimeRegistry.updateSnapshot(refreshed)
                val editableRef = refreshed.nodes
                    .firstOrNull { it.editable && it.focused }?.ref
                    ?: refreshed.nodes.firstOrNull { it.editable }?.ref
                val editableNode = editableRef?.let { nodeRefMap[it] }
                if (editableNode != null && trySetTextOnNode(editableNode, text)) {
                    AgentRuntimeRegistry.appendLog(
                        "SetText [$editableRef] after activating [$ref]",
                        "Executor",
                        isLocal = true,
                    )
                    return true
                }
            }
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

    private fun trySetTextOnNode(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private suspend fun dispatchScroll(direction: ScrollDirection, strokeMs: Long = 160L): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels / 2f
        val dx = dm.widthPixels * 0.3f
        val dy = dm.heightPixels * 0.28f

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
        val stroke = GestureDescription.StrokeDescription(path, 0L, strokeMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return runGestureWithOverlayPassthrough(800L, gesture)
    }

    private suspend fun runGestureWithOverlayPassthrough(
        timeoutMs: Long,
        gesture: GestureDescription,
    ): Boolean {
        overlayController?.setTouchPassthrough(true)
        return try {
            withTimeoutOrNull(timeoutMs) {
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
        } finally {
            overlayController?.setTouchPassthrough(false)
        }
    }

    companion object {
        private const val MAX_COLLECTED_NODES = 160
        private const val MAX_BOUNDARY_SCROLLS = 18
    }
}
