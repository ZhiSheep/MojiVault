#!/usr/bin/env bash
# Run once on the owner's trusted computer with GitHub CLI, OpenSSL and JDK 17+.
set -euo pipefail
umask 077
repo=ZhiSheep/MojiVault
secret=MOJI_SIGNING_BUNDLE_V1
dir="$HOME/.moji-signing"
existing=$(gh secret list -R "$repo" --json name --jq '.[].name')
if grep -qx "$secret" <<<"$existing"; then
  echo "签名已配置，停止以免覆盖。"
  exit 1
fi
mkdir -p "$dir"
if [[ ! -e "$dir/key.p12" && ! -e "$dir/pass" ]]; then
  openssl rand -hex 32 > "$dir/pass"
  keytool -genkeypair -keystore "$dir/key.p12" -storetype PKCS12 -storepass:file "$dir/pass" \
    -alias moji -keyalg RSA -keysize 3072 -validity 15000 -dname "CN=MojiVault Release"
fi
keytool -list -keystore "$dir/key.p12" -storepass:file "$dir/pass" -alias moji
echo "请将 $dir 中的 key.p12 和 pass 分开安全备份，GitHub 不支持取回密钥。"
{ tr -d '\r\n' < "$dir/pass"; printf .; base64 < "$dir/key.p12" | tr -d '\r\n'; } |
  gh secret set "$secret" -R "$repo"
echo "已配置，前往 GitHub Actions → MojiVault Android → Run workflow 手动签名。"
