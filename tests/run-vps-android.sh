#!/bin/sh
# Exercises the release APK against a real, loopback-only HTTPS VPS and WebDAV fixture.
set -eu
: "${MOJI_ADB:?}" "${MOJI_TEST_ANDROID_JAR:?}" "${MOJI_TEST_BUILD_TOOLS:?}" "${MOJI_TEST_KEYSTORE:?}" "${MOJI_TEST_KEYPASS_FILE:?}"
: "${MOJI_TEST_USER:?Set the number of a fresh secondary emulator user}" "${MOJI_TEST_APP_APK:?}" "${MOJI_TEST_CLASSES:?Application and Kotlin/OkHttp compilation classpath}"
[ "$("$MOJI_ADB" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] && [ "$MOJI_TEST_USER" -gt 0 ] || { echo 'A disposable secondary emulator user is required'; exit 1; }
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
tmp=$(mktemp -d)
port=
server_pid=
cleanup() {
    if [ -n "$port" ]; then "$MOJI_ADB" reverse --remove "tcp:$port" >/dev/null 2>&1 || true; fi
    if [ -n "$server_pid" ]; then kill "$server_pid" 2>/dev/null || true; fi
    rm -r -- "$tmp"
}
trap cleanup EXIT
openssl req -x509 -newkey rsa:2048 -sha256 -nodes -days 2 -subj /CN=127.0.0.1 -addext subjectAltName=IP:127.0.0.1 -keyout "$tmp/key.pem" -out "$tmp/cert.pem" 2>"$tmp/openssl.log"
python3 "$root/tests/android-vps/https_fixture.py" "$tmp" &
server_pid=$!
while [ ! -s "$tmp/port" ]; do kill -0 "$server_pid"; sleep 0.1; done
port=$(cat "$tmp/port")
cert=$(openssl x509 -in "$tmp/cert.pem" -outform DER | base64 -w0)
"$MOJI_ADB" reverse "tcp:$port" "tcp:$port"
mkdir -p "$tmp/classes" "$tmp/dex"
javac -source 17 -target 17 -cp "$MOJI_TEST_ANDROID_JAR:$MOJI_TEST_CLASSES" -d "$tmp/classes" "$root"/tests/android-vps/*.java
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$MOJI_TEST_BUILD_TOOLS/d8" --min-api 30 --lib "$MOJI_TEST_ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
"$MOJI_TEST_BUILD_TOOLS/aapt" package -f -M "$root/tests/android-vps/AndroidManifest.xml" -I "$MOJI_TEST_ANDROID_JAR" -F "$tmp/test.apk"
(cd "$tmp/dex" && zip -q -u "$tmp/test.apk" classes.dex)
"$MOJI_TEST_BUILD_TOOLS/zipalign" -f 4 "$tmp/test.apk" "$tmp/aligned.apk"
"$MOJI_TEST_BUILD_TOOLS/apksigner" sign --ks "$MOJI_TEST_KEYSTORE" --ks-key-alias "${MOJI_TEST_KEY_ALIAS:-androiddebugkey}" --ks-pass "file:$MOJI_TEST_KEYPASS_FILE" --out "$tmp/signed.apk" "$tmp/aligned.apk"
"$MOJI_ADB" install --no-incremental -r --user "$MOJI_TEST_USER" "$tmp/signed.apk"
case "$("$MOJI_ADB" shell cmd package help)" in
    *--dexopt-compiler-filter*) set -- --dexopt-compiler-filter verify ;;
    *) set -- ;;
esac
installed=$("$MOJI_ADB" shell pm path --user "$MOJI_TEST_USER" app.moji.vault | tr -d '\r' | sed -n '1s/^package://p')
current=
case "$installed" in
    /data/app/*/base.apk) current=$("$MOJI_ADB" shell sha256sum "$installed" | cut -d' ' -f1) ;;
esac
if [ "$current" != "$(sha256sum "$MOJI_TEST_APP_APK" | cut -d' ' -f1)" ]; then
    "$MOJI_ADB" install --no-incremental -r --user "$MOJI_TEST_USER" "$@" "$MOJI_TEST_APP_APK"
fi
if [ "$("$MOJI_ADB" shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ]; then
    "$MOJI_ADB" shell pm grant --user "$MOJI_TEST_USER" app.moji.vault android.permission.POST_NOTIFICATIONS
fi
result=$("$MOJI_ADB" shell am instrument --user "$MOJI_TEST_USER" -e suite "${MOJI_VPS_TEST_SUITE:-all}" -e fixtureHost "https://127.0.0.1:$port" -e fixtureCertificate "$cert" -w -r test.moji.vps/app.moji.vault.VpsContractTest)
printf '%s\n' "$result"
case "$result" in *'INSTRUMENTATION_RESULT: result=PASS:'*'INSTRUMENTATION_CODE: -1'*) ;; *) exit 1 ;; esac
