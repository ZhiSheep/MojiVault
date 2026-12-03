#!/bin/sh
set -eu
task_tmp=$(mktemp -d)
trap 'rm -rf "$task_tmp"' EXIT
javac -d "$task_tmp" app/src/main/java/app/moji/vault/SiteIconViewport.java tests/SiteIconViewportTest.java
java -cp "$task_tmp" app.moji.vault.SiteIconViewportTest
