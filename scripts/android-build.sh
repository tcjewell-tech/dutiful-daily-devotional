#!/usr/bin/env bash
# Builds and checks the Android app the way CI does (macOS, Linux, or Git Bash on Windows).
#
#   scripts/android-build.sh                 every step, in order
#   scripts/android-build.sh guard           only the named steps
#
# Steps:
#   texts        devotional references match the bundled texts (skipped when Python is missing)
#   guard        no networking code or web addresses in android/app/src/main
#   build        unit tests, lint, debug and release APKs
#   permissions  neither APK requests any permission
#
# CI (.github/workflows/android.yml) runs "guard" and "permissions" from this file, so the rules live in one place.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)

fail() {
    echo "error: $*" >&2
    exit 1
}

texts() {
    local python
    python=$(command -v python3 || command -v python || true)
    if [ -z "$python" ]; then
        echo "Python not found; skipping the text check."
        return
    fi
    "$python" -I "$ROOT/scripts/check_texts.py"
}

guard() {
    local banned='java\.net|javax\.net|Https?URLConnection|okhttp|retrofit|ktor|volley|WebView|android\.webkit|Socket|DatagramChannel|DownloadManager|ConnectivityManager|HttpEngine|Cronet|androidx\.browser|CustomTabs|https?://'
    local hits
    cd "$ROOT/android/app/src/main"
    # XML has to declare Android schema namespaces; strip only exact xmlns attributes before searching.
    hits=$(
        grep -rniE "$banned" --include='*.kt' --include='*.java' . || true
        grep -rniE "$banned" --include='*.xml' . \
            | sed -E 's#xmlns:[A-Za-z0-9_-]+="http://schemas\.android\.com/(apk/res/android|apk/res-auto|tools|aapt)"##g' \
            | grep -iE "$banned" || true
    )
    cd "$ROOT"
    if [ -n "$hits" ]; then
        echo "$hits"
        fail "networking APIs or web addresses found in android/app/src/main (the app is offline by design)."
    fi
    echo "No networking code in android/app/src/main."
}

# Prints the major version of the JDK at $1, or nothing if it is not a JDK.
java_major() {
    [ -f "$1/release" ] || return 0
    sed -n 's/^JAVA_VERSION="\([0-9]*\).*/\1/p' "$1/release"
}

# Gradle needs Java 17 to 25: use JAVA_HOME if it fits, then Android Studio's bundled JDK, then java on PATH.
find_java() {
    local candidates=("${JAVA_HOME:-}"
        "/Applications/Android Studio.app/Contents/jbr/Contents/Home"
        "$HOME/android-studio/jbr" "/opt/android-studio/jbr" "/snap/android-studio/current/jbr"
        "${PROGRAMFILES:-}/Android/Android Studio/jbr")
    if command -v java >/dev/null 2>&1; then
        candidates+=("$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.home = //p' | tr -d '\r')")
    fi
    local home major
    for home in "${candidates[@]}"; do
        [ -n "$home" ] || continue
        major=$(java_major "$home")
        if [ -n "$major" ] && [ "$major" -ge 17 ] && [ "$major" -le 25 ]; then
            export JAVA_HOME="$home"
            echo "Java $major: $JAVA_HOME"
            return
        fi
    done
    fail "no Java 17 to 25 found. Install Android Studio or set JAVA_HOME."
}

find_sdk() {
    local sdk
    for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" \
        "${LOCALAPPDATA:-}/Android/Sdk"; do
        if [ -n "$sdk" ] && [ -d "$sdk/build-tools" ]; then
            export ANDROID_HOME="$sdk"
            echo "Android SDK: $ANDROID_HOME"
            return
        fi
    done
    fail "Android SDK not found. Install it with Android Studio or set ANDROID_HOME."
}

build() {
    find_java
    find_sdk
    cd "$ROOT/android"
    ./gradlew testDebugUnitTest compileDebugAndroidTestKotlin lintDebug assembleDebug assembleRelease --no-daemon
    cd "$ROOT"
}

permissions() {
    find_sdk
    local aapt2 apk listed pkg allowed bad=0
    aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
    for apk in "$ROOT"/android/app/build/outputs/apk/debug/*.apk "$ROOT"/android/app/build/outputs/apk/release/*.apk; do
        [ -f "$apk" ] || fail "no APK at $apk. Run the build step first."
        listed=$("$aapt2" dump permissions "$apk" | tr -d '\r')
        echo "${apk#"$ROOT"/}"
        echo "$listed" | sed 's/^/    /'
        pkg=$(printf '%s\n' "$listed" | sed -n 's/^package:[[:space:]]*\([A-Za-z0-9_.]*\).*/\1/p' | head -n 1)
        [ -n "$pkg" ] || fail "could not parse package name from aapt2 output for $apk."
        # androidx adds one private permission scoped to this package (DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION);
        # it grants nothing. Any other uses-permission or uses-implied-permission fails.
        allowed="uses-permission: name='${pkg}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'"
        if printf '%s\n' "$listed" | grep -E 'uses-(implied-)?permission' | grep -Fxv "$allowed" >/dev/null; then
            bad=1
        fi
    done
    [ "$bad" -eq 0 ] || fail "an APK requests a permission. The app must request none."
    echo "Neither APK requests a permission."
}

[ $# -gt 0 ] || set -- texts guard build permissions
for step in "$@"; do
    case "$step" in
        texts | guard | build | permissions) "$step" ;;
        *) fail "unknown step '$step' (use texts, guard, build or permissions)." ;;
    esac
done
