#!/bin/sh
# Exercises system binding and real notification delivery on a disposable emulator.
set -eu
: "${MOJI_TEST_ANDROID_JAR:?Set MOJI_TEST_ANDROID_JAR to Android's android.jar}"
: "${MOJI_TEST_BUILD_TOOLS:?Set MOJI_TEST_BUILD_TOOLS to the Android build-tools directory}"
: "${MOJI_TEST_KEYSTORE:?Set MOJI_TEST_KEYSTORE to the installed app's signing keystore}"
: "${MOJI_TEST_KEYPASS_FILE:?Set MOJI_TEST_KEYPASS_FILE to the signing password file}"
: "${MOJI_ADB:?Set MOJI_ADB to adb}"
alias_name=${MOJI_TEST_KEY_ALIAS:-androiddebugkey}
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
if [ "$("$MOJI_ADB" shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]; then
    printf '%s\n' 'This integration test requires a disposable Android emulator.' >&2; exit 1
fi
sdk=$("$MOJI_ADB" shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$sdk" -lt 34 ]; then
    printf '%s\n' 'The stale-binding reset test requires Android 14 or newer.' >&2; exit 1
fi
if "$MOJI_ADB" shell pm path test.moji.reconnect | rg -q '^package:'; then
    printf '%s\n' 'The test package already exists; refusing to replace it.' >&2; exit 1
fi
enabled=$("$MOJI_ADB" shell settings get secure enabled_notification_listeners | tr -d '\r')
case ":$enabled:" in
    *:app.moji.vault/app.moji.vault.InboxListener:*|*:app.moji.vault/.InboxListener:*) ;;
    *) printf '%s\n' 'Enable notification access for Moji on the emulator before running.' >&2; exit 1 ;;
esac
tmp=$(mktemp -d)
installed=0
cleanup() {
    if [ "$installed" = 1 ]; then "$MOJI_ADB" uninstall test.moji.reconnect >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT HUP INT TERM
mkdir -p "$tmp/classes" "$tmp/dex"
javac -source 17 -target 17 -cp "$MOJI_TEST_ANDROID_JAR" -d "$tmp/classes" "$root/tests/android-listener/ListenerTest.java" "$root/tests/android-listener/Publisher.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$MOJI_TEST_BUILD_TOOLS/d8" --lib "$MOJI_TEST_ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
"$MOJI_TEST_BUILD_TOOLS/aapt" package -f --min-sdk-version 30 --target-sdk-version 35 -M "$root/tests/android-listener/AndroidManifest.xml" -I "$MOJI_TEST_ANDROID_JAR" -F "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q -u "$tmp/unsigned.apk" classes.dex)
"$MOJI_TEST_BUILD_TOOLS/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$MOJI_TEST_BUILD_TOOLS/apksigner" sign --ks "$MOJI_TEST_KEYSTORE" --ks-key-alias "$alias_name" --ks-pass "file:$MOJI_TEST_KEYPASS_FILE" --out "$tmp/test.apk" "$tmp/aligned.apk"
"$MOJI_ADB" install "$tmp/test.apk" >/dev/null
installed=1
"$MOJI_ADB" shell pm grant test.moji.reconnect android.permission.POST_NOTIFICATIONS
result=$("$MOJI_ADB" shell am instrument -w -r test.moji.reconnect/.ListenerTest)
printf '%s\n' "$result"
case "$result" in
    *'INSTRUMENTATION_RESULT: result=PASS:'*'INSTRUMENTATION_CODE: 0'*) ;;
    *) exit 1 ;;
esac
