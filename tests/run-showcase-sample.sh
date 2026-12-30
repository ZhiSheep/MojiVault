#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/app/src/main/java/app/moji/vault/SubscriptionMath.java" "$root/app/src/main/java/app/moji/vault/ReminderTiming.java" "$root/tests/java/app/moji/vault/ShowcaseSampleTest.java"
java -cp "$out" app.moji.vault.ShowcaseSampleTest
