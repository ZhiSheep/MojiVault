#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$root/app/src/main/java/app/moji/vault/SelectiveMatcher.java" "$root/tests/java/app/moji/vault/SelectiveMatcherTest.java"
java -cp "$out" app.moji.vault.SelectiveMatcherTest
