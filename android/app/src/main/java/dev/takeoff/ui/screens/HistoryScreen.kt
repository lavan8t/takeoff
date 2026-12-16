package dev.takeoff.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.takeoff.data.ChatSessionRecord
import dev.takeoff.ui.components.HapticTier
import dev.takeoff.ui.components.TakeoffAppBarTitle
import dev.takeoff.ui.components.TakeoffBackButton
import dev.takeoff.ui.components.TakeoffContentState
import dev.takeoff.ui.components.TakeoffContentStateHost
import dev.takeoff.ui.components.rememberTactileInteractionSource
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
import dev.takeoff.ui.theme.TakeoffMotion
import dev.takeoff.ui.theme.getGroupedItemShape
import dev.takeoff.util.TakeoffDateFormatter

@Composable
fun HistoryScreen(
    sessions: List<ChatSessionRecord>,
    onSelectSession: (ChatSessionRecord) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Dimens.space8,
                        end = Dimens.space16,
                        top = statusBarTop + Dimens.space8,
                        bottom = Dimens.space8,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TakeoffBackButton(onClick = onBack)
                Spacer(modifier = Modifier.width(Dimens.space8))
                TakeoffAppBarTitle(
                    title = "Chat history",
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                if (sessions.isNotEmpty()) {
                    val clearInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                    FilledTonalButton(
                        onClick = onClearAll,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = clearInteraction,
                    ) {
                        Text("Clear all")
                    }
                }
            }

            val contentState = if (sessions.isEmpty()) {
                TakeoffContentState.Empty(
                    title = "No saved sessions yet",
                    subtitle = "Every voice or text session you start is saved automatically.",
                )
            } else {
                TakeoffContentState.Ready
            }

            TakeoffContentStateHost(
                state = contentState,
                modifier = Modifier.weight(1f),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dimens.space16,
                        end = Dimens.space16,
                        top = Dimens.space4,
                        bottom = navBarBottom + 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                ) {
                    itemsIndexed(
                        items = sessions,
                        key = { _, session -> session.id },
                    ) { index, session ->
                        val timeText = remember(session.id, session.updatedAtMs) {
                            TakeoffDateFormatter.formatTimestamp(session.updatedAtMs, context)
                        }
                        val cardInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                        Surface(
                            onClick = { onSelectSession(session) },
                            interactionSource = cardInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = TakeoffMotion.fastEffects(),
                                    placementSpec = TakeoffMotion.spatial(),
                                    fadeOutSpec = TakeoffMotion.fastEffects(),
                                ),
                            shape = getGroupedItemShape(index, sessions.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = Dimens.space16,
                                        end = Dimens.space8,
                                        top = Dimens.space14,
                                        bottom = Dimens.space14,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = LocalTakeoffTextStyles.current.listTitle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val preview = session.preview
                                    if (preview.isNotEmpty() && preview != session.title) {
                                        Spacer(modifier = Modifier.height(Dimens.space2))
                                        Text(
                                            text = preview,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(Dimens.space6))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = timeText,
                                            style = LocalTakeoffTextStyles.current.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${session.messageCount} turns",
                                            style = LocalTakeoffTextStyles.current.caption,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (session.actionCount > 0) {
                                            Text(
                                                text = "${session.actionCount} actions",
                                                style = LocalTakeoffTextStyles.current.caption,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                val deleteInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                                IconButton(
                                    onClick = { onDeleteSession(session.id) },
                                    shapes = IconButtonDefaults.shapes(),
                                    interactionSource = deleteInteraction,
                                ) {
                                    Icon(
                                        imageVector = Symbols.Delete,
                                        contentDescription = "Delete session",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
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
