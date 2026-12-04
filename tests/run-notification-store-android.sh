#!/bin/sh
# Run against a disposable emulator with Moji already installed. The test APK
# must use the same signing key as that installation to access its process.
set -eu
: "${MOJI_TEST_ANDROID_JAR:?Set MOJI_TEST_ANDROID_JAR to the Android platform android.jar}"
: "${MOJI_TEST_BUILD_TOOLS:?Set MOJI_TEST_BUILD_TOOLS to an Android build-tools directory}"
: "${MOJI_TEST_KEYSTORE:?Set MOJI_TEST_KEYSTORE to the test device app signing keystore}"
: "${MOJI_TEST_KEYPASS_FILE:?Set MOJI_TEST_KEYPASS_FILE to a file containing the keystore password}"
: "${MOJI_ADB:?Set MOJI_ADB to adb}"
alias_name=${MOJI_TEST_KEY_ALIAS:-androiddebugkey}
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
device_kind=$("$MOJI_ADB" shell getprop ro.kernel.qemu | tr -d '\r')
if [ "$device_kind" != 1 ]; then
    printf '%s\n' 'This integration test requires a disposable Android emulator.' >&2
    exit 1
fi
if "$MOJI_ADB" shell pm path test.moji.store | rg -q '^package:'; then
    printf '%s\n' 'Remove the existing test.moji.store test app before running.' >&2
    exit 1
fi
tmp=$(mktemp -d)
enabled=$("$MOJI_ADB" shell settings get secure enabled_notification_listeners | tr -d '\r')
restore_listener=0
case ":$enabled:" in
    *:app.moji.vault/app.moji.vault.InboxListener:*|*:app.moji.vault/.InboxListener:*) restore_listener=1 ;;
esac
installed=0
cleanup() {
    if [ "$installed" = 1 ]; then "$MOJI_ADB" uninstall test.moji.store >/dev/null 2>&1 || true; fi
    if [ "$restore_listener" = 1 ]; then "$MOJI_ADB" shell cmd notification allow_listener app.moji.vault/.InboxListener >/dev/null 2>&1 || true; fi
    rm -rf "$tmp"
}
trap cleanup EXIT HUP INT TERM
mkdir -p "$tmp/classes" "$tmp/dex"
javac -source 17 -target 17 -cp "$MOJI_TEST_ANDROID_JAR" -d "$tmp/classes" "$root/tests/android-notification/StoreTest.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$MOJI_TEST_BUILD_TOOLS/d8" --lib "$MOJI_TEST_ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
"$MOJI_TEST_BUILD_TOOLS/aapt" package -f --min-sdk-version 30 --target-sdk-version 35 -M "$root/tests/android-notification/AndroidManifest.xml" -I "$MOJI_TEST_ANDROID_JAR" -F "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q -u "$tmp/unsigned.apk" classes.dex)
"$MOJI_TEST_BUILD_TOOLS/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$MOJI_TEST_BUILD_TOOLS/apksigner" sign --ks "$MOJI_TEST_KEYSTORE" --ks-key-alias "$alias_name" --ks-pass "file:$MOJI_TEST_KEYPASS_FILE" --out "$tmp/test.apk" "$tmp/aligned.apk"
"$MOJI_ADB" shell cmd notification disallow_listener app.moji.vault/.InboxListener
"$MOJI_ADB" install "$tmp/test.apk" >/dev/null
installed=1
result=$("$MOJI_ADB" shell am instrument -w -r test.moji.store/.StoreTest)
printf '%s\n' "$result"
case "$result" in
    *'INSTRUMENTATION_RESULT: result=PASS:'*'INSTRUMENTATION_CODE: 0'*) ;;
    *) exit 1 ;;
esac
