package dev.talon.shared

import dev.talon.shared.protocol.AgentAction
import dev.talon.shared.protocol.ConditionalBranch
import dev.talon.shared.protocol.ConditionalDecision
import dev.talon.shared.protocol.ScrollDirection
import dev.talon.shared.protocol.TrustBoundary
import dev.talon.shared.protocol.TrustVerdict
import dev.talon.shared.tree.UiBounds
import dev.talon.shared.tree.UiNode
import dev.talon.shared.tree.UiTreeSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TrustBoundaryTest {
    private fun snapshot(pkg: String = "com.whatsapp", label: String = "Send"): UiTreeSnapshot {
        return UiTreeSnapshot(
            packageName = pkg,
            nodes = listOf(
                UiNode(
                    ref = 1,
                    role = "Button",
                    label = label,
                    bounds = UiBounds(10, 10, 110, 60),
                    clickable = true,
                )
            ),
        )
    }

    @Test
    fun blocksPermissionControllerPackage() {
        val verdict = TrustBoundary.evaluate(
            action = AgentAction.Tap(1),
            snapshot = snapshot(pkg = "com.android.permissioncontroller", label = "Allow"),
            micConfirmed = true,
        )
        assertIs<TrustVerdict.Blocked>(verdict)
    }

    @Test
    fun requiresMicConfirmationForIrreversibleTap() {
        val snap = snapshot(label = "Send message")
        val unconfirmed = TrustBoundary.evaluate(AgentAction.Tap(1), snap, micConfirmed = false)
        assertIs<TrustVerdict.RequiresMicConfirmation>(unconfirmed)

        val confirmed = TrustBoundary.evaluate(AgentAction.Tap(1), snap, micConfirmed = true)
        assertIs<TrustVerdict.Allowed>(confirmed)
    }

    @Test
    fun resolvesConditionalBranchAndComputesInverse() {
        val decision = ConditionalDecision(
            primary = AgentAction.Tap(1),
            branches = listOf(
                ConditionalBranch("Confirm", AgentAction.Tap(1)),
            ),
            fallback = AgentAction.Scroll(ScrollDirection.DOWN),
        )
        assertEquals(AgentAction.Tap(1), decision.resolve(snapshot(label = "Confirm order")))
        assertEquals(AgentAction.Scroll(ScrollDirection.DOWN), decision.resolve(snapshot(label = "Inbox")))
        assertEquals(AgentAction.Back, TrustBoundary.inverseOf(AgentAction.Tap(1)))
    }
}
