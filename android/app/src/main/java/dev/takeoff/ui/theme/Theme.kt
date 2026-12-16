package dev.takeoff.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import dev.takeoff.ui.components.LocalTakeoffHaptics
import dev.takeoff.ui.components.TakeoffHaptics

val TakeoffExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.r4),
    small = RoundedCornerShape(Radii.r8),
    medium = RoundedCornerShape(Radii.r12),
    large = RoundedCornerShape(Radii.r16),
    extraLarge = RoundedCornerShape(Radii.r28),
)

val TakeoffMotionScheme: MotionScheme = MotionScheme.expressive()

object TakeoffMotion {
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    const val DurationEmphasized = 500
    const val DurationEmphasizedDecelerate = 400
    const val DurationEmphasizedAccelerate = 200

    fun <T> emphasized(durationMillis: Int = DurationEmphasized): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedEasing)

    fun <T> emphasizedEnter(durationMillis: Int = DurationEmphasizedDecelerate): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedDecelerateEasing)

    fun <T> emphasizedExit(durationMillis: Int = DurationEmphasizedAccelerate): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedAccelerateEasing)

    fun <T> spatial(): FiniteAnimationSpec<T> = TakeoffMotionScheme.defaultSpatialSpec()
    fun <T> fastSpatial(): FiniteAnimationSpec<T> = TakeoffMotionScheme.fastSpatialSpec()
    fun <T> slowSpatial(): FiniteAnimationSpec<T> = TakeoffMotionScheme.slowSpatialSpec()
    fun <T> effects(): FiniteAnimationSpec<T> = TakeoffMotionScheme.defaultEffectsSpec()
    fun <T> fastEffects(): FiniteAnimationSpec<T> = TakeoffMotionScheme.fastEffectsSpec()
    fun <T> slowEffects(): FiniteAnimationSpec<T> = TakeoffMotionScheme.slowEffectsSpec()

    fun <T> spatialOrSnap(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spatial()

    fun <T> effectsOrSnap(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else effects()

    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> playful(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    @Composable
    fun rememberReducedMotion(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }.getOrDefault(false)
        }
    }
}

val LocalAppIsDark = staticCompositionLocalOf { false }

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

private fun ColorScheme.applyAmoledSurface(isDark: Boolean, usePureBlack: Boolean): ColorScheme {
    if (!isDark || !usePureBlack) return this
    return copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0D0E11),
        surfaceContainer = Color(0xFF14161A),
        surfaceContainerHigh = Color(0xFF1C1E22),
        surfaceContainerHighest = AmoledSurfaceElevated,
        surfaceTint = Color.Transparent,
    )
}

@Composable
fun TakeoffTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.DYNAMIC,
    usePureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val baseScheme = remember(context, accentPreset, isDark) {
        Monet.buildColorScheme(context, accentPreset, isDark)
    }
    val colorScheme = remember(baseScheme, isDark, usePureBlack) {
        baseScheme.applyAmoledSurface(isDark, usePureBlack)
    }

    val statusColors = if (isDark) DarkTakeoffStatusColors else LightTakeoffStatusColors
    val haptics = TakeoffHaptics.rememberTakeoffHaptics()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(
        LocalTakeoffHaptics provides haptics,
        LocalAppFontFamily provides GoogleSansFlexFont,
        LocalTakeoffTextStyles provides TakeoffTextStyles(),
        LocalTakeoffStatusColors provides statusColors,
        LocalAppIsDark provides isDark,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TakeoffDefaultTypography,
            shapes = TakeoffExpressiveShapes,
            motionScheme = TakeoffMotionScheme,
            content = content,
        )
    }
}
