#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/app/src/main/java/app/moji/vault/WebAddress.java" "$root/app/src/main/java/app/moji/vault/SharedText.java" "$root/tests/java/app/moji/vault/SharedTextTest.java"
java -cp "$out" app.moji.vault.SharedTextTest
