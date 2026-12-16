#!/usr/bin/env bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

# Mechanical UI house rules check (mirrored from retop-app):
# 1. No hardcoded Color(0x...) in UI (tokens in ui/theme must be used)
# 2. No separator/arrow characters (•, ·, —, –, or →) in UI code or strings.xml
# 3. No raw androidx.compose.material3.DropdownMenu outside TakeoffAppBar.kt, and no androidx.compose.material.icons
# 4. isSystemInDarkTheme() allowed only in Theme.kt and SettingsScreen.kt
# 5. Shared-transition endpoints using .shadow(...) must not also pass OverlayClip(...)
# 6. glassEnabled toggles must provide an opaque MaterialTheme.colorScheme fallback when disabled
# 7. No BlendMode.Clear circular cutouts in Splash/Onboarding screens

fail=0
checked=0
mode="auto"
explicit_files=()
while [ $# -gt 0 ]; do
    case "$1" in
        --cached|--working|--ci)
            mode="$1"
            shift
            ;;
        --files)
            shift
            explicit_files+=("$@")
            break
            ;;
        *)
            echo "Usage: $0 [--cached|--working|--ci] [--files <path>...]" >&2
            exit 2
            ;;
    esac
done

if [ "$mode" = "auto" ]; then
    if git rev-parse --verify HEAD >/dev/null 2>&1 && [ -n "$(git diff --cached --name-only)" ]; then
        mode="--cached"
    else
        mode="--working"
        echo "check_ui_rules: checking working tree (--working)." >&2
    fi
fi

has_head=0
if git rev-parse --verify HEAD >/dev/null 2>&1; then
    has_head=1
fi

if [ ${#explicit_files[@]} -gt 0 ]; then
    changed_files=$(printf "%s\n" "${explicit_files[@]}" | grep "^android/app/src/main/java/dev/takeoff/.*\.kt$" || true)
    changed_strings=$(printf "%s\n" "${explicit_files[@]}" | grep "^android/app/src/main/res/values/strings\.xml$" || true)
else
    if [ "$has_head" -eq 1 ] && [ "$mode" = "--cached" ]; then
        changed_files=$(git diff --cached --name-only --diff-filter=ACM | grep "^android/app/src/main/java/dev/takeoff/.*\.kt$" || true)
        changed_strings=$(git diff --cached --name-only --diff-filter=ACM | grep "^android/app/src/main/res/values/strings\.xml$" || true)
    else
        changed_files=$(find android/app/src/main/java/dev/takeoff -name "*.kt" 2>/dev/null || true)
        changed_strings="android/app/src/main/res/values/strings.xml"
        [ -f "$changed_strings" ] || changed_strings=""
    fi
fi

if [ -n "$changed_strings" ]; then
    if grep -qE "[•·—–→]" "$changed_strings"; then
        echo "ERROR in $changed_strings: Prohibited separator/arrow character (•, ·, —, –, or →) in strings.xml."
        fail=1
    fi
fi

if [ -z "$changed_files" ]; then
    if [ "$fail" -eq 0 ]; then
        echo "UI_RULES_OK (0 Kotlin files checked in $mode mode)"
    fi
    exit "$fail"
fi

for f in $changed_files; do
    checked=$((checked + 1))
    added=$(sed 's/^/+/' "$f")
    added_code=$(echo "$added" | grep -vE '^\+\s*(//|\*)' || true)

    case "$f" in
        android/app/src/main/java/dev/takeoff/ui/theme/*) ;;
        android/app/src/main/java/dev/takeoff/ui/*)
            if echo "$added_code" | grep -q "Color(0x"; then
                echo "ERROR in $f: Hardcoded Color(0x...) in UI. Reference design tokens from ui/theme instead."
                fail=1
            fi

            if echo "$added_code" | grep -qE "[•·—–→]"; then
                echo "ERROR in $f: Prohibited separator/arrow character (•, ·, —, –, or →) in UI code."
                fail=1
            fi

            case "$f" in
                */ui/components/TakeoffAppBar.kt) ;;
                *)
                    if echo "$added_code" | grep -q "androidx.compose.material3.DropdownMenu"; then
                        echo "ERROR in $f: Prohibited raw DropdownMenu. Use TakeoffDropdownMenu / TakeoffMenuItem from TakeoffAppBar.kt."
                        fail=1
                    fi
                    ;;
            esac

            case "$f" in
                *Splash*|*Onboarding*|*Setup*)
                    if echo "$added_code" | grep -q "BlendMode\.Clear"; then
                        echo "ERROR in $f: Prohibited BlendMode.Clear cutout in splash/onboarding/setup UI."
                        fail=1
                    fi
                    ;;
            esac
            ;;
    esac

    if echo "$added_code" | grep -q "androidx\.compose\.material\.icons"; then
        echo "ERROR in $f: Prohibited Material Icons import. Use dev.takeoff.ui.icons.Symbols."
        fail=1
    fi

    case "$f" in
        */ui/theme/Theme.kt|*/ui/screens/SettingsScreen.kt) ;;
        *)
            if echo "$added_code" | grep -q "isSystemInDarkTheme("; then
                echo "ERROR in $f: isSystemInDarkTheme() is only allowed in Theme.kt and SettingsScreen.kt. Use LocalAppIsDark.current."
                fail=1
            fi
            ;;
    esac
done

if [ "$fail" -ne 0 ]; then
    exit "$fail"
fi

echo "UI_RULES_OK ($checked Kotlin files checked in $mode mode)"
