#!/usr/bin/env bash
set -euo pipefail
umask 077
for key in KATALOG_KEYSTORE_BASE64 KATALOG_STORE_PASSWORD KATALOG_KEY_ALIAS KATALOG_KEY_PASSWORD KATALOG_SIGNER_SHA256; do
    [[ -n "${!key:-}" ]] || { echo "Falta el secreto $key. Configura scripts/setup-signing.sh."; exit 1; }
done
temp=$(mktemp -d "${RUNNER_TEMP:-/tmp}/katalog-key.XXXXXX")
trap 'rm -rf "$temp"; unset KATALOG_KEYSTORE_FILE KATALOG_STORE_PASSWORD KATALOG_KEY_PASSWORD' EXIT
export KATALOG_KEYSTORE_FILE="$temp/keystore.p12"
printf '%s' "$KATALOG_KEYSTORE_BASE64" | base64 --decode > "$KATALOG_KEYSTORE_FILE"
unset KATALOG_KEYSTORE_BASE64
expected=$(printf '%s' "$KATALOG_SIGNER_SHA256" | tr '[:upper:]' '[:lower:]' | tr -d ':[:space:]')
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "Huella de firma mal configurada"; exit 1; }
actual=$(keytool -exportcert -keystore "$KATALOG_KEYSTORE_FILE" -alias "$KATALOG_KEY_ALIAS" -storepass:env KATALOG_STORE_PASSWORD | sha256sum | cut -d' ' -f1)
[[ "$actual" == "$expected" ]] || { echo "El almacén no corresponde a la huella permanente"; exit 1; }
# If a published official APK exists, refuse a different signing certificate.
if [[ -n "${GITHUB_REPOSITORY:-}" && -n "${GH_TOKEN:-}" ]]; then
    previous=$(gh api --paginate "repos/$GITHUB_REPOSITORY/releases" --jq '.[] | select(.draft == false) | select(any(.assets[]; .name == "signer.txt")) | .tag_name' | sed -n '1p')
    if [[ -n "$previous" ]]; then
        gh release download "$previous" --repo "$GITHUB_REPOSITORY" --pattern signer.txt --dir "$temp"
        prior=$(sed -nE 's/^Signer #1 certificate SHA-256 digest: ([[:xdigit:]]{64})$/\1/p' "$temp/signer.txt" | tr '[:upper:]' '[:lower:]')
        [[ "$prior" == "$expected" ]] || { echo "La firma no coincide con una versión de distribución anterior. Se detiene la publicación."; exit 1; }
    fi
fi
version=$(sed -nE "s/^[[:space:]]*versionName '([0-9]+\.[0-9]+\.[0-9]+)'[[:space:]]*$/\1/p" app/build.gradle)
code=$(sed -nE "s/^[[:space:]]*versionCode ([0-9]+)[[:space:]]*$/\1/p" app/build.gradle)
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && "$code" =~ ^[0-9]+$ ]]
bash tests/run.sh
gradle --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
mkdir -p dist
apk="Katalog-$version-signed.apk"
cp app/build/outputs/apk/release/app-release.apk "dist/$apk"
build_tools="$ANDROID_HOME/build-tools/35.0.0"
"$build_tools/apksigner" verify --verbose --print-certs "dist/$apk" | tee dist/signer.txt
signed=$(sed -nE 's/^Signer #1 certificate SHA-256 digest: ([[:xdigit:]]{64})$/\1/p' dist/signer.txt | tr '[:upper:]' '[:lower:]')
[[ "$signed" == "$expected" ]]
[[ "$(grep -c 'certificate SHA-256 digest:' dist/signer.txt)" == 1 ]]
badging=$("$build_tools/aapt" dump badging "dist/$apk" | grep '^package:')
[[ "$badging" == *"name='com.vanlinux.katalog'"* && "$badging" == *"versionCode='$code'"* && "$badging" == *"versionName='$version'"* ]]
(cd dist && sha256sum "$apk" signer.txt > SHA256SUMS-Android.txt)
