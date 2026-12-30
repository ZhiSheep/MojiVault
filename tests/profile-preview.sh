#!/bin/sh
# Collect only aggregate frame and process statistics from the preview APK.
set -eu
adb_bin=${MOJI_ADB:-adb}
pkg=app.moji.vault.preview
duration=${1:-30}
case "$duration" in *[!0-9]*|'') exit 2;; esac
"$adb_bin" shell pm path "$pkg" | grep -q '^package:' || { echo 'Install the preview APK first.' >&2; exit 1; }
"$adb_bin" shell am start -W -n "$pkg/app.moji.vault.MainActivity" | grep -E '^(Status|LaunchState|TotalTime|WaitTime):'
memory() {
    "$adb_bin" shell dumpsys meminfo "$pkg" | grep -E 'TOTAL PSS:|TOTAL RSS:|^ +TOTAL +[0-9]+'
}
memory
"$adb_bin" shell dumpsys gfxinfo "$pkg" reset >/dev/null
echo "请在 ${duration} 秒内打开 RSS、滚动列表、进入文章并侧滑返回。"
sleep "$duration"
"$adb_bin" shell dumpsys gfxinfo "$pkg" | grep -E 'Total frames rendered|Janky frames|percentile:|Number Missed Vsync'
memory
