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
javac -cp "$cp" -d "$out" "$root/tests/java/app/moji/vault/LibraryCacheTest.java"
java -cp "$out:$cp" app.moji.vault.LibraryCacheTest "$out"
javac -cp "$cp" -d "$out" "$root/tests/java/app/moji/vault/FusionFeedTest.java"
java -cp "$out:$cp" app.moji.vault.FusionFeedTest "$out"
javac -cp "$cp" -d "$out" "$root/tests/java/app/moji/vault/StudioClientTest.java"
if command -v ffmpeg >/dev/null 2>&1; then
    ffmpeg -loglevel error -f lavfi -i anullsrc=r=16000:cl=mono -t 0.4 -c:a aac "$out/sample.m4a"
else
    printf 'fixture' > "$out/sample.m4a"
fi
java -cp "$out:$cp" app.moji.vault.StudioClientTest "$out/sample.m4a"
