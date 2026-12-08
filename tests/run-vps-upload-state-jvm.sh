#!/bin/sh
set -eu
: "${MOJI_KOTLIN_TEST_CLASSES:?Set the directory with compiled VpsDeviceState classes}"
: "${MOJI_KOTLIN_STDLIB_JAR:?Set the path to the Kotlin standard library jar}"
: "${MOJI_JSON_TEST_JAR:?Set the path to a JSON.org jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -source 17 -target 17 -cp "$MOJI_KOTLIN_TEST_CLASSES:$MOJI_KOTLIN_STDLIB_JAR:$MOJI_JSON_TEST_JAR" -d "$tmp" \
    "$root/tests/vps-upload-stubs/android/content/SharedPreferences.java" \
    "$root/tests/vps-upload-stubs/app/moji/vault/VpsClient.java" \
    "$root/tests/java/app/moji/vault/VpsUploadStateTest.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp:$MOJI_KOTLIN_TEST_CLASSES:$MOJI_KOTLIN_STDLIB_JAR:$MOJI_JSON_TEST_JAR" app.moji.vault.VpsUploadStateTest
