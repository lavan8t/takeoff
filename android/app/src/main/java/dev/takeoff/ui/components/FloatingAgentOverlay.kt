package dev.takeoff.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
import dev.takeoff.ui.theme.TakeoffMotion
import dev.takeoff.ui.theme.takeoffStatusColors

@Composable
fun FloatingAgentOverlay(
    statusText: String,
    userTranscript: String,
    modelTranscript: String,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val maxWidthDp = (configuration.screenWidthDp - 24).coerceIn(220, 400).dp
    val minWidthDp = 240.dp.coerceAtMost(maxWidthDp)
    val statusColors = MaterialTheme.takeoffStatusColors

    val isSpeaking = statusText.startsWith("Speaking", ignoreCase = true)
    val isActing = statusText.startsWith("Action", ignoreCase = true)

    val badgeContainer by animateColorAsState(
        targetValue = when {
            isActing -> statusColors.localStepContainer
            isSpeaking -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = TakeoffMotion.effects(),
        label = "overlay_badge_container",
    )
    val badgeContent by animateColorAsState(
        targetValue = when {
            isActing -> statusColors.onLocalStepContainer
            isSpeaking -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = TakeoffMotion.effects(),
        label = "overlay_badge_content",
    )

    Surface(
        modifier = modifier
            .widthIn(min = minWidthDp, max = maxWidthDp)
            .animateContentSize(animationSpec = TakeoffMotion.spatial()),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Dimens.space14, vertical = Dimens.space12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space10),
            ) {
                Surface(
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    color = badgeContainer,
                    contentColor = badgeContent,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isActing) Symbols.Bolt else Symbols.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Takeoff",
                        style = LocalTakeoffTextStyles.current.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = statusText,
                        style = LocalTakeoffTextStyles.current.listTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val stopInteraction = rememberTactileInteractionSource(HapticTier.Heavy)
                Button(
                    onClick = onStopClick,
                    shapes = ButtonDefaults.shapes(),
                    interactionSource = stopInteraction,
                    contentPadding = PaddingValues(horizontal = Dimens.space12, vertical = Dimens.space6),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Icon(
                        imageVector = Symbols.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(Dimens.space4))
                    Text(
                        text = "Stop",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            val showTranscriptBox = userTranscript.isNotBlank() ||
                modelTranscript.isNotBlank() ||
                statusText.equals("Listening", ignoreCase = true)

            AnimatedVisibility(
                visible = showTranscriptBox,
                enter = fadeIn(TakeoffMotion.fastEffects()),
                exit = fadeOut(TakeoffMotion.fastEffects()),
            ) {
                Column {
                    Spacer(modifier = Modifier.height(Dimens.space8))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space8),
                            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                        ) {
                            val primaryLine = when {
                                userTranscript.isNotBlank() -> userTranscript
                                else -> "Listening in English..."
                            }
                            Text(
                                text = primaryLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (userTranscript.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (modelTranscript.isNotBlank() && isSpeaking) {
                                Text(
                                    text = modelTranscript,
                                    style = LocalTakeoffTextStyles.current.caption,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
