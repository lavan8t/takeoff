package dev.takeoff.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.takeoff.a11y.InstalledAppsHelper
import dev.takeoff.ui.components.HapticTier
import dev.takeoff.ui.components.TakeoffAppBarTitle
import dev.takeoff.ui.components.TakeoffBackButton
import dev.takeoff.ui.components.rememberTactileInteractionSource
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
import dev.takeoff.ui.theme.TakeoffMotion
import dev.takeoff.ui.theme.getGroupedItemShape

private data class SetupStep(
    val title: String,
    val subtitle: String,
    val completed: Boolean,
    val actionLabel: String,
    val onAction: () -> Unit,
)

@Composable
fun SetupScreen(
    serviceConnected: Boolean,
    micGranted: Boolean,
    notificationsGranted: Boolean,
    hasApiKey: Boolean,
    fastCaptureActive: Boolean,
    onRequestFastCapture: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var batteryExempted by remember { mutableStateOf(InstalledAppsHelper.isIgnoringBatteryOptimizations(context)) }
    var overlayGranted by remember { mutableStateOf(InstalledAppsHelper.hasOverlayPermission(context)) }
    var indexedAppCount by remember { mutableIntStateOf(InstalledAppsHelper.queryLaunchableApps(context).size) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempted = InstalledAppsHelper.isIgnoringBatteryOptimizations(context)
                overlayGranted = InstalledAppsHelper.hasOverlayPermission(context)
                indexedAppCount = InstalledAppsHelper.queryLaunchableApps(context).size
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val steps = buildList {
        add(
            SetupStep(
                title = "Accessibility Service",
                subtitle = "Reads UI tree diffs and dispatches local gestures",
                completed = serviceConnected,
                actionLabel = if (serviceConnected) "Enabled" else "Enable",
                onAction = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            ),
        )
        add(
            SetupStep(
                title = "Fast Hardware Capture",
                subtitle = "Persistent downscaled MediaProjection VirtualDisplay eliminates screenshot lag",
                completed = fastCaptureActive,
                actionLabel = if (fastCaptureActive) "Active" else "Enable",
                onAction = onRequestFastCapture,
            ),
        )
        add(
            SetupStep(
                title = "Microphone Access",
                subtitle = "Streams voice only on explicit push to talk trigger",
                completed = micGranted,
                actionLabel = if (micGranted) "Granted" else "Grant",
                onAction = onRequestMic,
            ),
        )
        add(
            SetupStep(
                title = "Display Over Other Apps",
                subtitle = "Allows launching any installed app reliably from the background on Android 14 to 16",
                completed = overlayGranted,
                actionLabel = if (overlayGranted) "Allowed" else "Allow",
                onAction = { InstalledAppsHelper.openOverlayPermissionSettings(context) },
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(
                SetupStep(
                    title = "Notifications",
                    subtitle = "Keeps the foreground microphone service active across apps",
                    completed = notificationsGranted,
                    actionLabel = if (notificationsGranted) "Allowed" else "Allow",
                    onAction = onRequestNotifications,
                ),
            )
        }
        add(
            SetupStep(
                title = "Gemini API Key",
                subtitle = "Stored on device using Android Keystore encryption",
                completed = hasApiKey,
                actionLabel = if (hasApiKey) "Saved" else "Add Key",
                onAction = onOpenSettings,
            ),
        )
        add(
            SetupStep(
                title = "Battery Exemption",
                subtitle = "Set Unrestricted battery so voice and accessibility stay alive",
                completed = batteryExempted,
                actionLabel = if (batteryExempted) "Unrestricted" else "Allow",
                onAction = { InstalledAppsHelper.openBatteryOptimizationSettings(context) },
            ),
        )
        add(
            SetupStep(
                title = "Background Pop up & Autostart",
                subtitle = "Enable Autostart and Display pop up windows while running in the background in App Info",
                completed = false,
                actionLabel = "Open",
                onAction = { InstalledAppsHelper.openOemBackgroundLaunchSettings(context) },
            ),
        )
        add(
            SetupStep(
                title = "Installed Apps Discovery",
                subtitle = "$indexedAppCount launchable apps indexed for voice open commands",
                completed = indexedAppCount > 0,
                actionLabel = "Refresh",
                onAction = {
                    indexedAppCount = InstalledAppsHelper.queryLaunchableApps(context, forceRefresh = true).size
                },
            ),
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Dimens.space16,
                end = Dimens.space16,
                top = statusBarTop + Dimens.space8,
                bottom = navBarBottom + 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Dimens.space12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TakeoffBackButton(onClick = onBack)
                    Spacer(modifier = Modifier.width(Dimens.space8))
                    TakeoffAppBarTitle(
                        title = "Device setup",
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            itemsIndexed(steps, key = { _, s -> s.title }) { index, step ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(index, steps.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.space16),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.title,
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = step.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(Dimens.space12))
                        val interactionSource = rememberTactileInteractionSource(HapticTier.Standard)
                        FilledTonalButton(
                            onClick = step.onAction,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.animateContentSize(animationSpec = TakeoffMotion.fastSpatial()),
                        ) {
                            AnimatedVisibility(
                                visible = step.completed,
                                enter = scaleIn(initialScale = 0.7f, animationSpec = TakeoffMotion.fastSpatial()) +
                                    fadeIn(TakeoffMotion.fastEffects()),
                                exit = scaleOut(targetScale = 0.7f, animationSpec = TakeoffMotion.fastSpatial()) +
                                    fadeOut(TakeoffMotion.fastEffects()),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Symbols.Check, contentDescription = null)
                                    Spacer(modifier = Modifier.width(Dimens.space4))
                                }
                            }
                            Text(step.actionLabel)
                        }
                    }
                }
            }
        }
    }
}
