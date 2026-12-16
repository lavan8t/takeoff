package dev.takeoff.ui.animation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import dev.takeoff.ui.theme.TakeoffMotion

/**
 * Horizontal navigation transitions and 1:1 predictive back gestures
 * backed by Material 3 Expressive MotionScheme specs.
 */
object TakeoffPageTransitions {
    private const val ENTER_DURATION_MS = 280
    private const val EXIT_DURATION_MS = 160

    /** Right-to-left push: incoming enters from +100% on top, outgoing shifts left -1/3. */
    fun <T> push(): AnimatedContentTransitionScope<T>.() -> ContentTransform = {
        val spec = TakeoffMotion.spatial<IntOffset>()
        ContentTransform(
            targetContentEnter = slideInHorizontally(animationSpec = spec) { it },
            initialContentExit = slideOutHorizontally(animationSpec = spec) { -it / 3 },
            targetContentZIndex = 1f,
        )
    }

    /** Natural pop: previous screen enters from -1/3 parallax, top screen slides out +100%. */
    fun <T> pushPop(): AnimatedContentTransitionScope<T>.() -> ContentTransform = {
        val spec = TakeoffMotion.fastSpatial<IntOffset>()
        slideInHorizontally(animationSpec = spec) { -it / 3 } togetherWith
            slideOutHorizontally(animationSpec = spec) { it }
    }

    /** Linear 1:1 tracking for Navigation 3 predictive back gestures. */
    fun <T> predictivePop(): AnimatedContentTransitionScope<T>.() -> ContentTransform = {
        val spec = tween<IntOffset>(durationMillis = EXIT_DURATION_MS, easing = LinearEasing)
        slideInHorizontally(animationSpec = spec) { -it / 3 } togetherWith
            slideOutHorizontally(animationSpec = spec) { it }
    }

    fun <T> fade(): AnimatedContentTransitionScope<T>.() -> ContentTransform = {
        fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = TakeoffMotion.EmphasizedDecelerateEasing)) togetherWith
            fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = TakeoffMotion.EmphasizedAccelerateEasing))
    }
}
