package dev.takeoff.ui.screens

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import dev.takeoff.brain.DiscoveredModels
import dev.takeoff.ui.components.FilterButtonGroup
import dev.takeoff.ui.components.HapticTier
import dev.takeoff.ui.components.LocalTakeoffHaptics
import dev.takeoff.ui.components.TakeoffAppBarTitle
import dev.takeoff.ui.components.TakeoffBackButton
import dev.takeoff.ui.components.TakeoffDropdownMenu
import dev.takeoff.ui.components.TakeoffMenuItem
import dev.takeoff.ui.components.rememberTactileInteractionSource
import dev.takeoff.ui.icons.Symbols
import dev.takeoff.ui.theme.AccentPreset
import dev.takeoff.ui.theme.Dimens
import dev.takeoff.ui.theme.LocalTakeoffTextStyles
import dev.takeoff.ui.theme.ThemeMode
import dev.takeoff.ui.theme.getGroupedItemShape

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    accentPreset: AccentPreset,
    onAccentPresetChange: (AccentPreset) -> Unit,
    usePureBlack: Boolean,
    onPureBlackChange: (Boolean) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    preferredLiveModel: String,
    onPreferredLiveModelChange: (String) -> Unit,
    preferredDecisionsModel: String,
    onPreferredDecisionsModelChange: (String) -> Unit,
    screenStreamEnabled: Boolean,
    onScreenStreamEnabledChange: (Boolean) -> Unit,
    pixelDiffGateEnabled: Boolean,
    onPixelDiffGateEnabledChange: (Boolean) -> Unit,
    fastCaptureActive: Boolean,
    onToggleFastCapture: () -> Unit,
    discoveredModels: DiscoveredModels,
    onRefreshModels: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveDark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
    val focusManager = LocalFocusManager.current
    val haptics = LocalTakeoffHaptics.current
    var showKey by remember { mutableStateOf(false) }
    var liveMenuExpanded by remember { mutableStateOf(false) }
    var decisionsMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(apiKey) {
        if (apiKey.isNotBlank() && discoveredModels.liveModels.isEmpty() && discoveredModels.decisionModels.isEmpty()) {
            onRefreshModels()
        }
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
                        title = "Settings",
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "theme_mode") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(0, 3),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.padding(Dimens.space16)) {
                        Text(
                            text = "Theme mode",
                            style = LocalTakeoffTextStyles.current.listTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(Dimens.space10))
                        FilterButtonGroup(
                            options = ThemeMode.entries,
                            selectedOption = themeMode,
                            labelProvider = { it.name.lowercase().replaceFirstChar(Char::titlecase) },
                            onOptionSelected = onThemeModeChange,
                        )
                    }
                }
            }

            item(key = "amoled_toggle") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(1, 3),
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
                                text = "Pure black AMOLED",
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (effectiveDark) "Active in dark mode" else "Applies when dark mode is active",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = usePureBlack,
                            onCheckedChange = {
                                haptics.standard()
                                onPureBlackChange(it)
                            },
                        )
                    }
                }
            }

            item(key = "accent_preset") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(2, 3),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.padding(Dimens.space16)) {
                        Text(
                            text = "Monet accent",
                            style = LocalTakeoffTextStyles.current.listTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(Dimens.space10))
                        FilterButtonGroup(
                            options = listOf(AccentPreset.DYNAMIC, AccentPreset.COBALT, AccentPreset.EMERALD),
                            selectedOption = accentPreset,
                            labelProvider = { it.label },
                            onOptionSelected = onAccentPresetChange,
                        )
                    }
                }
            }

            item(key = "api_key") {
                Spacer(modifier = Modifier.height(Dimens.space12))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(0, 1),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.padding(Dimens.space16)) {
                        Text(
                            text = "Gemini API key",
                            style = LocalTakeoffTextStyles.current.listTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(Dimens.space4))
                        Text(
                            text = if (apiKey.isNotBlank()) {
                                "Saved securely on device"
                            } else {
                                "Required for Gemini Live and Decisions"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (apiKey.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Spacer(modifier = Modifier.height(Dimens.space10))
                        val apiKeyState = rememberTextFieldState(initialText = apiKey)
                        val latestApiKey by rememberUpdatedState(apiKey)
                        val latestOnApiKeyChange by rememberUpdatedState(onApiKeyChange)
                        LaunchedEffect(apiKey) {
                            if (apiKeyState.text.toString().trim() != apiKey) {
                                apiKeyState.setTextAndPlaceCursorAtEnd(apiKey)
                            }
                        }
                        LaunchedEffect(apiKeyState) {
                            snapshotFlow { apiKeyState.text.toString() }
                                .distinctUntilChanged()
                                .collect { value ->
                                    if (value.trim() != latestApiKey) {
                                        latestOnApiKeyChange(value)
                                    }
                                }
                        }
                        OutlinedSecureTextField(
                            state = apiKeyState,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Paste AIza... key") },
                            textObfuscationMode = if (showKey) {
                                TextObfuscationMode.Visible
                            } else {
                                TextObfuscationMode.Hidden
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            onKeyboardAction = {
                                haptics.standard()
                                focusManager.clearFocus()
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val toggleInteraction = rememberTactileInteractionSource(HapticTier.Subtle)
                                    IconButton(
                                        onClick = { showKey = !showKey },
                                        shapes = IconButtonDefaults.shapes(),
                                        interactionSource = toggleInteraction,
                                    ) {
                                        Icon(
                                            imageVector = if (showKey) Symbols.VisibilityOff else Symbols.Visibility,
                                            contentDescription = if (showKey) "Hide API key" else "Show API key",
                                        )
                                    }
                                    if (apiKeyState.text.isNotEmpty()) {
                                        val clearInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                                        IconButton(
                                            onClick = {
                                                apiKeyState.setTextAndPlaceCursorAtEnd("")
                                                onApiKeyChange("")
                                            },
                                            shapes = IconButtonDefaults.shapes(),
                                            interactionSource = clearInteraction,
                                        ) {
                                            Icon(
                                                imageVector = Symbols.Close,
                                                contentDescription = "Clear API key",
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            item(key = "screen_stream") {
                Spacer(modifier = Modifier.height(Dimens.space12))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(0, 5),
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
                                text = "Continuous screen stream",
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (fastCaptureActive) {
                                    "Hardware VirtualDisplay stream active at 448px"
                                } else {
                                    "Accessibility capture fallback active"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = screenStreamEnabled,
                            onCheckedChange = {
                                haptics.standard()
                                onScreenStreamEnabledChange(it)
                            },
                        )
                    }
                }
            }

            item(key = "fast_hardware_capture") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(1, 5),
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
                                text = "Hardware screen projection",
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (fastCaptureActive) {
                                    "VirtualDisplay ImageReader running with zero 333ms cap"
                                } else {
                                    "Uses Android MediaProjection for low latency frames"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(Dimens.space12))
                        val projInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                        FilledTonalButton(
                            onClick = onToggleFastCapture,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = projInteraction,
                        ) {
                            Text(if (fastCaptureActive) "Stop" else "Start")
                        }
                    }
                }
            }

            item(key = "pixel_diff_gate") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(2, 5),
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
                                text = "Minimal network lag delta gate",
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Skips compressing and uploading unchanged screen frames",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = pixelDiffGateEnabled,
                            onCheckedChange = {
                                haptics.standard()
                                onPixelDiffGateEnabledChange(it)
                            },
                        )
                    }
                }
            }

            item(key = "live_model") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(3, 5),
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
                                text = "Live voice model",
                                style = LocalTakeoffTextStyles.current.listTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val liveDisplay = preferredLiveModel.ifBlank {
                                discoveredModels.liveModels.firstOrNull()?.shortName?.let { "Auto ($it)" }
                                    ?: "Auto (best available)"
                            }
                            Text(
                                text = liveDisplay,
                                style = LocalTakeoffTextStyles.current.mono,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Box {
                            val livePickInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                            FilledTonalButton(
                                onClick = {
                                    if (discoveredModels.liveModels.isEmpty() && apiKey.isNotBlank()) {
                                        onRefreshModels()
                                    }
                                    liveMenuExpanded = true
                                },
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = livePickInteraction,
                            ) {
                                Text("Select")
                            }
                            TakeoffDropdownMenu(
                                expanded = liveMenuExpanded,
                                onDismissRequest = { liveMenuExpanded = false },
                            ) {
                                TakeoffMenuItem(
                                    text = "Auto (best available)",
                                    selected = preferredLiveModel.isBlank(),
                                    onClick = {
                                        liveMenuExpanded = false
                                        onPreferredLiveModelChange("")
                                    },
                                )
                                discoveredModels.liveModels.take(12).forEach { model ->
                                    TakeoffMenuItem(
                                        text = model.shortName,
                                        selected = preferredLiveModel == model.id || preferredLiveModel == model.shortName,
                                        onClick = {
                                            liveMenuExpanded = false
                                            onPreferredLiveModelChange(model.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "decisions_model") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = getGroupedItemShape(4, 5),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.space16),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Decisions & verification model",
                                    style = LocalTakeoffTextStyles.current.listTitle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val decDisplay = preferredDecisionsModel.ifBlank {
                                    discoveredModels.decisionModels.firstOrNull()?.shortName?.let { "Auto ($it)" }
                                        ?: "Auto (best available)"
                                }
                                Text(
                                    text = decDisplay,
                                    style = LocalTakeoffTextStyles.current.mono,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Box {
                                val decPickInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                                FilledTonalButton(
                                    onClick = {
                                        if (discoveredModels.decisionModels.isEmpty() && apiKey.isNotBlank()) {
                                            onRefreshModels()
                                        }
                                        decisionsMenuExpanded = true
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                    interactionSource = decPickInteraction,
                                ) {
                                    Text("Select")
                                }
                                TakeoffDropdownMenu(
                                    expanded = decisionsMenuExpanded,
                                    onDismissRequest = { decisionsMenuExpanded = false },
                                ) {
                                    TakeoffMenuItem(
                                        text = "Auto (best available)",
                                        selected = preferredDecisionsModel.isBlank(),
                                        onClick = {
                                            decisionsMenuExpanded = false
                                            onPreferredDecisionsModelChange("")
                                        },
                                    )
                                    discoveredModels.decisionModels.take(15).forEach { model ->
                                        TakeoffMenuItem(
                                            text = model.shortName,
                                            selected = preferredDecisionsModel == model.shortName || preferredDecisionsModel == model.id,
                                            onClick = {
                                                decisionsMenuExpanded = false
                                                onPreferredDecisionsModelChange(model.shortName)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(Dimens.space10))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val summary = discoveredModels.lastError ?: run {
                                val l = discoveredModels.liveModels.size
                                val d = discoveredModels.decisionModels.size
                                if (l == 0 && d == 0) {
                                    "Tap Refresh to inspect models available on your API key"
                                } else {
                                    "$l Live models and $d Decisions models available on key"
                                }
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(Dimens.space8))
                            val refreshInteraction = rememberTactileInteractionSource(HapticTier.Standard)
                            FilledTonalButton(
                                onClick = onRefreshModels,
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = refreshInteraction,
                            ) {
                                Text("Refresh")
                            }
                        }
                    }
                }
            }
        }
    }
}
