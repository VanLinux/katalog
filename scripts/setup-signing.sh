#!/usr/bin/env bash
# Run on the repository owner's computer, never on a disposable build runner.
set -euo pipefail
umask 077
repo=VanLinux/katalog
dir="${HOME}/.local/share/katalog-signing"
store="$dir/katalog-release.p12"
alias_name=katalog
for command in gh keytool base64 sha256sum; do command -v "$command" >/dev/null || { echo "Falta $command."; exit 1; }; done
gh auth status --hostname github.com >/dev/null
mkdir -p "$dir"
chmod 700 "$dir"
echo "Clave local: $store"
echo "La clave debe permanecer en tu equipo; guarda también una copia de seguridad cifrada."
read -rsp 'Contraseña del almacén (mínimo 8 caracteres): ' KATALOG_STORE_PASSWORD
echo
[[ ${#KATALOG_STORE_PASSWORD} -ge 8 ]] || { echo "Contraseña demasiado corta."; exit 1; }
export KATALOG_STORE_PASSWORD
trap 'unset KATALOG_STORE_PASSWORD verify_password' EXIT
if [[ ! -f "$store" ]]; then
  read -rsp 'Confirma contraseña: ' verify_password; echo
  [[ "$KATALOG_STORE_PASSWORD" == "$verify_password" ]] || { echo "No coinciden."; exit 1; }
  unset verify_password
  keytool -genkeypair -keystore "$store" -storetype PKCS12 -alias "$alias_name" -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Katalog Release, O=VanLinux' -storepass:env KATALOG_STORE_PASSWORD -keypass:env KATALOG_STORE_PASSWORD
fi
chmod 600 "$store"
fingerprint=$(keytool -exportcert -keystore "$store" -storetype PKCS12 -alias "$alias_name" -storepass:env KATALOG_STORE_PASSWORD | sha256sum | cut -d' ' -f1)
[[ "$fingerprint" =~ ^[0-9a-f]{64}$ ]]
echo "Huella pública SHA-256: $fingerprint"
echo "Se configurarán cinco secretos de firma exclusivamente en $repo; no se harán commits de las credenciales."
existing=$(gh secret list --repo "$repo" | cut -f1)
if grep -q '^KATALOG_\(KEYSTORE_BASE64\|STORE_PASSWORD\|KEY_ALIAS\|KEY_PASSWORD\|SIGNER_SHA256\)$' <<< "$existing"; then
  echo "ATENCIÓN: ya hay secretos de firma; continúa solo si esta es exactamente la clave de distribución anterior."
fi
read -rp 'Escribe CONFIGURAR si confirmas: ' confirmation
[[ "$confirmation" == CONFIGURAR ]] || { echo "Cancelado. La clave local se conserva."; exit 0; }
base64 -w0 "$store" | gh secret set KATALOG_KEYSTORE_BASE64 --repo "$repo"
printf '%s' "$KATALOG_STORE_PASSWORD" | gh secret set KATALOG_STORE_PASSWORD --repo "$repo"
printf '%s' "$alias_name" | gh secret set KATALOG_KEY_ALIAS --repo "$repo"
printf '%s' "$KATALOG_STORE_PASSWORD" | gh secret set KATALOG_KEY_PASSWORD --repo "$repo"
printf '%s' "$fingerprint" | gh secret set KATALOG_SIGNER_SHA256 --repo "$repo"
echo "Configuración completada. Conserva la clave y la contraseña fuera de GitHub."
echo 'Para publicar Android de Katalog 1.0.0:'
echo 'gh workflow run signed-release.yml --repo VanLinux/katalog --ref v1.0.0 -f publish=true'
