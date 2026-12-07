#!/bin/sh
set -eu
: "${MOJI_WEBDAV_TEST_CLASSPATH:?Set the OkHttp, Okio and Kotlin standard library classpath}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -source 17 -target 17 -cp "$MOJI_WEBDAV_TEST_CLASSPATH" -d "$tmp" \
    "$root/tests/webdav-stubs/app/moji/vault/VpsClientKt.java" \
    "$root/app/src/main/java/app/moji/vault/WebDavClient.java" \
    "$root/tests/java/app/moji/vault/WebDavClientTest.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp:$MOJI_WEBDAV_TEST_CLASSPATH" app.moji.vault.WebDavClientTest
