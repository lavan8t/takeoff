package dev.takeoff.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AccentPreset(val label: String, val seedColor: Color) {
    DYNAMIC("Dynamic", Color(0xFF4F6DF5)),
    COBALT("Cobalt", Color(0xFF3A66F2)),
    EMERALD("Emerald", Color(0xFF1E8E64)),
    AMBER("Amber", Color(0xFFD97706)),
    CRIMSON("Crimson", Color(0xFFDC2626)),
    MONOCHROME("Monochrome", Color(0xFF52525B)),
}

@Immutable
data class TakeoffStatusColorRoles(
    val readyContainer: Color,
    val onReadyContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val blockedContainer: Color,
    val onBlockedContainer: Color,
    val localStepContainer: Color,
    val onLocalStepContainer: Color,
)

val LightTakeoffStatusColors = TakeoffStatusColorRoles(
    readyContainer = Color(0xFFD1FAE5),
    onReadyContainer = Color(0xFF064E3B),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    blockedContainer = Color(0xFFFEE2E2),
    onBlockedContainer = Color(0xFF7F1D1D),
    localStepContainer = Color(0xFFE0E7FF),
    onLocalStepContainer = Color(0xFF1E3A8A),
)

val DarkTakeoffStatusColors = TakeoffStatusColorRoles(
    readyContainer = Color(0xFF064E3B),
    onReadyContainer = Color(0xFFA7F3D0),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFDE68A),
    blockedContainer = Color(0xFF7F1D1D),
    onBlockedContainer = Color(0xFFFECACA),
    localStepContainer = Color(0xFF1E3A8A),
    onLocalStepContainer = Color(0xFFC7D2FE),
)

val LocalTakeoffStatusColors = staticCompositionLocalOf { LightTakeoffStatusColors }

val MaterialTheme.takeoffStatusColors: TakeoffStatusColorRoles
    @Composable
    @ReadOnlyComposable
    get() = LocalTakeoffStatusColors.current

val AmoledSurfaceElevated = Color(0xFF222428)
