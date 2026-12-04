#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/app/src/main/java/app/moji/vault/DateMath.java" "$root/app/src/main/java/app/moji/vault/TimeProgressMath.java" "$root/app/src/main/java/app/moji/vault/TimeSkyMath.java" "$root/tests/java/app/moji/vault/TimeProgressMathTest.java" "$root/tests/java/app/moji/vault/TimeSkyMathTest.java"
java -cp "$out" app.moji.vault.TimeProgressMathTest
java -cp "$out" app.moji.vault.TimeSkyMathTest
