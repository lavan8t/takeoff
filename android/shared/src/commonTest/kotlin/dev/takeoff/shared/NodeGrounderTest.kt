package dev.takeoff.shared

import dev.takeoff.shared.grounding.GroundingResult
import dev.takeoff.shared.grounding.NodeGrounder
import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class NodeGrounderTest {
    @Test
    fun groundsClearTargetLocally() {
        val snap = UiTreeSnapshot(
            packageName = "com.android.settings",
            nodes = listOf(
                UiNode(1, "Text", "Network and internet", bounds = UiBounds(0, 0, 500, 100), clickable = true),
                UiNode(2, "Text", "Bluetooth and devices", bounds = UiBounds(0, 100, 500, 200), clickable = true),
                UiNode(3, "Text", "Display brightness", bounds = UiBounds(0, 200, 500, 300), clickable = true),
            ),
        )
        val result = NodeGrounder.ground("open bluetooth devices", snap)
        val confident = assertIs<GroundingResult.Confident>(result)
        assertEquals(2, confident.target.node.ref)
    }

    @Test
    fun flagsAmbiguousTargetsForDecisionsEscalation() {
        val snap = UiTreeSnapshot(
            packageName = "com.example.shop",
            nodes = listOf(
                UiNode(1, "Button", "Continue checkout", bounds = UiBounds(0, 0, 300, 80), clickable = true),
                UiNode(2, "Button", "Continue shopping", bounds = UiBounds(0, 100, 300, 180), clickable = true),
            ),
        )
        val result = NodeGrounder.ground("continue", snap)
        assertIs<GroundingResult.Ambiguous>(result)
    }
}
