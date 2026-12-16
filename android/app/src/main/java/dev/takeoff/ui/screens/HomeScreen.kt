package dev.takeoff.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.takeoff.a11y.ActionLogEntry
import dev.takeoff.a11y.ChatRole
import dev.takeoff.shared.tree.UiTreeSnapshot
import dev.takeoff.ui.components.FilterButtonGroup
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
import dev.takeoff.ui.theme.getGroupedItemShape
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
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()
    var menuExpanded by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf(AgentFilterMode.ALL) }
    var commandDraft by remember { mutableStateOf("") }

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
            // Scroll to the last item (header + status_hero + filter_bar + filteredLogs)
            val targetIndex = 2 + filteredLogs.size
            listState.animateScrollToItem(targetIndex)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = Dimens.space16,
                    end = Dimens.space16,
                    top = statusBarTop + Dimens.space8,
                    bottom = Dimens.space16,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Dimens.space4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TakeoffAppBarTitle(
                            title = "Takeoff",
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            TakeoffOverflowButton(onClick = { menuExpanded = true })
                            TakeoffDropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                TakeoffMenuItem(
                                    text = "Device setup",
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSetup()
                                    },
                                    leadingIcon = {
                                        Icon(Symbols.AccessibilityNew, contentDescription = null)
                                    },
                                )
                                TakeoffMenuItem(
                                    text = "Settings",
                                    onClick = {
                                        menuExpanded = false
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

                item(key = "status_hero") {
                    val statusColors = MaterialTheme.takeoffStatusColors
                    val containerColor by animateColorAsState(
                        targetValue = when {
                            lastError != null -> MaterialTheme.colorScheme.errorContainer
                            agentActive -> statusColors.localStepContainer
                            serviceConnected && hasApiKey -> statusColors.readyContainer
                            else -> statusColors.warningContainer
                        },
                        animationSpec = TakeoffMotion.effects(),
                        label = "hero_container",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = when {
                            lastError != null -> MaterialTheme.colorScheme.onErrorContainer
                            agentActive -> statusColors.onLocalStepContainer
                            serviceConnected && hasApiKey -> statusColors.onReadyContainer
                            else -> statusColors.onWarningContainer
                        },
                        animationSpec = TakeoffMotion.effects(),
                        label = "hero_content",
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = containerColor,
                            contentColor = contentColor,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(Dimens.space20)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                            ) {
                                Icon(
                                    imageVector = if (serviceConnected) Symbols.Shield else Symbols.AccessibilityNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = when {
                                        lastError != null -> "Attention needed"
                                        agentActive -> "Live loop: $statusText"
                                        !serviceConnected -> "Accessibility setup required"
                                        !hasApiKey -> "Gemini API key required"
                                        else -> "Ready"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.space8))
                            val nodeCount = latestSnapshot?.nodes?.size ?: 0
                            val pkg = latestSnapshot?.packageName?.ifEmpty { "Waiting for window" } ?: "Waiting for window"
                            Text(
                                text = "$nodeCount nodes",
                                style = LocalTakeoffTextStyles.current.displayXl,
                            )
                            Spacer(modifier = Modifier.height(Dimens.space4))
                            Text(
                                text = lastError ?: pkg,
                                style = if (lastError != null) {
                                    MaterialTheme.typography.bodyMedium
                                } else {
                                    LocalTakeoffTextStyles.current.mono
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(Dimens.space12))
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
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
                                if (serviceConnected && hasApiKey) {
                                    val toggleInteraction = rememberTactileInteractionSource(HapticTier.Heavy)
                                    Button(
                                        onClick = onToggleAgent,
                                        shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                                        interactionSource = toggleInteraction,
                                    ) {
                                        Icon(
                                            imageVector = if (agentActive) Symbols.Stop else Symbols.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(Dimens.space8))
                                        Text(if (agentActive) "Stop Agent" else "Start Voice")
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "filter_bar") {
                    FilterButtonGroup(
                        options = AgentFilterMode.entries,
                        selectedOption = filterMode,
                        labelProvider = { it.label },
                        onOptionSelected = { filterMode = it },
                    )
                }

                if (filteredLogs.isEmpty()) {
                    item(key = "empty_logs") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = getGroupedItemShape(0, 1),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                text = "Speak or type a command below to start a conversation.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Dimens.space16),
                            )
                        }
                    }
                } else {
                    items(
                        items = filteredLogs,
                        key = { it.id },
                    ) { entry ->
                        val timeText = TakeoffDateFormatter.formatTimestamp(entry.timestampMs, context)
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

            BottomComposerBar(
                serviceConnected = serviceConnected,
                hasApiKey = hasApiKey,
                agentActive = agentActive,
                commandDraft = commandDraft,
                onCommandDraftChange = { commandDraft = it },
                onSend = {
                    val text = commandDraft.trim()
                    if (text.isNotEmpty()) {
                        onSendCommand(text)
                        commandDraft = ""
                        focusManager.clearFocus()
                    }
                },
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

@Composable
private fun BottomComposerBar(
    serviceConnected: Boolean,
    hasApiKey: Boolean,
    agentActive: Boolean,
    commandDraft: String,
    onCommandDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.space12, vertical = Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            if (serviceConnected && hasApiKey) {
                OutlinedTextField(
                    value = commandDraft,
                    onValueChange = onCommandDraftChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask Takeoff to do something...") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    trailingIcon = {
                        if (commandDraft.isNotBlank()) {
                            val sendInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                            IconButton(
                                onClick = onSend,
                                shapes = IconButtonDefaults.shapes(),
                                interactionSource = sendInteraction,
                            ) {
                                Icon(
                                    imageVector = Symbols.Send,
                                    contentDescription = "Send command",
                                )
                            }
                        }
                    },
                )
            } else {
                Text(
                    text = if (!serviceConnected) {
                        "Enable Accessibility Service to begin"
                    } else {
                        "Add your Gemini API key in Settings"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Dimens.space8),
                )
            }

            val fabInteraction = rememberTactileInteractionSource(HapticTier.Heavy)
            FloatingActionButton(
                onClick = onMicClick,
                interactionSource = fabInteraction,
                containerColor = if (agentActive) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (agentActive) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            ) {
                Icon(
                    imageVector = if (agentActive) Symbols.Stop else Symbols.Mic,
                    contentDescription = if (agentActive) "Stop listening" else "Start listening",
                )
            }
        }
    }
}
