package dev.takeoff.shared.protocol

import dev.takeoff.shared.tree.UiTreeSnapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

@Serializable
sealed interface AgentAction {
    @Serializable
    @SerialName("tap")
    data class Tap(val ref: Int) : AgentAction

    @Serializable
    @SerialName("tap_point")
    data class TapPoint(val xNorm: Int, val yNorm: Int, val label: String = "") : AgentAction

    @Serializable
    @SerialName("set_text")
    data class SetText(val ref: Int, val text: String) : AgentAction

    @Serializable
    @SerialName("scroll")
    data class Scroll(
        val direction: ScrollDirection,
        val toBoundary: Boolean = false,
    ) : AgentAction

    @Serializable
    @SerialName("back")
    data object Back : AgentAction

    @Serializable
    @SerialName("home")
    data object Home : AgentAction

    @Serializable
    @SerialName("open_app")
    data class OpenApp(val query: String) : AgentAction

    @Serializable
    @SerialName("wait")
    data class Wait(val durationMs: Long = 200L) : AgentAction

    @Serializable
    @SerialName("done")
    data class Done(val summary: String) : AgentAction

    @Serializable
    @SerialName("ask")
    data class Ask(val question: String) : AgentAction
}

@Serializable
data class ConditionalBranch(
    val expectedLabelContains: String,
    val action: AgentAction,
)

@Serializable
data class ConditionalDecision(
    val primary: AgentAction,
    val branches: List<ConditionalBranch> = emptyList(),
    val fallback: AgentAction = AgentAction.Wait(250L),
) {
    fun resolve(settledTree: UiTreeSnapshot): AgentAction {
        for (branch in branches) {
            val needle = branch.expectedLabelContains.lowercase()
            if (needle.isNotEmpty() && settledTree.nodes.any { it.label.lowercase().contains(needle) }) {
                return branch.action
            }
        }
        return fallback
    }
}

sealed interface TrustVerdict {
    data object Allowed : TrustVerdict
    data class RequiresMicConfirmation(val reason: String) : TrustVerdict
    data class Blocked(val reason: String) : TrustVerdict
}

object TrustBoundary {
    val BLOCKED_SYSTEM_PACKAGES = setOf(
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.securitycenter",
    )

    private val IRREVERSIBLE_KEYWORDS = setOf(
        "send",
        "pay",
        "purchase",
        "buy",
        "delete",
        "remove",
        "erase",
        "submit",
        "confirm",
        "transfer",
        "uninstall",
        "allow",
        "grant",
        "checkout",
    )

    fun evaluate(
        action: AgentAction,
        snapshot: UiTreeSnapshot,
        micConfirmed: Boolean,
    ): TrustVerdict {
        val isEscapeOrReport = action is AgentAction.Back ||
            action is AgentAction.Home ||
            action is AgentAction.Done ||
            action is AgentAction.Ask
        if (snapshot.packageName in BLOCKED_SYSTEM_PACKAGES && !isEscapeOrReport) {
            return TrustVerdict.Blocked("System security or permission package ${snapshot.packageName} requires manual user control")
        }

        if (action is AgentAction.Tap) {
            val target = snapshot.findByRef(action.ref)
                ?: return TrustVerdict.Blocked("Target ref ${action.ref} not found in current tree")
            val combined = "${target.label} ${target.viewId.substringAfterLast('/')}"
            val tokens = combined.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotEmpty() }
            val matched = tokens.firstOrNull { it in IRREVERSIBLE_KEYWORDS }
            if (matched != null && !micConfirmed) {
                val displayName = target.label.ifEmpty { target.viewId.substringAfterLast('/') }
                return TrustVerdict.RequiresMicConfirmation(
                    "Irreversible action \"$matched\" on \"$displayName\" requires explicit voice confirmation"
                )
            }
        }
        if (action is AgentAction.TapPoint) {
            val tokens = action.label.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotEmpty() }
            val matched = tokens.firstOrNull { it in IRREVERSIBLE_KEYWORDS }
            if (matched != null && !micConfirmed) {
                return TrustVerdict.RequiresMicConfirmation(
                    "Irreversible action \"$matched\" on \"${action.label}\" requires explicit voice confirmation"
                )
            }
        }
        return TrustVerdict.Allowed
    }

    fun inverseOf(action: AgentAction, previousText: String = ""): AgentAction? {
        return when (action) {
            is AgentAction.Tap,
            is AgentAction.TapPoint,
            is AgentAction.OpenApp -> AgentAction.Back
            is AgentAction.SetText -> AgentAction.SetText(action.ref, previousText)
            is AgentAction.Scroll -> when (action.direction) {
                ScrollDirection.UP -> AgentAction.Scroll(ScrollDirection.DOWN)
                ScrollDirection.DOWN -> AgentAction.Scroll(ScrollDirection.UP)
                ScrollDirection.LEFT -> AgentAction.Scroll(ScrollDirection.RIGHT)
                ScrollDirection.RIGHT -> AgentAction.Scroll(ScrollDirection.LEFT)
            }
            AgentAction.Back,
            AgentAction.Home,
            is AgentAction.Wait,
            is AgentAction.Done,
            is AgentAction.Ask -> null
        }
    }
}
