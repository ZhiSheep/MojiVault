#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -r -- "$out"' EXIT
cp="${MOJI_KOTLIN_TEST_CLASSES:?}:${MOJI_JAVA_CLASSES:?}:${MOJI_WEBDAV_TEST_CLASSPATH:?}:${MOJI_JSON_TEST_JAR:?}"
javac -cp "$cp" -d "$out" "$root/tests/java/app/moji/vault/CloudSyncTest.java"
node "$root/tests/clip-webcrypto.mjs" "$out/sample"
java -cp "$out:$cp" app.moji.vault.CloudSyncTest "$out/sample"
node "$root/tests/clip-webcrypto.mjs" "$out/sample" verify
