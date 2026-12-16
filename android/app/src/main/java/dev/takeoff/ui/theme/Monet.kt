@file:SuppressLint("RestrictedApi")

package dev.takeoff.ui.theme

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeVibrant

object Monet {
    fun buildColorScheme(
        context: Context,
        preset: AccentPreset,
        isDark: Boolean,
    ): ColorScheme {
        if (preset == AccentPreset.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        return schemeFromSeed(
            seed = preset.seedColor,
            isDark = isDark,
            isMonochrome = preset == AccentPreset.MONOCHROME,
        )
    }

    @SuppressLint("RestrictedApi")
    fun schemeFromSeed(seed: Color, isDark: Boolean, isMonochrome: Boolean = false): ColorScheme {
        val hct = Hct.fromInt(seed.toArgb())
        val scheme = if (isMonochrome) {
            SchemeMonochrome(hct, isDark, 0.0)
        } else {
            SchemeVibrant(hct, isDark, 0.0)
        }
        val roles = MaterialDynamicColors()

        fun role(pick: MaterialDynamicColors.() -> DynamicColor): Color =
            Color(roles.pick().getArgb(scheme))

        val base = if (isDark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = role { primary() },
            onPrimary = role { onPrimary() },
            primaryContainer = role { primaryContainer() },
            onPrimaryContainer = role { onPrimaryContainer() },
            inversePrimary = role { inversePrimary() },
            secondary = role { secondary() },
            onSecondary = role { onSecondary() },
            secondaryContainer = role { secondaryContainer() },
            onSecondaryContainer = role { onSecondaryContainer() },
            tertiary = role { tertiary() },
            onTertiary = role { onTertiary() },
            tertiaryContainer = role { tertiaryContainer() },
            onTertiaryContainer = role { onTertiaryContainer() },
            background = role { background() },
            onBackground = role { onBackground() },
            surface = role { surface() },
            onSurface = role { onSurface() },
            surfaceDim = role { surfaceDim() },
            surfaceBright = role { surfaceBright() },
            surfaceContainerLowest = role { surfaceContainerLowest() },
            surfaceContainerLow = role { surfaceContainerLow() },
            surfaceContainer = role { surfaceContainer() },
            surfaceContainerHigh = role { surfaceContainerHigh() },
            surfaceContainerHighest = role { surfaceContainerHighest() },
            surfaceVariant = role { surfaceVariant() },
            onSurfaceVariant = role { onSurfaceVariant() },
            outline = role { outline() },
            outlineVariant = role { outlineVariant() },
            inverseSurface = role { inverseSurface() },
            inverseOnSurface = role { inverseOnSurface() },
            error = role { error() },
            onError = role { onError() },
            errorContainer = role { errorContainer() },
            onErrorContainer = role { onErrorContainer() },
            surfaceTint = role { surfaceTint() },
            scrim = role { scrim() },
        )
    }
}
