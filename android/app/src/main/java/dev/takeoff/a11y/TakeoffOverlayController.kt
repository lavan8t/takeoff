package dev.takeoff.a11y

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.takeoff.TakeoffApplication
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.ui.components.FloatingAgentOverlay
import dev.takeoff.ui.theme.AccentPreset
import dev.takeoff.ui.theme.TakeoffTheme
import dev.takeoff.ui.theme.ThemeMode
import kotlin.math.abs

private class OverlayTreeOwners : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onAttach() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDetach() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
    }
}

/**
 * Centered, responsive Material 3 Expressive TYPE_ACCESSIBILITY_OVERLAY floating window.
 * Renders via ComposeView using TakeoffTheme (Monet + Google Sans Flex) and live user transcripts.
 */
class TakeoffOverlayController(
    private val context: Context,
    private val onStopClicked: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var containerView: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var treeOwners: OverlayTreeOwners? = null
    private var defaultTopOffsetPx: Int = 0
    private var userDragged: Boolean = false

    fun show() {
        if (containerView != null) return

        val density = context.resources.displayMetrics.density
        val topOffsetPx = (28f * density).toInt()
        defaultTopOffsetPx = topOffsetPx
        userDragged = false
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = OVERLAY_WINDOW_TITLE
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = topOffsetPx
        }

        val owners = OverlayTreeOwners()
        val prefs = (context.applicationContext as? TakeoffApplication)?.preferences

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val themeMode = if (prefs != null) {
                    prefs.themeMode.collectAsState().value
                } else {
                    ThemeMode.SYSTEM
                }
                val accentPreset = if (prefs != null) {
                    prefs.accentPreset.collectAsState().value
                } else {
                    AccentPreset.DYNAMIC
                }
                val usePureBlack = if (prefs != null) {
                    prefs.usePureBlack.collectAsState().value
                } else {
                    false
                }

                val statusText by AgentRuntimeRegistry.statusText.collectAsState()
                val userTranscript by AgentRuntimeRegistry.liveUserTranscript.collectAsState()
                val modelTranscript by AgentRuntimeRegistry.liveModelTranscript.collectAsState()

                TakeoffTheme(
                    themeMode = themeMode,
                    accentPreset = accentPreset,
                    usePureBlack = usePureBlack,
                ) {
                    FloatingAgentOverlay(
                        statusText = statusText,
                        userTranscript = userTranscript,
                        modelTranscript = modelTranscript,
                        onStopClick = onStopClicked,
                    )
                }
            }
        }

        val wrapper = object : FrameLayout(context) {
            private var startX = 0
            private var startY = 0
            private var downRawX = 0f
            private var downRawY = 0f
            private var dragging = false

            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        downRawX = ev.rawX
                        downRawY = ev.rawY
                        dragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = abs(ev.rawX - downRawX)
                        val dy = abs(ev.rawY - downRawY)
                        if (dx > touchSlop || dy > touchSlop) {
                            dragging = true
                            return true
                        }
                    }
                }
                return false
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_MOVE -> {
                        if (dragging) {
                            userDragged = true
                            params.x = startX + (event.rawX - downRawX).toInt()
                            params.y = (startY + (event.rawY - downRawY).toInt()).coerceAtLeast(0)
                            runCatching { windowManager.updateViewLayout(this, params) }
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (dragging) {
                            dragging = false
                            return true
                        }
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        wrapper.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        wrapper.setViewTreeLifecycleOwner(owners)
        wrapper.setViewTreeViewModelStoreOwner(owners)
        wrapper.setViewTreeSavedStateRegistryOwner(owners)
        wrapper.addView(composeView)

        owners.onAttach()
        runCatching {
            windowManager.addView(wrapper, params)
            containerView = wrapper
            layoutParams = params
            treeOwners = owners
        }.onFailure {
            owners.onDetach()
        }
    }

    fun setTouchPassthrough(passthrough: Boolean) {
        val view = containerView ?: return
        val params = layoutParams ?: return
        if (passthrough) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            view.visibility = View.INVISIBLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            view.visibility = View.VISIBLE
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    fun avoidBoundsIfNeeded(nodes: List<UiNode>, foregroundPkg: String, selfPkg: String) {
        if (userDragged) return
        val view = containerView ?: return
        val params = layoutParams ?: return
        if (foregroundPkg.isEmpty() || foregroundPkg == selfPkg) return
        if (view.width <= 0 || view.height <= 0) return

        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val defaultTopRect = Rect(
            loc[0],
            defaultTopOffsetPx,
            loc[0] + view.width,
            defaultTopOffsetPx + view.height,
        )

        val overlappingTopControls = nodes.filter { node ->
            node.isActionable &&
                node.bounds.top < (context.resources.displayMetrics.heightPixels * 0.35f) &&
                Rect.intersects(
                    defaultTopRect,
                    Rect(node.bounds.left, node.bounds.top, node.bounds.right, node.bounds.bottom),
                )
        }

        val dm = context.resources.displayMetrics
        val targetY = if (overlappingTopControls.isNotEmpty()) {
            // Move pill safely near bottom-center above navigation bar so top search/toolbars stay clear.
            (dm.heightPixels - view.height - (112f * dm.density).toInt()).coerceAtLeast(defaultTopOffsetPx)
        } else {
            defaultTopOffsetPx
        }
        if (params.y != targetY) {
            params.y = targetY
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    fun hide() {
        val view = containerView ?: return
        containerView = null
        layoutParams = null
        runCatching { windowManager.removeViewImmediate(view) }
        treeOwners?.onDetach()
        treeOwners = null
    }

    companion object {
        const val OVERLAY_WINDOW_TITLE = "TakeoffOverlay"
    }
}
