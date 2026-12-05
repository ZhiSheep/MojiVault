#!/bin/sh
set -eu
build_dir=$(mktemp -d "${TMPDIR:-/tmp}/moji-subscription-test.XXXXXX")
trap 'rm -rf "$build_dir"' EXIT
javac -d "$build_dir" app/src/main/java/app/moji/vault/SubscriptionMath.java tests/java/app/moji/vault/SubscriptionMathTest.java
java -cp "$build_dir" app.moji.vault.SubscriptionMathTest
