#!/usr/bin/env bash
# Build a signed, installable release. Use the same private key for upgrades.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME}"
bt="$sdk/build-tools/${ANDROID_BUILD_TOOLS:-35.0.0}"
keys="${MEADOW_SIGNING_DIR:-.signing}"
if [[ ! -s "$keys/meadow.p12" || ! -s "$keys/password" ]]; then
  echo "Expected an existing PKCS#12 key in $keys/meadow.p12 and its password in $keys/password" >&2
  exit 1
fi
./gradlew :app:assembleRelease "$@"
unsigned=app/build/outputs/apk/release/app-release-unsigned.apk
version=$("$bt/aapt" dump badging "$unsigned" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")
: "${version:?Cannot read version}"
name="ZhuLeGeZhu-$version.apk"
mkdir -p dist build/checksums
"$bt/zipalign" -f -P 16 4 "$unsigned" build/meadow-aligned.apk
"$bt/apksigner" sign --ks "$keys/meadow.p12" --ks-key-alias meadow \
  --ks-pass "file:$keys/password" --v4-signing-enabled false \
  --out "dist/$name" build/meadow-aligned.apk
"$bt/zipalign" -c -P 16 4 "dist/$name"
"$bt/apksigner" verify --verbose --print-certs "dist/$name"
permissions=$("$bt/aapt" dump permissions "dist/$name")
printf '%s\n' "$permissions"
if grep -q '^uses-permission' <<<"$permissions"; then
  echo "Unexpected permission in the offline app. Check the merged manifest." >&2
  exit 1
fi
# Keep the APK archive separate from the checksums uploaded to Releases.
(
  cd dist
  checksum="../build/checksums/$name.sha256"
  sha256sum "$name" > "$checksum"
  sha256sum -c "$checksum"
)
