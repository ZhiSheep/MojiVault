#!/bin/sh
set -eu
: "${MOJI_TEST_ANDROID_JAR:?Set MOJI_TEST_ANDROID_JAR}"
: "${MOJI_TEST_BUILD_TOOLS:?Set MOJI_TEST_BUILD_TOOLS}"
: "${MOJI_TEST_KEYSTORE:?Set MOJI_TEST_KEYSTORE}"
: "${MOJI_TEST_KEYPASS_FILE:?Set MOJI_TEST_KEYPASS_FILE}"
: "${MOJI_ADB:?Set MOJI_ADB}"
alias_name=${MOJI_TEST_KEY_ALIAS:-androiddebugkey}
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
[ "$("$MOJI_ADB" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { printf '%s\n' 'Use a disposable emulator.' >&2; exit 1; }
if "$MOJI_ADB" shell pm path test.moji.workbench | rg -q '^package:'; then printf '%s\n' 'Test package already installed.' >&2; exit 1; fi
tmp=$(mktemp -d); installed=0
cleanup(){ if [ "$installed" = 1 ]; then "$MOJI_ADB" uninstall test.moji.workbench >/dev/null 2>&1 || true; fi; rm -r -- "$tmp"; }
trap cleanup EXIT HUP INT TERM
mkdir -p "$tmp/classes" "$tmp/dex"
javac -source 17 -target 17 -cp "$MOJI_TEST_ANDROID_JAR" -d "$tmp/classes" "$root/tests/android-workbench/WorkbenchTest.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$MOJI_TEST_BUILD_TOOLS/d8" --lib "$MOJI_TEST_ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
"$MOJI_TEST_BUILD_TOOLS/aapt" package -f --min-sdk-version 30 --target-sdk-version 35 -M "$root/tests/android-workbench/AndroidManifest.xml" -I "$MOJI_TEST_ANDROID_JAR" -F "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q -u "$tmp/unsigned.apk" classes.dex)
"$MOJI_TEST_BUILD_TOOLS/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$MOJI_TEST_BUILD_TOOLS/apksigner" sign --ks "$MOJI_TEST_KEYSTORE" --ks-key-alias "$alias_name" --ks-pass "file:$MOJI_TEST_KEYPASS_FILE" --out "$tmp/test.apk" "$tmp/aligned.apk"
"$MOJI_ADB" install --no-incremental "$tmp/test.apk" >/dev/null; installed=1
if [ "${MOJI_WORKBENCH_LAYOUT_ONLY:-0}" = 1 ]; then
    result=$("$MOJI_ADB" shell am instrument -w -r -e layout_only true test.moji.workbench/.WorkbenchTest)
elif [ "${MOJI_WORKBENCH_PROBE_ONLY:-0}" = 1 ]; then
    result=$("$MOJI_ADB" shell am instrument -w -r -e probe_only true test.moji.workbench/.WorkbenchTest)
else
    result=$("$MOJI_ADB" shell am instrument -w -r test.moji.workbench/.WorkbenchTest)
fi
printf '%s\n' "$result"
case "$result" in *'INSTRUMENTATION_RESULT: result=PASS:'*'INSTRUMENTATION_CODE: 0'*) ;; *) exit 1 ;; esac
