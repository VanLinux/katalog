# Firma permanente de Katalog

El workflow manual **Signed Android APK** permite compilar un APK release firmado con una clave propia y reutilizable. No se ha generado ni configurado ninguna clave en el repositorio. No publiques archivos de firma ni contraseñas.

## 1. Generar una clave en tu equipo

En Ubuntu, con JDK instalado:

```bash
umask 077
mkdir -p "$HOME/.local/share/katalog-signing"
keytool -genkeypair -v -keystore "$HOME/.local/share/katalog-signing/katalog-release.p12" \
  -storetype PKCS12 -alias katalog -keyalg RSA -keysize 3072 -validity 10000
```

El comando solicita una contraseña y datos del certificado. Guarda el archivo y su contraseña en un lugar seguro, con respaldo. La firma PKCS12 suele utilizar la misma contraseña para almacén y clave.

## 2. Configurar secretos en GitHub (por el propietario)

En Settings → Secrets and variables → Actions, crear:

- `KATALOG_KEYSTORE_BASE64`: contenido base64 del PKCS12 (obtener con `base64 -w0 ~/.local/share/katalog-signing/katalog-release.p12` y copiarlo directamente al secreto; no pegar en chats ni commits).
- `KATALOG_STORE_PASSWORD`: contraseña del almacén.
- `KATALOG_KEY_ALIAS`: katalog.
- `KATALOG_KEY_PASSWORD`: contraseña de la clave.

Ejecuta manualmente Actions → Signed Android APK → Run workflow. El workflow verifica la firma y adjunta el APK en Artifacts. La clave no se guarda como artefacto ni en el repositorio.

También se puede compilar localmente asignando las cuatro variables `KATALOG_KEYSTORE_FILE`, `KATALOG_STORE_PASSWORD`, `KATALOG_KEY_ALIAS`, `KATALOG_KEY_PASSWORD` de forma segura y ejecutando `gradle :app:assembleRelease`.

## 3. Instalar

Los APK de depuración previos pueden tener una firma distinta. Exporta primero un respaldo .katalog (o JSON en versiones anteriores) y comprueba que está disponible fuera del almacenamiento privado de la app. Si Android rechaza instalar sobre la versión previa, desinstalará sus datos al quitarla: conserva el respaldo, instala la nueva versión firmada y luego importa el archivo. En adelante, usa siempre la misma clave y alias y un versionCode creciente.

## Mejoras desde 0.7.0

El workflow ahora ejecuta las pruebas y lint antes de generar el APK firmado. El artefacto incluye `Katalog-VERSIÓN-signed.apk`, `SHA256SUMS.txt` y `signer.txt` con la huella pública del certificado. El usuario puede comprobar que conserva la misma huella de certificado en cada versión. La clave y las contraseñas nunca se incluyen en el artefacto.

Al ejecutar manualmente **Signed Android APK**, la opción **publish** es falsa por defecto. Si el propietario selecciona true desde main y el repositorio autoriza escritura de Releases al workflow, se publicará un pre-release verificado con dichos tres archivos. El proceso se detiene si ya existe el lanzamiento o la etiqueta de esa versión; no sobrescribe versiones anteriores ni cambia la clave de firma. La aplicación podrá localizarlo mediante Buscar actualizaciones. Verifica el APK y su huella antes de distribuirlo. No se ha creado una clave permanente ni configurado los secretos por ti.
