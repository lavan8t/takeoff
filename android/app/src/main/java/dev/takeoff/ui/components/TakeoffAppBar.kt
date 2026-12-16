package dev.takeoff.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.takeoff.ui.icons.Symbols
import kotlinx.coroutines.CancellationException

@Composable
fun TakeoffAppBarTitle(
    title: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Text(
        text = title,
        modifier = modifier,
        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displayLarge,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun TakeoffOverflowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "More options",
) {
    val interactionSource = rememberTactileInteractionSource(HapticTier.Subtle)
    IconButton(
        onClick = onClick,
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(),
        interactionSource = interactionSource,
    ) {
        Icon(
            imageVector = Symbols.MoreVert,
            contentDescription = contentDescription,
        )
    }
}

@Composable
fun TakeoffBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back",
) {
    val interactionSource = rememberTactileInteractionSource(HapticTier.Standard)
    IconButton(
        onClick = onClick,
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(),
        interactionSource = interactionSource,
    ) {
        Icon(
            imageVector = Symbols.ArrowBack,
            contentDescription = contentDescription,
        )
    }
}

@Composable
fun TakeoffDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) {
        PredictiveBackHandler { progress ->
            try {
                progress.collect { }
                onDismissRequest()
            } catch (_: CancellationException) {
            }
        }
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = MenuDefaults.shape,
        containerColor = MenuDefaults.containerColor,
        tonalElevation = MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
        content = content,
    )
}

@Composable
fun TakeoffMenuItem(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    val haptics = LocalTakeoffHaptics.current
    DropdownMenuItem(
        text = { Text(text = text, style = MaterialTheme.typography.bodyLarge) },
        onClick = {
            haptics.standard()
            onClick()
        },
        leadingIcon = leadingIcon,
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Symbols.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        colors = MenuDefaults.itemColors(),
    )
}
