package dev.takeoff.a11y

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Lightweight TYPE_ACCESSIBILITY_OVERLAY floating pill showing live status and an instant Stop control.
 * Requires no SYSTEM_ALERT_WINDOW permission because it runs inside TakeoffAccessibilityService.
 */
class TakeoffOverlayController(
    private val context: Context,
    private val onStopClicked: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var statusView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun show(statusText: String) {
        if (rootView != null) {
            updateStatus(statusText)
            return
        }

        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(0xEE1A1C20.toInt())
            setStroke(dp(1), 0x44FFFFFF)
        }

        val stopBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(0xFFBA1A1A.toInt())
        }

        val statusLabel = TextView(context).apply {
            text = statusText
            setTextColor(0xFFF2F2F7.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            setPadding(dp(4), 0, dp(10), 0)
        }

        val stopButton = TextView(context).apply {
            text = "STOP"
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = stopBg
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { onStopClicked() }
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            elevation = dp(6).toFloat()
            setPadding(dp(12), dp(6), dp(8), dp(6))
            addView(statusLabel)
            addView(stopButton)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(16)
            y = dp(48)
        }

        attachDragListener(container, params)

        runCatching {
            windowManager.addView(container, params)
            rootView = container
            statusView = statusLabel
            layoutParams = params
        }
    }

    fun updateStatus(statusText: String) {
        statusView?.text = statusText
    }

    fun hide() {
        val view = rootView ?: return
        runCatching { windowManager.removeView(view) }
        rootView = null
        statusView = null
        layoutParams = null
    }

    private fun attachDragListener(view: View, params: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        dragging = true
                        params.x = startX + dx
                        params.y = startY + dy
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    dragging
                }
                else -> dragging
            }
        }
    }
}
