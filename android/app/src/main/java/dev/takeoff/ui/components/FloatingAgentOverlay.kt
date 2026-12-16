package dev.takeoff.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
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
    val maxWidthDp = (configuration.screenWidthDp - 32).coerceIn(220, 400).dp
    val minWidthDp = 228.dp.coerceAtMost(maxWidthDp)
    val statusColors = MaterialTheme.takeoffStatusColors
    val haptics = LocalTakeoffHaptics.current

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        entered = true
    }

    var manuallyCollapsed by remember { mutableStateOf(false) }
    val isListening = statusText.equals("Listening", ignoreCase = true)
    val isSpeaking = statusText.startsWith("Speaking", ignoreCase = true)
    val isActing = statusText.startsWith("Action", ignoreCase = true)
    val hasExpandableContent = userTranscript.isNotBlank() ||
        (modelTranscript.isNotBlank() && isSpeaking) ||
        isListening
    val isExpanded = hasExpandableContent && !manuallyCollapsed

    val glowColor by animateColorAsState(
        targetValue = when {
            isActing -> statusColors.localStepContainer
            isSpeaking -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = TakeoffMotion.effects(),
        label = "overlay_glow_color",
    )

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

    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded) 28.dp else 36.dp,
        animationSpec = TakeoffMotion.spatial(),
        label = "overlay_corner_radius",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "overlay_glow_pulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = TakeoffMotion.EmphasizedEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "overlay_glow_alpha",
    )

    AnimatedVisibility(
        visible = entered,
        enter = scaleIn(
            initialScale = 0.86f,
            transformOrigin = TransformOrigin(0.5f, 0.5f),
            animationSpec = TakeoffMotion.bouncy(),
        ) + fadeIn(animationSpec = TakeoffMotion.effects()),
        exit = fadeOut(animationSpec = TakeoffMotion.fastEffects()),
    ) {
        Box(
            modifier = modifier
                .padding(Dimens.space12)
                .drawBehind {
                    val radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = glowAlpha),
                                glowColor.copy(alpha = glowAlpha * 0.32f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = radius,
                        ),
                        radius = radius,
                        center = Offset(size.width / 2f, size.height / 2f),
                    )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = minWidthDp, max = maxWidthDp)
                    .animateContentSize(
                        animationSpec = TakeoffMotion.spatial(),
                        alignment = Alignment.TopCenter,
                    ),
                shape = RoundedCornerShape(cornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, glowColor.copy(alpha = 0.28f)),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space10),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .clickable(enabled = hasExpandableContent) {
                                haptics.subtle()
                                manuallyCollapsed = !manuallyCollapsed
                            },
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
                                AnimatedContent(
                                    targetState = isActing,
                                    transitionSpec = {
                                        (fadeIn(TakeoffMotion.fastEffects()) + scaleIn(initialScale = 0.8f, animationSpec = TakeoffMotion.fastSpatial())) togetherWith
                                            fadeOut(TakeoffMotion.fastEffects())
                                    },
                                    label = "overlay_icon",
                                ) { acting ->
                                    Icon(
                                        imageVector = if (acting) Symbols.Bolt else Symbols.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Takeoff",
                                style = LocalTakeoffTextStyles.current.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            AnimatedContent(
                                targetState = statusText,
                                transitionSpec = {
                                    fadeIn(TakeoffMotion.fastEffects()) togetherWith
                                        fadeOut(TakeoffMotion.fastEffects())
                                },
                                label = "overlay_status_text",
                            ) { label ->
                                Text(
                                    text = label,
                                    style = LocalTakeoffTextStyles.current.listTitle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandVertically(
                            animationSpec = TakeoffMotion.spatial(),
                            expandFrom = Alignment.CenterVertically,
                        ) + expandHorizontally(
                            animationSpec = TakeoffMotion.spatial(),
                            expandFrom = Alignment.CenterHorizontally,
                        ) + fadeIn(animationSpec = TakeoffMotion.effects()),
                        exit = shrinkVertically(
                            animationSpec = TakeoffMotion.fastSpatial(),
                            shrinkTowards = Alignment.CenterVertically,
                        ) + shrinkHorizontally(
                            animationSpec = TakeoffMotion.fastSpatial(),
                            shrinkTowards = Alignment.CenterHorizontally,
                        ) + fadeOut(animationSpec = TakeoffMotion.fastEffects()),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                        isListening -> "Listening in English..."
                                        modelTranscript.isNotBlank() -> modelTranscript
                                        else -> statusText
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
    }
}
