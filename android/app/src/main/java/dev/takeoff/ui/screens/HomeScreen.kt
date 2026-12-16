package dev.takeoff.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.takeoff.a11y.ActionLogEntry
import dev.takeoff.a11y.ChatRole
import dev.takeoff.shared.tree.UiTreeSnapshot
import dev.takeoff.ui.components.HapticTier
import dev.takeoff.ui.components.TakeoffAppBarTitle
import dev.takeoff.ui.components.TakeoffDropdownMenu
import dev.takeoff.ui.components.TakeoffMenuItem
import dev.takeoff.ui.components.TakeoffOverflowButton
import dev.takeoff.ui.components.rememberTactileInteractionSource
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
import dev.takeoff.ui.theme.TakeoffMotion
import dev.takeoff.ui.theme.takeoffStatusColors
import dev.takeoff.util.TakeoffDateFormatter

enum class AgentFilterMode(val label: String) {
    ALL("All"),
    CHAT("Chat"),
    ACTIONS("Actions"),
}

@Composable
fun HomeScreen(
    serviceConnected: Boolean,
    agentActive: Boolean,
    hasApiKey: Boolean,
    statusText: String,
    lastError: String?,
    latestSnapshot: UiTreeSnapshot?,
    actionLogs: List<ActionLogEntry>,
    onToggleAgent: () -> Unit,
    onSendCommand: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()
    var menuExpanded by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf(AgentFilterMode.ALL) }

    val filteredLogs = remember(actionLogs, filterMode) {
        when (filterMode) {
            AgentFilterMode.ALL -> actionLogs
            AgentFilterMode.CHAT -> actionLogs.filter { it.role == ChatRole.USER || it.role == ChatRole.MODEL }
            AgentFilterMode.ACTIONS -> actionLogs.filter { it.role == ChatRole.ACTION || it.role == ChatRole.SYSTEM }
        }
    }

    val latestMessageFingerprint = filteredLogs.lastOrNull()?.let { "${it.id}:${it.summary.length}" }
    LaunchedEffect(filteredLogs.size, latestMessageFingerprint) {
        if (filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(filteredLogs.lastIndex)
        }
    }

    val ambientColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1.0f to ambientColor,
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                TopHeaderBar(
                    serviceConnected = serviceConnected,
                    agentActive = agentActive,
                    hasApiKey = hasApiKey,
                    statusText = statusText,
                    lastError = lastError,
                    hasLogs = actionLogs.isNotEmpty(),
                    menuExpanded = menuExpanded,
                    onMenuExpandedChange = { menuExpanded = it },
                    onOpenHistory = onOpenHistory,
                    onNewChat = onNewChat,
                    onOpenSetup = onOpenSetup,
                    onOpenSettings = onOpenSettings,
                    topInset = statusBarTop,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (filteredLogs.isEmpty()) {
                        EmptyGreetingCenter(
                            serviceConnected = serviceConnected,
                            hasApiKey = hasApiKey,
                            lastError = lastError,
                            latestSnapshot = latestSnapshot,
                            onOpenSetup = onOpenSetup,
                            onOpenSettings = onOpenSettings,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = Dimens.space16,
                                end = Dimens.space16,
                                top = Dimens.space8,
                                bottom = Dimens.space16,
                            ),
                            verticalArrangement = Arrangement.spacedBy(Dimens.space10),
                        ) {
                            if (lastError != null || !serviceConnected || !hasApiKey) {
                                item(key = "inline_banner") {
                                    InlineAttentionBanner(
                                        serviceConnected = serviceConnected,
                                        hasApiKey = hasApiKey,
                                        lastError = lastError,
                                        onOpenSetup = onOpenSetup,
                                        onOpenSettings = onOpenSettings,
                                    )
                                }
                            }

                            items(
                                items = filteredLogs,
                                key = { it.id },
                            ) { entry ->
                                val timeText = remember(entry.id, entry.timestampMs) {
                                    TakeoffDateFormatter.formatTimestamp(entry.timestampMs, context)
                                }
                                when (entry.role) {
                                    ChatRole.USER -> {
                                        UserChatBubble(
                                            text = entry.summary,
                                            meta = if (entry.isStreaming) "Speaking..." else "${entry.source} at $timeText",
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = TakeoffMotion.fastEffects(),
                                                placementSpec = TakeoffMotion.spatial(),
                                                fadeOutSpec = TakeoffMotion.fastEffects(),
                                            ),
                                        )
                                    }
                                    ChatRole.MODEL -> {
                                        ModelChatBubble(
                                            text = entry.summary,
                                            meta = if (entry.isStreaming) "Takeoff is speaking..." else "Takeoff at $timeText",
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = TakeoffMotion.fastEffects(),
                                                placementSpec = TakeoffMotion.spatial(),
                                                fadeOutSpec = TakeoffMotion.fastEffects(),
                                            ),
                                        )
                                    }
                                    ChatRole.ACTION, ChatRole.SYSTEM -> {
                                        ActionEventPill(
                                            entry = entry,
                                            timeText = timeText,
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = TakeoffMotion.fastEffects(),
                                                placementSpec = TakeoffMotion.spatial(),
                                                fadeOutSpec = TakeoffMotion.fastEffects(),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CenteredModePillRow(
                    selectedMode = filterMode,
                    onSelectMode = { filterMode = it },
                )

                BottomComposerBar(
                    serviceConnected = serviceConnected,
                    hasApiKey = hasApiKey,
                    agentActive = agentActive,
                    onSendCommand = onSendCommand,
                    onOpenSetup = onOpenSetup,
                    onMicClick = {
                        when {
                            agentActive -> onToggleAgent()
                            !serviceConnected -> onOpenSetup()
                            !hasApiKey -> onOpenSettings()
                            else -> onToggleAgent()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    serviceConnected: Boolean,
    agentActive: Boolean,
    hasApiKey: Boolean,
    statusText: String,
    lastError: String?,
    hasLogs: Boolean,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val statusColors = MaterialTheme.takeoffStatusColors
    val pillContainer by animateColorAsState(
        targetValue = when {
            lastError != null -> MaterialTheme.colorScheme.errorContainer
            agentActive -> statusColors.localStepContainer
            serviceConnected && hasApiKey -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> statusColors.warningContainer
        },
        animationSpec = TakeoffMotion.effects(),
        label = "header_pill_container",
    )
    val pillContent by animateColorAsState(
        targetValue = when {
            lastError != null -> MaterialTheme.colorScheme.onErrorContainer
            agentActive -> statusColors.onLocalStepContainer
            serviceConnected && hasApiKey -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> statusColors.onWarningContainer
        },
        animationSpec = TakeoffMotion.effects(),
        label = "header_pill_content",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.space8,
                end = Dimens.space8,
                top = topInset + Dimens.space8,
                bottom = Dimens.space4,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val historyInteraction = rememberTactileInteractionSource(HapticTier.Subtle)
        IconButton(
            onClick = onOpenHistory,
            shapes = IconButtonDefaults.shapes(),
            interactionSource = historyInteraction,
        ) {
            Icon(
                imageVector = Symbols.History,
                contentDescription = "Chat history",
            )
        }
        Spacer(modifier = Modifier.width(Dimens.space4))
        TakeoffAppBarTitle(
            title = "Takeoff",
            compact = true,
        )
        Spacer(modifier = Modifier.width(Dimens.space10))
        Surface(
            shape = CircleShape,
            color = pillContainer,
            contentColor = pillContent,
            modifier = Modifier.animateContentSize(animationSpec = TakeoffMotion.fastSpatial()),
        ) {
            val statusLabel = when {
                lastError != null -> "Error"
                agentActive -> statusText
                !serviceConnected -> "Setup"
                !hasApiKey -> "No Key"
                else -> "Ready"
            }
            AnimatedContent(
                targetState = statusLabel,
                transitionSpec = {
                    fadeIn(TakeoffMotion.fastEffects()) togetherWith fadeOut(TakeoffMotion.fastEffects())
                },
                label = "header_status_label",
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = Dimens.space10, vertical = Dimens.space4),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        if (hasLogs) {
            val newChatInteraction = rememberTactileInteractionSource(HapticTier.Standard)
            IconButton(
                onClick = onNewChat,
                shapes = IconButtonDefaults.shapes(),
                interactionSource = newChatInteraction,
            ) {
                Icon(
                    imageVector = Symbols.EditNote,
                    contentDescription = "New chat",
                )
            }
        }
        Box {
            TakeoffOverflowButton(onClick = { onMenuExpandedChange(true) })
            TakeoffDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
            ) {
                TakeoffMenuItem(
                    text = "Chat history",
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenHistory()
                    },
                    leadingIcon = {
                        Icon(Symbols.History, contentDescription = null)
                    },
                )
                if (hasLogs) {
                    TakeoffMenuItem(
                        text = "New chat",
                        onClick = {
                            onMenuExpandedChange(false)
                            onNewChat()
                        },
                        leadingIcon = {
                            Icon(Symbols.EditNote, contentDescription = null)
                        },
                    )
                }
                TakeoffMenuItem(
                    text = "Device setup",
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenSetup()
                    },
                    leadingIcon = {
                        Icon(Symbols.AccessibilityNew, contentDescription = null)
                    },
                )
                TakeoffMenuItem(
                    text = "Settings",
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenSettings()
                    },
                    leadingIcon = {
                        Icon(Symbols.Settings, contentDescription = null)
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyGreetingCenter(
    serviceConnected: Boolean,
    hasApiKey: Boolean,
    lastError: String?,
    latestSnapshot: UiTreeSnapshot?,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.space24)
            .animateContentSize(animationSpec = TakeoffMotion.spatial()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (lastError != null) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            contentColor = if (lastError != null) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (serviceConnected) Symbols.Bolt else Symbols.AccessibilityNew,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Text(
            text = when {
                lastError != null -> "Something went wrong"
                !serviceConnected -> "Enable Takeoff access"
                !hasApiKey -> "Add your Gemini key"
                else -> "What should Takeoff do?"
            },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        val subtitle = when {
            lastError != null -> lastError
            !serviceConnected -> "Grant Accessibility and overlay permissions in Setup to launch and control any app."
            !hasApiKey -> "Save your Gemini API key in Settings to start live voice and text control."
            else -> {
                val pkg = latestSnapshot?.packageName?.takeIf { it.isNotEmpty() }
                if (pkg != null) {
                    "Speak or type any command below"
                } else {
                    "Speak or type any command below"
                }
            }
        }

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = if (lastError != null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )

        if (!serviceConnected || !hasApiKey) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!serviceConnected) {
                    val setupInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                    FilledTonalButton(
                        onClick = onOpenSetup,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = setupInteraction,
                    ) {
                        Text("Open Setup")
                    }
                }
                if (!hasApiKey) {
                    val keyInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                    FilledTonalButton(
                        onClick = onOpenSettings,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = keyInteraction,
                    ) {
                        Text("Add API Key")
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAttentionBanner(
    serviceConnected: Boolean,
    hasApiKey: Boolean,
    lastError: String?,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (lastError != null) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.takeoffStatusColors.warningContainer
        },
        contentColor = if (lastError != null) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.takeoffStatusColors.onWarningContainer
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.space14, vertical = Dimens.space10),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space10),
        ) {
            Text(
                text = lastError ?: if (!serviceConnected) "Accessibility service disconnected" else "Gemini API key missing",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!serviceConnected || !hasApiKey) {
                val interaction = rememberTactileInteractionSource(HapticTier.Standard)
                FilledTonalButton(
                    onClick = if (!serviceConnected) onOpenSetup else onOpenSettings,
                    shapes = ButtonDefaults.shapes(),
                    interactionSource = interaction,
                ) {
                    Text(if (!serviceConnected) "Setup" else "Settings")
                }
            }
        }
    }
}

@Composable
private fun CenteredModePillRow(
    selectedMode: AgentFilterMode,
    onSelectMode: (AgentFilterMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.space4, bottom = Dimens.space6),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AgentFilterMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val bg by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        Color.Transparent
                    },
                    animationSpec = TakeoffMotion.fastEffects(),
                    label = "mode_pill_bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = TakeoffMotion.fastEffects(),
                    label = "mode_pill_fg",
                )
                val interaction = rememberTactileInteractionSource(HapticTier.Subtle)
                Surface(
                    onClick = { onSelectMode(mode) },
                    interactionSource = interaction,
                    shape = CircleShape,
                    color = bg,
                    contentColor = fg,
                    tonalElevation = if (selected) 2.dp else 0.dp,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = Dimens.space16, vertical = Dimens.space6),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomComposerBar(
    serviceConnected: Boolean,
    hasApiKey: Boolean,
    agentActive: Boolean,
    onSendCommand: (String) -> Unit,
    onOpenSetup: () -> Unit,
    onMicClick: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val textFieldState = rememberTextFieldState()
    val hasDraft = textFieldState.text.isNotBlank()
    val canType = serviceConnected && hasApiKey

    fun submitDraft() {
        val text = textFieldState.text.toString().trim()
        if (text.isNotEmpty()) {
            onSendCommand(text)
            textFieldState.clearText()
            focusManager.clearFocus()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.space16,
                end = Dimens.space16,
                top = Dimens.space2,
                bottom = Dimens.space12,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .animateContentSize(animationSpec = TakeoffMotion.spatial()),
            shape = RoundedCornerShape(34.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.space10, vertical = Dimens.space10),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                val setupInteraction = rememberTactileInteractionSource(HapticTier.Subtle)
                IconButton(
                    onClick = onOpenSetup,
                    shapes = IconButtonDefaults.shapes(),
                    interactionSource = setupInteraction,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Symbols.Add,
                        contentDescription = "Device setup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = Dimens.space4),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (textFieldState.text.isEmpty()) {
                        Text(
                            text = when {
                                !serviceConnected -> "Enable Accessibility first"
                                !hasApiKey -> "Add API key in Settings"
                                else -> "Ask Takeoff"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        state = textFieldState,
                        enabled = canType,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send,
                        ),
                        onKeyboardAction = { submitDraft() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                AnimatedVisibility(
                    visible = hasDraft && canType,
                    enter = scaleIn(initialScale = 0.78f, animationSpec = TakeoffMotion.fastSpatial()) +
                        fadeIn(TakeoffMotion.fastEffects()),
                    exit = scaleOut(targetScale = 0.78f, animationSpec = TakeoffMotion.fastSpatial()) +
                        fadeOut(TakeoffMotion.fastEffects()),
                ) {
                    val sendInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                    FilledIconButton(
                        onClick = { submitDraft() },
                        shapes = IconButtonDefaults.shapes(),
                        interactionSource = sendInteraction,
                        modifier = Modifier.size(46.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Symbols.Send,
                            contentDescription = "Send command",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                val voiceInteraction = rememberTactileInteractionSource(HapticTier.Heavy)
                val voiceContainer by animateColorAsState(
                    targetValue = if (agentActive) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    animationSpec = TakeoffMotion.fastEffects(),
                    label = "voice_btn_container",
                )
                val voiceContent by animateColorAsState(
                    targetValue = if (agentActive) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    animationSpec = TakeoffMotion.fastEffects(),
                    label = "voice_btn_content",
                )

                Surface(
                    onClick = onMicClick,
                    interactionSource = voiceInteraction,
                    shape = CircleShape,
                    color = voiceContainer,
                    contentColor = voiceContent,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (agentActive) Symbols.Stop else Symbols.GraphicEq,
                            contentDescription = if (agentActive) "Stop listening" else "Start live voice",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserChatBubble(
    text: String,
    meta: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 6.dp,
            ),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = Dimens.space16, vertical = Dimens.space10),
            )
        }
        Spacer(modifier = Modifier.height(Dimens.space2))
        Text(
            text = meta,
            style = LocalTakeoffTextStyles.current.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.space4),
        )
    }
}

@Composable
private fun ModelChatBubble(
    text: String,
    meta: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 6.dp,
                bottomEnd = 20.dp,
            ),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = Dimens.space16, vertical = Dimens.space10),
            )
        }
        Spacer(modifier = Modifier.height(Dimens.space2))
        Text(
            text = meta,
            style = LocalTakeoffTextStyles.current.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.space4),
        )
    }
}

@Composable
private fun ActionEventPill(
    entry: ActionLogEntry,
    timeText: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                Icon(
                    imageVector = if (entry.role == ChatRole.SYSTEM) Symbols.Shield else Symbols.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = entry.summary,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = timeText,
                    style = LocalTakeoffTextStyles.current.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
