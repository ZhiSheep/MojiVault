#!/bin/sh
set -eu
: "${MOJI_KOTLIN_TEST_CLASSES:?Set the directory with compiled LocalVersions classes}"
: "${MOJI_KOTLIN_STDLIB_JAR:?Set the path to the Kotlin standard library jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -source 17 -target 17 -cp "$MOJI_KOTLIN_TEST_CLASSES:$MOJI_KOTLIN_STDLIB_JAR" -d "$tmp" \
    "$root/tests/retention-stubs/android/content/Context.java" \
    "$root/tests/retention-stubs/android/content/SharedPreferences.java" \
    "$root/tests/retention-stubs/app/moji/vault/DavConnection.java" \
    "$root/tests/retention-stubs/app/moji/vault/VpsLink.java" \
    "$root/tests/java/app/moji/vault/LocalVersionsTest.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp:$MOJI_KOTLIN_TEST_CLASSES:$MOJI_KOTLIN_STDLIB_JAR" app.moji.vault.LocalVersionsTest
