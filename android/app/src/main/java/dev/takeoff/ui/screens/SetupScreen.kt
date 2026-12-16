package dev.takeoff.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.takeoff.ui.components.HapticTier
import dev.takeoff.ui.components.TakeoffAppBarTitle
import dev.takeoff.ui.components.TakeoffBackButton
import dev.takeoff.ui.components.rememberTactileInteractionSource
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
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
    onRequestMic: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val steps = listOf(
        SetupStep(
            title = "Accessibility Service",
            subtitle = "Reads UI tree diffs and dispatches local gestures",
            completed = serviceConnected,
            actionLabel = if (serviceConnected) "Enabled" else "Enable",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
        ),
        SetupStep(
            title = "Microphone Access",
            subtitle = "Streams voice only on explicit push-to-talk trigger",
            completed = micGranted,
            actionLabel = if (micGranted) "Granted" else "Grant",
            onAction = onRequestMic,
        ),
        SetupStep(
            title = "HyperOS Battery Exemption",
            subtitle = "Set Unrestricted battery and Autostart so background service stays alive",
            completed = false,
            actionLabel = "Open",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            },
        ),
    )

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
                        ) {
                            if (step.completed) {
                                Icon(Symbols.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(Dimens.space4))
                            }
                            Text(step.actionLabel)
                        }
                    }
                }
            }
        }
    }
}
