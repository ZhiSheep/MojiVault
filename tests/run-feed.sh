#!/bin/sh
set -eu
out=$(mktemp -d)
trap 'rm -r -- "$out"' EXIT
cp=${MOJI_WEBDAV_TEST_CLASSPATH:?Set OkHttp, Okio and Kotlin stdlib classpath}
javac -cp "$cp" -d "$out" app/src/main/java/app/moji/vault/FeedXml.java tests/java/app/moji/vault/FeedXmlTest.java
java -cp "$out:$cp" app.moji.vault.FeedXmlTest
