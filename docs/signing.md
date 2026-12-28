# Firma permanente de Katalog (1.0.0 y posteriores)

La clave de distribución debe pertenecer al dueño del proyecto, permanecer fuera del repositorio y reutilizarse siempre. No se publica un APK debug como versión de distribución. El workflow verifica con el certificado esperado y con la huella de versiones previamente publicadas; además comprueba applicationId y versionCode.

## 1. Configuración una sola vez desde tu Ubuntu

Instala JDK y GitHub CLI, inicia sesión con `gh auth login` y, si todavía no tienes una copia local del repositorio:

```bash
git clone https://github.com/VanLinux/katalog.git
cd katalog
bash scripts/setup-signing.sh
```

Si ya tienes el repositorio, actualízalo con `git pull` antes de ejecutar el script. El script usa (o genera únicamente si no existe) `~/.local/share/katalog-signing/katalog-release.p12`, solicita la contraseña de forma oculta, muestra la huella pública y solicita confirmación antes de configurar secretos. Si ya tienes una clave de distribución, no generes otra: conserva y reutiliza exactamente la clave original. Guarda una copia cifrada de la clave y contraseña en un lugar seguro; no pegues la clave en el chat ni la subas como archivo público.

El script configura los cinco secretos del repositorio:
- `KATALOG_KEYSTORE_BASE64`
- `KATALOG_STORE_PASSWORD`
- `KATALOG_KEY_ALIAS`
- `KATALOG_KEY_PASSWORD`
- `KATALOG_SIGNER_SHA256`

También es posible introducirlos directamente en Settings → Secrets and variables → Actions. La huella es el SHA-256 del certificado DER. El script nunca incluye las contraseñas en argumentos de procesos ni material de firma en commits.

## 2. Publicar el APK de la versión 1.0.0

Tras configurar los secretos, ejecuta:

```bash
gh workflow run signed-release.yml --repo VanLinux/katalog --ref v1.0.0 -f publish=true
```

El workflow compila y prueba el código de la etiqueta, verifica la firma, la identidad `com.vanlinux.katalog`, el versionCode y la versión; publica el APK como archivo adjunto al Release de ese mismo commit, sin sobrescribir activos. Si no existe lanzamiento, crea solo un pre-release Android. Incluye `signer.txt` y `SHA256SUMS-Android.txt`. Puede consultarse desde la pestaña Actions.

En nuevas versiones, prepara primero el nuevo código y aumenta versionCode; ejecuta el workflow **Official Katalog release** desde main. Si los cinco secretos ya están configurados, publica juntos instaladores de escritorio y APK firmado. Una configuración parcial se rechaza. Si todavía no existe ninguna clave, publica el escritorio con nota de Android pendiente, no un APK de firma temporal.

## 3. Actualizar de forma segura

La misma clave de firma + applicationId + versionCode creciente permite instalar futuras actualizaciones sobre la versión existente. La primera transición desde un APK debug con otra clave no puede actualizarse directamente: consulta [instalación y migración](install.md). No es posible extraer la clave privada del APK previo. Conserva un respaldo externo antes de actualizar. Si Android rechaza una firma futura, no desinstales: comprueba `signer.txt` y las credenciales de CI.
