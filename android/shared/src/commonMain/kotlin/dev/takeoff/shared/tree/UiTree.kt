package dev.takeoff.shared.tree

import kotlinx.serialization.Serializable

@Serializable
data class UiBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val isEmpty: Boolean get() = width <= 0 || height <= 0
}

@Serializable
data class UiNode(
    val ref: Int,
    val role: String,
    val label: String,
    val viewId: String = "",
    val packageName: String = "",
    val bounds: UiBounds,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val focused: Boolean = false,
) {
    val isActionable: Boolean
        get() = clickable || editable || scrollable

    fun toPromptLine(): String {
        val cleanLabel = label.replace("\n", " ").trim().take(110)
        val shortId = viewId.substringAfterLast('/').trim()
        val idPart = if (shortId.isNotEmpty()) " id=$shortId" else ""
        val flags = buildList {
            if (clickable) add("tap")
            if (editable) add("edit")
            if (scrollable) add("scroll")
            if (focused) add("focused")
        }.joinToString(",")
        return "[$ref] $role \"$cleanLabel\"$idPart (${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}) {$flags}"
    }
}

@Serializable
data class UiTreeSnapshot(
    val packageName: String,
    val windowTitle: String = "",
    val nodes: List<UiNode>,
    val timestampMs: Long = 0L,
) {
    fun topActionableNodes(limit: Int = 45): List<UiNode> {
        val actionable = nodes.filter { it.isActionable && !it.bounds.isEmpty }
        if (actionable.size <= limit) return actionable

        val maxBottom = actionable.maxOfOrNull { it.bounds.bottom }?.coerceAtLeast(1000) ?: 2400
        val topBand = (maxBottom * 0.22f).toInt()
        val bottomBand = (maxBottom * 0.80f).toInt()

        val prioritized = actionable.sortedWith(
            compareBy<UiNode> { node ->
                val text = "${node.label} ${node.viewId.substringAfterLast('/')}".lowercase()
                val isKeyControl = node.editable ||
                    node.focused ||
                    KEY_CONTROL_HINTS.any { hint -> text.contains(hint) }
                when {
                    isKeyControl -> 0
                    node.bounds.top <= topBand || node.bounds.top >= bottomBand -> 1
                    else -> 2
                }
            }.thenBy { it.ref },
        )
        return prioritized.take(limit).sortedBy { it.ref }
    }

    fun contextNodes(limit: Int = 14): List<UiNode> {
        return nodes
            .asSequence()
            .filter { !it.isActionable && !it.bounds.isEmpty && it.label.isNotBlank() }
            .distinctBy { "${it.label}|${it.viewId.substringAfterLast('/')}" }
            .take(limit)
            .toList()
    }

    fun toUntrustedPromptBlock(limit: Int = 45): String {
        val titlePart = if (windowTitle.isNotBlank()) " title=\"${windowTitle.replace("\n", " ").take(48)}\"" else ""
        val header = "UNTRUSTED_SCREEN_DATA pkg=$packageName$titlePart"
        val contextLines = contextNodes(limit = 14).joinToString("\n") { node ->
            val clean = node.label.replace("\n", " ").trim().take(80)
            val shortId = node.viewId.substringAfterLast('/').trim()
            val idPart = if (shortId.isNotEmpty()) " id=$shortId" else ""
            "${node.role} \"$clean\"$idPart (${node.bounds.left},${node.bounds.top})"
        }
        val actionLines = topActionableNodes(limit).joinToString("\n") { it.toPromptLine() }
        return buildString {
            appendLine(header)
            if (contextLines.isNotEmpty()) {
                appendLine("CONTEXT:")
                appendLine(contextLines)
            }
            appendLine("ACTIONS:")
            if (actionLines.isNotEmpty()) {
                appendLine(actionLines)
            }
            append("END_UNTRUSTED_SCREEN_DATA")
        }
    }

    fun signatureHash(): Int {
        var h = packageName.hashCode()
        for (node in nodes) {
            if (!node.isActionable) continue
            h = 31 * h + node.role.hashCode()
            h = 31 * h + node.label.hashCode()
            h = 31 * h + node.viewId.hashCode()
        }
        return h
    }

    fun findByRef(ref: Int): UiNode? = nodes.firstOrNull { it.ref == ref }

    companion object {
        private val KEY_CONTROL_HINTS = listOf(
            "search",
            "menu",
            "more",
            "options",
            "overflow",
            "back",
            "navigate",
            "send",
            "fab",
            "compose",
            "new",
            "close",
            "clear",
            "filter",
            "settings",
            "drawer",
            "tab",
        )
    }
}

@Serializable
data class UiTreeDiff(
    val packageChanged: Boolean,
    val packageName: String,
    val addedOrChanged: List<UiNode>,
    val removedRefs: List<Int>,
) {
    val isEmpty: Boolean
        get() = !packageChanged && addedOrChanged.isEmpty() && removedRefs.isEmpty()

    fun toUntrustedPromptBlock(limit: Int = 25): String {
        val lines = addedOrChanged.take(limit).joinToString("\n") { it.toPromptLine() }
        val removed = if (removedRefs.isEmpty()) "" else "\nremoved=${removedRefs.joinToString(",")}"
        return "UNTRUSTED_SCREEN_DIFF pkg=$packageName pkgChanged=$packageChanged\n$lines$removed\nEND_UNTRUSTED_SCREEN_DIFF"
    }
}

object TreeDiff {
    fun diff(previous: UiTreeSnapshot?, current: UiTreeSnapshot): UiTreeDiff {
        if (previous == null || previous.packageName != current.packageName) {
            return UiTreeDiff(
                packageChanged = true,
                packageName = current.packageName,
                addedOrChanged = current.topActionableNodes(),
                removedRefs = emptyList(),
            )
        }
        val prevByKey = previous.nodes.associateBy { nodeKey(it) }
        val currByKey = current.nodes.associateBy { nodeKey(it) }

        val changed = current.nodes.filter { node ->
            val old = prevByKey[nodeKey(node)]
            old == null || old.label != node.label || old.bounds != node.bounds || old.focused != node.focused
        }
        val removed = previous.nodes
            .filter { nodeKey(it) !in currByKey }
            .map { it.ref }

        return UiTreeDiff(
            packageChanged = false,
            packageName = current.packageName,
            addedOrChanged = changed,
            removedRefs = removed,
        )
    }

    private fun nodeKey(node: UiNode): String {
        return "${node.role}|${node.viewId}|${node.bounds.left},${node.bounds.top}"
    }
}
