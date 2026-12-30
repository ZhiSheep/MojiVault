#!/bin/sh
set -eu
: "${MOJI_FEED_CLASSES:?Set MOJI_FEED_CLASSES to compiled app Kotlin classes}"
: "${MOJI_TEST_JSON_JAR:?Set MOJI_TEST_JSON_JAR to an org.json JVM jar}"
: "${MOJI_KOTLIN_STDLIB:?Set MOJI_KOTLIN_STDLIB to the Kotlin stdlib jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
cp="$MOJI_FEED_CLASSES:$MOJI_TEST_JSON_JAR:$MOJI_KOTLIN_STDLIB"
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -source 17 -target 17 -cp "$cp" -d "$tmp" "$root/tests/java/app/moji/vault/FeedLogicTest.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp:$cp" app.moji.vault.FeedLogicTest
