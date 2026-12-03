#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT HUP INT TERM
jar=${KXML_JAR:-}
cache=/tmp/moji-android/gradle-home/caches/modules-2/files-2.1/net.sf.kxml/kxml2
if [ -z "$jar" ] && [ -d "$cache" ]; then jar=$(find "$cache" -name 'kxml2-2.3.0.jar' -print -quit); fi
if [ -z "$jar" ] || [ ! -f "$jar" ]; then printf '%s\n' 'Set KXML_JAR to a kxml2-2.3.0.jar file.' >&2; exit 1; fi
javac -cp "$jar" -d "$out" \
  "$root/tests/svg-icon-stubs/android/graphics/Bitmap.java" \
  "$root/tests/svg-icon-stubs/android/graphics/Canvas.java" \
  "$root/tests/svg-icon-stubs/android/graphics/Color.java" \
  "$root/tests/svg-icon-stubs/android/graphics/Paint.java" \
  "$root/tests/svg-icon-stubs/android/graphics/Typeface.java" \
  "$root/tests/svg-icon-stubs/android/util/Xml.java" \
  "$root/app/src/main/java/app/moji/vault/SafeSvgIcon.java" \
  "$root/tests/java/app/moji/vault/SafeSvgIconTest.java"
java -cp "$out:$jar" app.moji.vault.SafeSvgIconTest
