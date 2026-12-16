package dev.talon.shared

import dev.talon.shared.agent.LatencyWaterfall
import dev.talon.shared.agent.MacroCache
import dev.talon.shared.agent.MacroKey
import dev.talon.shared.agent.StuckLoopDetector
import dev.talon.shared.agent.UndoStack
import dev.talon.shared.protocol.AgentAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AgentLoopTest {
    @Test
    fun detectsStuckLoopAfterThreeIdenticalHashes() {
        val detector = StuckLoopDetector(threshold = 3)
        assertFalse(detector.record(42))
        assertFalse(detector.record(42))
        assertTrue(detector.record(42))
        assertFalse(detector.record(99))
    }

    @Test
    fun macroCacheAndUndoStackRoundTrip() {
        val cache = MacroCache()
        val key = MacroKey("com.app", goalHash = 10, screenSignature = 20)
        cache.put(key, listOf(AgentAction.Tap(3)))
        assertEquals(listOf(AgentAction.Tap(3)), cache.get(key))

        val undo = UndoStack()
        undo.push(AgentAction.Back)
        assertEquals(AgentAction.Back, undo.pop())
        assertEquals(0, undo.size)

        val waterfall = LatencyWaterfall(speechStartMs = 1000L, gestureMs = 1220L, settleMs = 1480L)
        assertEquals(220L, waterfall.timeToFirstActionMs)
        assertEquals(480L, waterfall.totalSettleMs)
    }
}
