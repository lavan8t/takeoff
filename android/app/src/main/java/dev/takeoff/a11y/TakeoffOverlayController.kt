package dev.takeoff.a11y

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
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
    private var treeOwners: OverlayTreeOwners? = null

    fun show() {
        if (containerView != null) return

        val density = context.resources.displayMetrics.density
        val topOffsetPx = (28f * density).toInt()
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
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

        wrapper.setViewTreeLifecycleOwner(owners)
        wrapper.setViewTreeViewModelStoreOwner(owners)
        wrapper.setViewTreeSavedStateRegistryOwner(owners)
        wrapper.addView(composeView)

        owners.onAttach()
        runCatching {
            windowManager.addView(wrapper, params)
            containerView = wrapper
            treeOwners = owners
        }.onFailure {
            owners.onDetach()
        }
    }

    fun hide() {
        val view = containerView ?: return
        containerView = null
        runCatching { windowManager.removeViewImmediate(view) }
        treeOwners?.onDetach()
        treeOwners = null
    }
}
