#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
javac -d "$out" "$root/tests/site-icon-stubs/android/graphics/Bitmap.java" \
  "$root/tests/site-icon-stubs/android/graphics/BitmapFactory.java" \
  "$root/app/src/main/java/app/moji/vault/SiteIconVisibility.java" \
  "$root/app/src/main/java/app/moji/vault/SiteIconDecoder.java" \
  "$root/tests/java/app/moji/vault/SiteIconDecoderTest.java"
java -cp "$out" app.moji.vault.SiteIconDecoderTest
