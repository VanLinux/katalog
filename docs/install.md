# Katalog 1.1.0: instalación y actualizaciones

Descarga desde [GitHub Releases](https://github.com/VanLinux/katalog/releases). El lanzamiento puede tener primero los instaladores de escritorio si el propietario todavía no ha configurado la firma Android. No instales una compilación debug como actualización de distribución.

## Linux (Ubuntu/Debian amd64)

Cierra Katalog. Descarga el paquete `Katalog-1.1.0-Linux-amd64.deb` y, en el directorio de descarga, ejecuta:

```bash
sudo apt install ./Katalog-1.1.0-Linux-amd64.deb
```

Aparecerá Katalog en el menú de aplicaciones. En futuras versiones sustituye el nombre del archivo por el nuevo y ejecuta el mismo comando. El nombre de paquete fijo es `katalog-vanlinux`, por lo que apt/dpkg actualizan los binarios sin desinstalar la aplicación. Katalog no guarda el catálogo en /opt: utiliza `$XDG_DATA_HOME/katalog-desktop` o `~/.local/share/katalog-desktop`. Si venías de un portable, la primera instalación lee ese mismo directorio; no necesitas quitar el portable, pero no abras ambos simultáneamente.

El portable tar.gz sigue disponible para equipos sin permisos de administrador; extrae una versión nueva a otra carpeta y ciérrala antes de abrir otra. Los datos se mantienen en la ubicación anterior. No arranques Katalog con sudo.

## Fedora y distribuciones compatibles con RPM (x86_64)

Cierra Katalog y descarga `Katalog-1.1.0-Linux-x86_64.rpm`.

```bash
sudo dnf install ./Katalog-1.1.0-Linux-x86_64.rpm
```

Para actualizar, repite el comando con el RPM nuevo. DNF conserva la identidad de paquete `katalog-vanlinux` y resuelve las dependencias del sistema. El catálogo permanece en `$XDG_DATA_HOME/katalog-desktop` (por defecto `~/.local/share/katalog-desktop`). El RPM se prueba en Fedora; otras distribuciones RPM pueden necesitar dependencias equivalentes. Para sistemas Fedora con raíz inmutable, considera el BIN por usuario.

## Otras distribuciones Linux (instalador autónomo x86_64)

Cierra Katalog y descarga `Katalog-1.1.0-Linux-x64.bin`.

```bash
chmod +x Katalog-1.1.0-Linux-x64.bin
./Katalog-1.1.0-Linux-x64.bin
```

También puedes ejecutarlo con `bash Katalog-1.1.0-Linux-x64.bin`. No utilices sudo. Incluye Java, valida el archivo interno y crea un lanzador de menú para tu usuario. Puedes comprobar el instalador con `--check`. En futuras versiones ejecuta el nuevo BIN: conserva los datos y reemplaza la versión activa sin desinstalar. Los archivos de programa están en `$XDG_DATA_HOME/katalog-app` (por defecto `~/.local/share/katalog-app`) y no en la carpeta del catálogo. Las versiones anteriores se conservan separadas.

Compatible con Linux x86_64 (Intel/AMD de 64 bits), glibc 2.35 o posterior y bibliotecas de escritorio X11/GTK y sonido habituales. No es universal para ARM o sistemas musl (p. ej. Alpine); en ellos utiliza el JAR con Java 17 o superior y un entorno gráfico compatible. El BIN no instala dependencias de la distribución ni necesita descargar Java. Evita instalar simultáneamente varios formatos para no confundir los lanzadores.

## Windows x64

Descarga y ejecuta `Katalog-1.1.0-Windows-x64.msi`. Es una instalación por usuario; las siguientes versiones mantienen el mismo código MSI UpgradeCode. Cierra Katalog antes de actualizar. Los datos permanecen en `%LOCALAPPDATA%/katalog-desktop`. El portable ZIP también está disponible; no es necesario eliminar la carpeta previa. El MSI no tiene firma Authenticode; Windows puede mostrar una advertencia de origen. Descarga exclusivamente del Release oficial y verifica las sumas SHA-256.

## Android

Descarga solo `Katalog-1.1.0-signed.apk` desde Releases (si aún no aparece, la distribución Android está pendiente de firma). Katalog conserva `com.vanlinux.katalog` y versionCode 12. Las futuras versiones aumentarán versionCode y se firmarán con la misma clave. Autoriza la instalación de APK desde la aplicación que utilizas para abrirlo, y Android realizará la actualización in situ; no desinstales en caso de error.

### Una sola transición desde el APK de pruebas 0.9.0

Los APK debug de GitHub Actions anteriores se firmaron con claves generadas en los ejecutores y no se conservó la clave privada como artefacto ni secreto. Android no permite actualizar directamente un paquete firmado con una clave diferente. No hay forma legítima de derivar la clave privada a partir del APK o su certificado.

1. En la 0.9.0 entra a Administrar → Exportar para sincronizar. Guarda un .katalog fuera de la app y verifica que el archivo se puede abrir/leer desde el gestor de archivos. Conserva una copia adicional en tu computadora.
2. Descarga el nuevo APK de distribución firmado antes de retirar nada. Consulta su huella en `signer.txt`.
3. Intenta instalarlo sobre la app existente. Si Android indica firma incompatible, no hay actualización directa desde esa clave debug. Solo si ya verificaste el respaldo y tienes el APK firmado, retira la versión debug (la desinstalación borra sus datos privados), instala la estable y restaura desde Administrar → Sincronizar archivo. Este modo conserva revisiones y marcadores de borrado, además de fichas y fotos. Para un respaldo antiguo sin revisiones usa Importar colección.
4. Comprueba el número de fichas, carátulas, campos personalizados y categorías antes de eliminar ninguna copia de respaldo. El PIN y las vinculaciones de red son locales y deben configurarse otra vez después de una reinstalación.
5. Desde la primera versión firmada permanente, basta con abrir un APK más nuevo con la misma firma; no vuelvas a instalar APK debug.

Actualiza todos los dispositivos antes de sincronizar las nuevas categorías y reglas de campos de 1.1.0.

## Búsqueda de actualizaciones

Android: Administrar → Buscar actualizaciones. Se ofrecen lanzamientos estables con APK firmado y se muestra la huella instalada. El botón de descarga abre el archivo oficial para instalación por Android. Escritorio: Buscar actualizaciones en el pie de la ventana; ofrece el .deb, .rpm, .bin o MSI apropiado en x64 o JAR para otros sistemas. El programa no se autoeleva ni instala binarios sin autorización.

## Comprobar integridad

Descarga `SHA256SUMS.txt` y compara los archivos elegidos con los valores publicados. En Linux puedes ejecutar `sha256sum -c SHA256SUMS.txt --ignore-missing` en la carpeta de descarga. Si el APK fue añadido después, usa también `SHA256SUMS-Android.txt` y `signer.txt`. Conserva la huella pública de firma para comprobar versiones futuras.

El CI prueba compilación y código, incluidos sincronización y restauración; la instalación Debian, RPM en un contenedor Fedora y BIN se prueban con actualización desde una versión fixture inferior preservando un archivo de datos del usuario. Esto no sustituye pruebas reales de instalación en Android/Windows, comprobación de bibliotecas grandes ni una auditoría de red independiente.
