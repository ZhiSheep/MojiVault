#!/bin/sh
set -eu
: "${MOJI_JSON_TEST_JAR:?Set the path to a JSON.org jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -source 17 -target 17 -cp "$MOJI_JSON_TEST_JAR" -d "$tmp" \
    "$root/tests/vault-stubs/android/content/Context.java" \
    "$root/tests/vault-stubs/android/util/AtomicFile.java" \
    "$root/tests/vault-stubs/app/moji/vault/DeviceVaultKey.java" \
    "$root/app/src/main/java/app/moji/vault/WebAddress.java" \
    "$root/app/src/main/java/app/moji/vault/VaultStore.java" \
    "$root/app/src/main/java/app/moji/vault/VaultSearch.java" \
    "$root/tests/java/app/moji/vault/VaultWebsiteTest.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp:$MOJI_JSON_TEST_JAR" app.moji.vault.VaultWebsiteTest
