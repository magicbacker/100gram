#!/usr/bin/env bash
# 100gram local release build for Linux / WSL2 (Ubuntu 22.04+). Author: Tool Exe.
# Usage: API_ID=123456 API_HASH=abcdef... ./Tools/100gram/build-local.sh
set -euo pipefail
: "${API_ID:?export API_ID from https://my.telegram.org/apps}"
: "${API_HASH:?export API_HASH from https://my.telegram.org/apps}"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  mkdir -p "$SDK/cmdline-tools" && cd /tmp
  curl -fsSLo cmdline.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  unzip -q -o cmdline.zip -d "$SDK/cmdline-tools" && mv -f "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest" && cd -
fi
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null
"$SDK/cmdline-tools/latest/bin/sdkmanager" "build-tools;37.0.0" "ndk;27.3.13750724" "platforms;android-37.0" "cmake;3.22.1"
git submodule update --init --recursive --depth 1
{
  echo "sdk.dir=$SDK"
  echo "apiId=$API_ID"
  echo "apiHash=$API_HASH"
  echo "mapsApiKey=${MAPS_API_KEY:-}"; echo "sentryDsn="; echo "helperBotId=0"; echo "helperBotUsername="
  [ -n "${STORE_FILE:-}" ] && echo "storeFile=$STORE_FILE" && echo "storePassword=$STORE_PASSWORD" && echo "keyAlias=$KEY_ALIAS" && echo "keyPassword=$KEY_PASSWORD"
} > local.properties
[ -f TMessagesProj_App/google-services.json ] || bash Tools/100gram/placeholder-google-services.sh > TMessagesProj_App/google-services.json
./gradlew :TMessagesProj_App:assembleRelease
ls -la TMessagesProj_App/build/outputs/apk/release/
