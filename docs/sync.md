# Katalog: escritorio y sincronización offline

Desde 0.9.0 también se puede intercambiar por [red local](lan-sync.md). Este documento describe el método manual por archivo, que sigue disponible.

## Instalación y primer intercambio

GitHub Actions produce un APK Android y artefactos Desktop para Linux x64 y Windows x64. Descomprime el artefacto y después el paquete interno: en Linux ejecuta `Katalog/bin/Katalog` (tar.gz preserva permisos), en Windows abre `Katalog/Katalog.exe`. Los paquetes de aplicación incorporan el runtime Java; conserva la carpeta completa. El JAR multiplataforma se ejecuta mediante `java -jar KatalogDesktop-1.0.0.jar` con Java 17 o posterior.

En escritorio se puede crear, editar, eliminar y filtrar fichas, crear categorías, añadir campos específicos, seleccionar hasta 12 fotos, elegir portada y exportar inventario CSV. Los registros, fotos e historiales importados se conservan. Esta primera interfaz no replica todavía todos los asistentes y estadísticas de Android; el CSV es un reporte, no un respaldo. La ubicación local aparece al pie: `$XDG_DATA_HOME/katalog-desktop` o `~/.local/share/katalog-desktop` en Linux; `%LOCALAPPDATA%/katalog-desktop` en Windows. Guarda metadatos atómicamente, una versión previa de metadatos y fotografías por hash. No se deben editar directamente los archivos ni abrir dos instancias del mismo catálogo.

1. En Android 0.8.0, Administrar → Exportar para sincronizar. Guarda el archivo .katalog.
2. Transfiere por USB, carpeta compartida, cable, tarjeta o el mecanismo privado que prefieras.
3. En escritorio, **Sincronizar / importar**, selecciona el archivo y confirma la vista previa.
4. Edita fichas en cualquier dispositivo. Exporta otro paquete .katalog desde el dispositivo que cambia y abre **Sincronizar archivo** (Android) o **Sincronizar / importar** (escritorio) en el otro. Si editaste en ambos, importa el paquete del otro, resuelve y exporta otra vez el resultado al otro dispositivo.

No es una conexión en directo ni una sincronización programada; el usuario inicia cada intercambio. No se necesita una cuenta ni un servidor. Para importar un respaldo anterior a 0.8.0, en Android utiliza la importación ordinaria; después exporta un nuevo archivo de sincronización. Escritorio también puede abrir un .katalog antiguo sin revisiones.

## Revisión de cambios

Cada ficha conserva su UUID. Un reloj vectorial por dispositivo distingue revisiones consecutivas de cambios concurrentes; no depende de la fecha ni la zona horaria. Los registros idénticos fusionan sus relojes. Si una revisión domina a la otra se aplica como actualización; si ambas divergen se presentan los datos de ambas con opciones Local, Externa o Ambas (UUID nuevo). Si una ficha se elimina, se conserva un marcador de borrado, incluso sin fotografía. Un borrado explícito puede propagarse después de revisar y confirmar; si coincide con una edición independiente se exige resolución. La ausencia de una ficha en el archivo **no** implica eliminación. El intercambio repetido de una revisión ya aplicada no genera duplicados.

Las categorías/campos se combinan por unión y las reglas locales prevalecen en discrepancias; no se propagan eliminaciones/reordenamientos de esquemas ni se fusionan los campos de una misma ficha individualmente. Las fotos se verifican por SHA-256 y primero se comprueba el archivo completo antes de modificar los registros. Si el archivo cambia desde la vista previa, se cancela. El algoritmo no confía en la marca updatedAt.

## Formato

Se mantiene el formato ZIP v1 de respaldo. El objeto `catalog` contiene adicionalmente `sync: {"version":1,"entries":{"uuid":{"clock":{"id-dispositivo":1},"deleted":false,"hash":"sha256"}}}`. Las fichas borradas tienen deleted=true y hash vacío; los relojes contienen contadores positivos por dispositivo. El hash de ficha toma categoría, campos ordenados por clave y referencias de fotos ordenadas, usando UTF-8 con longitud prefijada, sin updatedAt. Las versiones antiguas ignoran los metadatos extra en la importación ordinaria. Los archivos CSV/JSON de intercambio ordinario no incluyen las revisiones. No utilices la importación ordinaria en lugar de sincronización si quieres propagar borrados y conservar causalidad.

El archivo contiene la colección y las fotografías **sin cifrado**. El PIN de Android no se exporta. El escritorio no incluye todavía bloqueo con PIN. Conserva respaldos independientes antes de sincronizar, especialmente si se aplican borrados.
