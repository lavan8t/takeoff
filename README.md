# takeoff

Accessibility-first Android computer-use agent. Built with Kotlin and Jetpack Compose.

## Features

- Reads interactive UI nodes across active windows through `AccessibilityService` with a 150 ms event debounce and incremental tree diffs.
- Grounds clear targets locally via token cosine similarity in `NodeGrounder`, and escalates ambiguous screens to Gemini Decisions with changed subtrees only.
- Streams push-to-talk 16 kHz mono PCM audio to Gemini Live over WebSocket while executing local tool calls (`tap`, `set_text`, `scroll`, `done`).
- Enforces a mic-only trust boundary that blocks `com.android.permissioncontroller`, `com.android.packageinstaller`, and `com.miui.securitycenter`, and gates irreversible taps on voice confirmation.
- Falls back from `ACTION_SET_TEXT` to clipboard write plus `ACTION_PASTE` on Compose and custom editors.
- Tracks stuck loops after three identical tree signatures, caches repeated flows in `MacroCache`, and records inverse actions in `UndoStack`.
- Renders a frameless Material 3 Expressive interface with dynamic Monet palettes, pure black AMOLED mode, variable `Google Sans Flex` typography, and haptic feedback tiers.

## Tech stack

- Language: Kotlin 2.4.21
- UI: Jetpack Compose with Material 3 Expressive (BOM 2026.11.01, Material3 1.5.0)
- Architecture: Single Activity, Navigation 3 (1.2.0), Kotlin Multiplatform `:shared` core with `StateFlow`
- HTTP and WebSocket client: OkHttp 5.5.1
- Serialization: kotlinx-serialization-json 1.8.0
- Coroutines: kotlinx-coroutines-core 1.10.1
- Color engine: Google Material Color Utilities (`material-color-utilities.jar`)

## Project structure

```text
android/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/dev/takeoff/
│   │   │   │   ├── a11y/        # AccessibilityService, tree snapshot, gesture executor
│   │   │   │   ├── audio/       # 16 kHz AudioRecord capture pipeline
│   │   │   │   ├── brain/       # Gemini Live WebSocket, Decisions client, token bucket
│   │   │   │   ├── ui/          # Material 3 Expressive theme, symbols, components, screens
│   │   │   │   └── util/        # IST timestamp formatting helpers
│   │   │   └── res/             # Accessibility config, strings, and themes
│   │   └── test/                # Icon style, separator, and date formatter rule tests
│   └── build.gradle
├── shared/
│   ├── src/
│   │   ├── commonMain/          # UiTree, TreeDiff, ActionContract, NodeGrounder, AgentLoop
│   │   └── commonTest/          # Shared KMP unit tests
│   └── build.gradle.kts
└── build.gradle
```

## Prerequisites

- Android Studio Meerkat or newer
- JDK 17
- Android SDK Platform 37 (compile SDK) and Build Tools 36.0.0
- Minimum Android version: Android 11.0 (API level 30)

## Building from source

1. Clone the repository:
   ```bash
   git clone https://github.com/lavan8t/takeoff.git
   cd takeoff/android
   ```

2. Assemble the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   On Windows PowerShell:
   ```powershell
   .\gradlew.bat assembleDebug
   ```

   The generated APK will be placed in `app/build/outputs/apk/debug/app-debug.apk`.

3. Install directly onto a connected device or emulator:
   ```bash
   ./gradlew installDebug
   ```

## Testing

Run shared KMP unit tests, app unit tests, UI rule checks, and Android lint:
```bash
./gradlew :shared:testAndroidHostTest verifyUi :app:lintDebug
```

## Architecture

Design decisions are recorded in [ADR-0001](docs/adr/0001-android-computer-use-agent.md).
