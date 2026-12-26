#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${STUDIO_KEYSTORE_BASE64:?Signing setup required}"
: "${STUDIO_STORE_PASSWORD:?Signing setup required}"
: "${STUDIO_KEY_ALIAS:?Missing key alias}"
: "${STUDIO_CERT_SHA256:?Missing pinned certificate}"
[[ $STUDIO_CERT_SHA256 =~ ^[0-9a-f]{64}$ && $STUDIO_KEY_ALIAS == studio ]]
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
printf '%s' "$STUDIO_KEYSTORE_BASE64" | base64 --decode >"$temp/studio.p12"
unset STUDIO_KEYSTORE_BASE64
cert=$(keytool -exportcert -keystore "$temp/studio.p12" -storetype PKCS12 -alias "$STUDIO_KEY_ALIAS" -storepass:env STUDIO_STORE_PASSWORD | sha256sum | cut -d' ' -f1)
[[ $cert == "$STUDIO_CERT_SHA256" ]] || { echo 'Unexpected Studio certificate'; exit 1; }
bt="$ANDROID_HOME/build-tools/35.0.0"
code=$(sed -n 's/^studioCode=//p' gradle.properties)
version=$(sed -n 's/^studioVersion=//p' gradle.properties)
[[ $code =~ ^[1-9][0-9]*$ && $version =~ ^[A-Za-z0-9.-]+$ ]]
mkdir -p dist
for flavor in standalone podiumAir; do
    apk="app/build/outputs/apk/$flavor/release/app-$flavor-release-unsigned.apk"
    out="dist/PodiumAir-Studio-$flavor-$version.apk"
    "$bt/zipalign" -c 4 "$apk"
    "$bt/apksigner" sign --ks "$temp/studio.p12" --ks-key-alias "$STUDIO_KEY_ALIAS" \
        --ks-pass env:STUDIO_STORE_PASSWORD --ks-type PKCS12 --out "$out" "$apk"
    "$bt/apksigner" verify --verbose --print-certs "$out" >"$temp/check"
    grep -Fx "Signer #1 certificate SHA-256 digest: $cert" "$temp/check"
    "$bt/aapt" dump badging "$out" >"$temp/package"
    grep -F "package: name='air.podium.studio' versionCode='$code' versionName='$version'" "$temp/package"
done
printf '%s\n' "$code" > dist/versionCode.txt
printf '%s\n' "$cert" > dist/certificate.sha256
(cd dist && sha256sum *.apk >SHA256SUMS)
