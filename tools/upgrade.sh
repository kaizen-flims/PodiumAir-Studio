#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]]
umask 077
scratch=$(mktemp -d)
trap 'rm -rf "$scratch" first second third dist' EXIT
export STUDIO_KEY_ALIAS=studio
STUDIO_STORE_PASSWORD=$(openssl rand -hex 24)
export STUDIO_STORE_PASSWORD
keytool -genkeypair -keystore "$scratch/test.p12" -storepass:env STUDIO_STORE_PASSWORD \
  -storetype PKCS12 -alias studio -keyalg RSA -keysize 2048 -validity 3 -dname 'CN=Disposable CI test'
STUDIO_KEYSTORE_BASE64=$(base64 -w0 "$scratch/test.p12")
STUDIO_CERT_SHA256=$(keytool -exportcert -keystore "$scratch/test.p12" -alias studio -storepass:env STUDIO_STORE_PASSWORD | sha256sum | cut -d' ' -f1)
export STUDIO_KEYSTORE_BASE64 STUDIO_CERT_SHA256
for directory in first second third; do
    gradle :app:assembleStandaloneRelease :app:assemblePodiumAirRelease
    bash tools/sign.sh
    mv dist "$directory"
    code=$(sed -n 's/^studioCode=//p' gradle.properties)
    sed -i "s/^studioCode=.*/studioCode=$((code+1))/" gradle.properties
done
unset STUDIO_KEYSTORE_BASE64 STUDIO_STORE_PASSWORD
python3 tools/check_upgrade.py
