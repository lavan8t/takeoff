package dev.takeoff.shared

import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ConditionalBranch
import dev.takeoff.shared.protocol.ConditionalDecision
import dev.takeoff.shared.protocol.ScrollDirection
import dev.takeoff.shared.protocol.TrustBoundary
import dev.takeoff.shared.protocol.TrustVerdict
import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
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

        val idOnlySnap = UiTreeSnapshot(
            packageName = "com.whatsapp",
            nodes = listOf(
                UiNode(
                    ref = 1,
                    role = "ImageButton",
                    label = "",
                    viewId = "com.whatsapp:id/send",
                    bounds = UiBounds(10, 10, 110, 60),
                    clickable = true,
                ),
            ),
        )
        assertIs<TrustVerdict.RequiresMicConfirmation>(
            TrustBoundary.evaluate(AgentAction.Tap(1), idOnlySnap, micConfirmed = false),
        )
        assertIs<TrustVerdict.RequiresMicConfirmation>(
            TrustBoundary.evaluate(AgentAction.TapPoint(900, 900, "Send message"), idOnlySnap, micConfirmed = false),
        )
        assertIs<TrustVerdict.Allowed>(
            TrustBoundary.evaluate(AgentAction.TapPoint(900, 100, "Search icon"), idOnlySnap, micConfirmed = false),
        )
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
        assertEquals(AgentAction.Back, TrustBoundary.inverseOf(AgentAction.OpenApp("Settings")))
        assertIs<TrustVerdict.Allowed>(
            TrustBoundary.evaluate(
                action = AgentAction.Home,
                snapshot = snapshot(pkg = "com.android.permissioncontroller", label = "Allow"),
                micConfirmed = false,
            ),
        )
    }
}
