#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
javac -encoding UTF-8 -d "$dir" app/src/main/java/app/moji/vault/DesignTokens.java tests/java/app/moji/vault/DesignTokensTest.java
java -cp "$dir" app.moji.vault.DesignTokensTest
