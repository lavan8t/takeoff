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
import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ScrollDirection
import dev.takeoff.shared.protocol.TrustBoundary
import dev.takeoff.shared.protocol.TrustVerdict
import dev.takeoff.shared.tree.TreeDiff
import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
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

data class ActionLogEntry(
    val id: Long,
    val timestampMs: Long,
    val summary: String,
    val source: String,
    val isLocal: Boolean,
)

object AgentRuntimeRegistry {
    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<UiTreeSnapshot?>(null)
    val latestSnapshot: StateFlow<UiTreeSnapshot?> = _latestSnapshot.asStateFlow()

    private val _actionLogs = MutableStateFlow<List<ActionLogEntry>>(emptyList())
    val actionLogs: StateFlow<List<ActionLogEntry>> = _actionLogs.asStateFlow()

    private val _agentActive = MutableStateFlow(false)
    val agentActive: StateFlow<Boolean> = _agentActive.asStateFlow()

    @Volatile
    var activeService: TakeoffAccessibilityService? = null

    fun onServiceStateChanged(connected: Boolean, service: TakeoffAccessibilityService?) {
        _serviceConnected.value = connected
        activeService = if (connected) service else null
    }

    fun updateSnapshot(snapshot: UiTreeSnapshot) {
        _latestSnapshot.value = snapshot
    }

    fun setAgentActive(active: Boolean) {
        _agentActive.value = active
    }

    fun appendLog(summary: String, source: String, isLocal: Boolean) {
        val now = System.currentTimeMillis()
        val entry = ActionLogEntry(
            id = now + _actionLogs.value.size,
            timestampMs = now,
            summary = summary,
            source = source,
            isLocal = isLocal,
        )
        _actionLogs.value = (listOf(entry) + _actionLogs.value).take(50)
    }
}

class TakeoffAccessibilityService : AccessibilityService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var debounceJob: Job? = null
    private val nodeRefMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var lastSnapshot: UiTreeSnapshot? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        AgentRuntimeRegistry.onServiceStateChanged(true, this)
        AgentRuntimeRegistry.appendLog("Accessibility service connected", "System", isLocal = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        debounceJob?.cancel()
        debounceJob = serviceScope.launch {
            delay(150L)
            val snapshot = captureTreeSnapshot()
            val diff = TreeDiff.diff(lastSnapshot, snapshot)
            if (!diff.isEmpty) {
                lastSnapshot = snapshot
                AgentRuntimeRegistry.updateSnapshot(snapshot)
            }
        }
    }

    override fun onInterrupt() {
        AgentRuntimeRegistry.setAgentActive(false)
    }

    override fun onDestroy() {
        AgentRuntimeRegistry.onServiceStateChanged(false, null)
        serviceScope.cancel()
        clearNodeRefs()
        super.onDestroy()
    }

    fun captureTreeSnapshot(): UiTreeSnapshot {
        clearNodeRefs()
        val collected = mutableListOf<UiNode>()
        var refCounter = 1
        var topPkg = ""
        var title = ""

        val allWindows = windows.sortedByDescending { it.layer }
        for (window in allWindows) {
            val root = window.root ?: continue
            if (topPkg.isEmpty()) {
                topPkg = root.packageName?.toString().orEmpty()
                title = window.title?.toString().orEmpty()
            }
            refCounter = walkNode(root, collected, refCounter)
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
        nextRef: Int,
    ): Int {
        var ref = nextRef
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val label = sequenceOf(node.text, node.contentDescription, node.hintText)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        val actionable = node.isClickable || node.isEditable || node.isScrollable
        if (actionable || label.isNotEmpty()) {
            val assignedRef = ref++
            nodeRefMap[assignedRef] = node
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
            val child = node.getChild(i) ?: continue
            ref = walkNode(child, out, ref)
        }
        return ref
    }

    fun executeAction(action: AgentAction, micConfirmed: Boolean = false): Boolean {
        val snapshot = lastSnapshot ?: captureTreeSnapshot()
        when (val verdict = TrustBoundary.evaluate(action, snapshot, micConfirmed)) {
            is TrustVerdict.Blocked -> {
                AgentRuntimeRegistry.appendLog(verdict.reason, "TrustBoundary", isLocal = true)
                return false
            }
            is TrustVerdict.RequiresMicConfirmation -> {
                AgentRuntimeRegistry.appendLog(verdict.reason, "TrustBoundary", isLocal = true)
                return false
            }
            TrustVerdict.Allowed -> Unit
        }

        return when (action) {
            is AgentAction.Tap -> dispatchTap(action.ref, snapshot)
            is AgentAction.SetText -> executeTextLadder(action.ref, action.text)
            is AgentAction.Scroll -> dispatchScroll(action.direction)
            AgentAction.Back -> performGlobalAction(GLOBAL_ACTION_BACK)
            is AgentAction.Wait -> true
            is AgentAction.Done -> {
                AgentRuntimeRegistry.setAgentActive(false)
                AgentRuntimeRegistry.appendLog("Done: ${action.summary}", "Agent", isLocal = true)
                true
            }
            is AgentAction.Ask -> {
                AgentRuntimeRegistry.appendLog("Ask: ${action.question}", "Agent", isLocal = false)
                true
            }
        }
    }

    private fun dispatchTap(ref: Int, snapshot: UiTreeSnapshot): Boolean {
        val node = snapshot.findByRef(ref) ?: return false
        val path = Path().apply {
            moveTo(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(gesture, null, null)
        AgentRuntimeRegistry.appendLog("Tap [$ref] ${node.label}", "Executor", isLocal = true)
        return ok
    }

    private fun executeTextLadder(ref: Int, text: String): Boolean {
        val target = nodeRefMap[ref] ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            AgentRuntimeRegistry.appendLog("SetText [$ref] via ACTION_SET_TEXT", "Executor", isLocal = true)
            return true
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("takeoff_input", text))
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        AgentRuntimeRegistry.appendLog(
            if (pasted) "SetText [$ref] via clipboard paste" else "SetText [$ref] failed",
            "Executor",
            isLocal = true,
        )
        return pasted
    }

    private fun dispatchScroll(direction: ScrollDirection): Boolean {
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
        val stroke = GestureDescription.StrokeDescription(path, 0L, 180L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun clearNodeRefs() {
        nodeRefMap.clear()
    }
}
