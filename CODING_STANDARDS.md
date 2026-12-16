# Takeoff Coding Standards

Every change must satisfy these 8 rules:

1. **Effect toggles restore the M3 surface**: When gating blur or glass effects behind a toggle, the disabled branch must render a coherent opaque Material 3 surface/container and matching contrast tint (`surfaceContainer*` / `onSurfaceVariant`), never `Modifier` alone or a zero-alpha fallback.
2. **Shared transitions preserve shadows and masks**: Elevated endpoints keep `Modifier.shadow(..., clip = false)` and avoid `OverlayClip(...)` slicing drop shadows or stripping icon masks.
3. **Theme-dependent colours use `LocalAppIsDark.current`**: Never call OS `isSystemInDarkTheme()` directly outside `Theme.kt` and `SettingsScreen.kt`.
4. **Badge and surface contrast**: Text and icons over dynamic or status-tinted fills must maintain readable contrast (`on*Container` token pairs or luminance check) in both light and dark modes.
5. **House UI invariants**:
   - Use Material 3 Expressive components (`TakeoffMotionScheme`, `ButtonDefaults.shapes`, finite specs from `TakeoffMotion`).
   - Start-aligned `TakeoffAppBar.kt` bars and menus (`TakeoffDropdownMenu`, `TakeoffMenuItem`).
   - `Symbols` weight 700 filled icons (`dev.takeoff.ui.icons`).
   - Never use separator/arrow characters (`•`, `·`, `—`, `–`, `→`) in UI code or `strings.xml`.
   - Never use `androidx.compose.material.icons`; always use `dev.takeoff.ui.icons.Symbols`.
   - Never hardcode `Color(0x...)` in UI code outside `ui/theme/`.
6. **Frameless, immersive screens**: Root is `Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background)`. No `Scaffold`, no `TopAppBar`, no solid status-bar scrim. Compute `statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()` and apply to scrolling content (`statusBarTop + 8.dp`).
7. **Format dates/times through shared helpers**: Use `TakeoffDateFormatter` (honouring system 12/24-hour preference and `Asia/Kolkata` / IST defaults in tests).
8. **Pure domain & protocol in `:shared`**: Keep accessibility tree diffing, action protocol, trust boundary, node grounding, and agent state machine in `android/shared` as pure Kotlin Multiplatform code with unit tests.
