#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -r -- "$out"' EXIT
cp="${MOJI_KOTLIN_TEST_CLASSES:?}:${MOJI_JAVA_CLASSES:?}:${MOJI_WEBDAV_TEST_CLASSPATH:?}:${MOJI_JSON_TEST_JAR:?}"
javac -cp "$cp" -d "$out" "$root/tests/java/app/moji/vault/ServerContractTest.java"
java -cp "$out:$cp" app.moji.vault.ServerContractTest
