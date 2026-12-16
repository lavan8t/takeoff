package dev.takeoff.shared.agent

import dev.takeoff.shared.protocol.AgentAction
import kotlinx.serialization.Serializable

class StuckLoopDetector(private val threshold: Int = 3) {
    private var lastHash: Int? = null
    private var repeatCount: Int = 0

    fun record(treeSignatureHash: Int): Boolean {
        if (treeSignatureHash == lastHash) {
            repeatCount++
        } else {
            lastHash = treeSignatureHash
            repeatCount = 1
        }
        return repeatCount >= threshold
    }

    fun reset() {
        lastHash = null
        repeatCount = 0
    }
}

@Serializable
data class MacroKey(
    val packageName: String,
    val goalHash: Int,
    val screenSignature: Int,
)

class MacroCache {
    private val cache = mutableMapOf<MacroKey, List<AgentAction>>()

    fun get(key: MacroKey): List<AgentAction>? = cache[key]

    fun put(key: MacroKey, actions: List<AgentAction>) {
        if (actions.isNotEmpty()) {
            cache[key] = actions
        }
    }

    fun clear() = cache.clear()
}

class UndoStack {
    private val inverses = ArrayDeque<AgentAction>()

    fun push(inverse: AgentAction?) {
        if (inverse != null) {
            inverses.addLast(inverse)
        }
    }

    fun pop(): AgentAction? = if (inverses.isEmpty()) null else inverses.removeLast()

    fun clear() = inverses.clear()

    val size: Int get() = inverses.size
}

@Serializable
data class LatencyWaterfall(
    val speechStartMs: Long = 0L,
    val partialMs: Long = 0L,
    val intentMs: Long = 0L,
    val treeMs: Long = 0L,
    val planMs: Long = 0L,
    val gestureMs: Long = 0L,
    val settleMs: Long = 0L,
) {
    val timeToFirstActionMs: Long
        get() = if (gestureMs > speechStartMs && speechStartMs > 0L) gestureMs - speechStartMs else 0L

    val totalSettleMs: Long
        get() = if (settleMs > speechStartMs && speechStartMs > 0L) settleMs - speechStartMs else 0L
}
