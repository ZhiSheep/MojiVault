#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$root"
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT HUP INT TERM
javac_bin=${JAVA_HOME:+$JAVA_HOME/bin/}javac
java_bin=${JAVA_HOME:+$JAVA_HOME/bin/}java
find tests/motion-stubs -name '*.java' -type f > "$tmp/sources"
printf '%s\n' app/src/main/java/app/moji/vault/Motion.java app/src/main/java/app/moji/vault/MojiActivity.java app/src/main/java/app/moji/vault/PlatformBackPreview.java app/src/main/java/app/moji/vault/TimeSheetMotion.java app/src/main/java/app/moji/vault/PageTransition.java tests/java/app/moji/vault/MotionRegressionTest.java >> "$tmp/sources"
"$javac_bin" -d "$tmp/classes" @"$tmp/sources"
"$java_bin" -cp "$tmp/classes" app.moji.vault.MotionRegressionTest
