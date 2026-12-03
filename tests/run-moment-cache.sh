#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/tests/moment-stubs/android/content/Context.java" "$root/tests/moment-stubs/android/graphics/Bitmap.java" "$root/tests/moment-stubs/android/graphics/BitmapFactory.java" "$root/tests/moment-stubs/android/util/AtomicFile.java" "$root/app/src/main/java/app/moji/vault/MomentCache.java" "$root/tests/java/app/moji/vault/MomentCacheTest.java"
java -cp "$out" app.moji.vault.MomentCacheTest
