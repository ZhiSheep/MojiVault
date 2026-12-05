#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$root"
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
javac_bin=${JAVA_HOME:+$JAVA_HOME/bin/}javac
java_bin=${JAVA_HOME:+$JAVA_HOME/bin/}java
rg --files tests/listener-recovery-stubs | rg '\.java$' > "$tmp/sources"
printf '%s\n' app/src/main/java/app/moji/vault/ListenerRecovery.java tests/java/app/moji/vault/ListenerRecoveryTest.java >> "$tmp/sources"
"$javac_bin" -d "$tmp/classes" @"$tmp/sources"
"$java_bin" -cp "$tmp/classes" app.moji.vault.ListenerRecoveryTest
