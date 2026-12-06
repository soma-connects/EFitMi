#!/usr/bin/env bash
# Installs the Android SDK pieces the :app module needs, on Linux (for example
# the cloud sandbox, which is wiped between sessions), and points Gradle at it.
#
# On your own Windows/Mac machine do NOT use this: install Android Studio, which
# downloads the same pieces and writes local.properties for you.
#
# Safe to re-run. Needs a JDK (JAVA_HOME or `java` on PATH), curl and unzip, and
# network access to dl.google.com.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/android-sdk}"

# Google's command-line tools release. This number changes when Google ships a
# new one; the current file name is listed in
# https://dl.google.com/android/repository/repository2-3.xml
CMDLINE_TOOLS_ZIP="commandlinetools-linux-17093898_latest.zip"

# What :app needs. compileSdk 37.2 is set in app/build.gradle.kts; build-tools
# is the version the Android Gradle Plugin asks for.
PACKAGES=("platform-tools" "platforms;android-37.2" "build-tools;36.0.0")

here="$(cd "$(dirname "$0")/.." && pwd)"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  echo "downloading command-line tools..."
  curl -fSL --retry 4 -o "$tmp/tools.zip" "https://dl.google.com/android/repository/$CMDLINE_TOOLS_ZIP"
  mkdir -p "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest"
  unzip -q "$tmp/tools.zip" -d "$tmp/unzipped"
  mv "$tmp/unzipped/cmdline-tools" "$SDK/cmdline-tools/latest"
fi

echo "installing: ${PACKAGES[*]}"
# `yes` answers the licence prompt. By running this you accept Google's Android
# SDK licence terms (https://developer.android.com/studio/terms).
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "${PACKAGES[@]}" >/dev/null || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --list_installed 2>/dev/null | grep -E "platform-tools|platforms/|build-tools/"

# Gradle finds the SDK through this file (it is gitignored).
echo "sdk.dir=$SDK" > "$here/local.properties"
echo "wrote $here/local.properties -> $SDK"
