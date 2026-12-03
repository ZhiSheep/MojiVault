#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/app/src/main/java/app/moji/vault/NotificationRetention.java" "$root/tests/java/app/moji/vault/NotificationRetentionTest.java"
java -cp "$out" app.moji.vault.NotificationRetentionTest
