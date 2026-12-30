# Registro de cambios
 
## 1.1.0

- Intercambio CSV Goodreads en Android y escritorio, con comparación por ID/ISBN, importación revisada, actualización opcional de lectura y exportación incremental a partir del CSV reciente de Goodreads. No usa APIs privadas ni credenciales.
- Tipo Libros digitales y creación de tipos a partir de plantillas, campos tipados y predeterminados; editor de tipo en escritorio. Referencias a archivos locales, enlace digital, vínculos entre ejemplares y seguimiento de lectura.
- Búsqueda de metadatos y carátulas Open Library/Google Books en escritorio; conserva escáner Android.
- Sin cambios destructivos en el esquema de datos ni en la identidad de los instaladores. Actualiza todos los dispositivos antes de sincronizar campos de tipos nuevos.

## 1.0.1

- Paquete RPM x86_64 para Fedora, actualizable mediante DNF con nombre fijo `katalog-vanlinux`.
- Instalador autónomo Linux .bin x86_64 con glibc 2.35 o superior: instalación por usuario, Java incluido, verificación SHA-256 y cambio atómico de versión, sin modificar el catálogo.
- Detección del formato de instalación en la búsqueda de actualizaciones; conservación de los paquetes DEB, MSI, portables y JAR. Pruebas CI de instalación/actualización del BIN y RPM, incluida la conservación de datos.

## 1.0.0

- Primera edición de distribución. Instaladores DEB con identidad `katalog-vanlinux` y MSI con código de actualización fijo; portables y JAR conservados. Actualizaciones estables detectadas desde Android/escritorio. El APK de distribución requiere clave privada permanente y huella fijada, verifica la continuidad de certificados, mantiene `com.vanlinux.katalog` y versionCode 10. Flujo oficial de GitHub Releases con sumas SHA-256; nunca publica debug como distribuible. La migración inicial desde APK debug con firma distinta requiere respaldo y restauración.

## 0.9.0

- Red local bidireccional para Android, Linux y Windows, vinculación QR/código con claves aleatorias revocables, transporte autenticado AES-GCM, perfiles guardados, revisión causal y transferencia de fotografías faltantes. Modo seguro automático cada dos minutos en primer plano; borrados y conflictos siempre requieren revisión. Los respaldos existentes se conservan.

## 0.8.0

- Katalog Desktop para Linux y Windows: inventario, fichas, filtros, editor, carátulas y CSV; sincronización bidireccional por archivos .katalog, revisión de conflictos y borrados explícitos con relojes vectoriales. Compilaciones portables x64 y JAR. Sincronización manual, no en segundo plano.
 
## 0.7.0

- Bloqueo local opcional por PIN y biometría fuerte, espera progresiva persistente, protección de pantalla y comprobación manual de actualizaciones. Workflow de distribución firmada con comprobación SHA-256 y publicación opcional a GitHub Releases. Sin cambios de esquema de datos.
 
## 0.6.0

- Filtros combinados y búsqueda normalizada, panel estadístico global o filtrado, adquisiciones por mes, evolución de valores conocidos por moneda, recuento de ejemplares, lectura y reportes imprimibles HTML/CSV. Diseño de inicio compacto y vista adaptable; mantiene el esquema de datos y los respaldos existentes.
 
## 0.5.0

- Búsqueda por título, autor, ISBN o código de barras en Open Library, Google Books y MusicBrainz, selección de resultados, vista previa, fuente de metadatos y carátula opcional. Discogs se abre en su sitio web; las búsquedas de cómics y manga aprovechan las fuentes bibliográficas.
 
## 0.4.0

- Detalles de ficha, series y tomos faltantes, vistas de deseos, lectura y préstamos; historial de préstamos y valoraciones, edición masiva y configuración de campos especializados con validación.

## 0.3.0 (desarrollo)
- Respaldo portable ZIP y .katalog con manifiesto, fotografías independientes y verificación SHA-256.
- Importación transaccional con revisión de registros, asociación de columnas, categoría predeterminada y validación de filas.
- Tres estrategias de coincidencias: omitir, mantener UUID distintos y actualizar fichas por UUID.
- CSV con fotos o solo datos, compatibilidad con respaldos de versiones anteriores.
- Workflow de APK firmado con clave privada configurada por el propietario, instrucciones y formato documentado.
- Pruebas de mapeo CSV, duplicados y restauración ZIP incluyendo corrupción.

## 0.2.0 (desarrollo)
- Base SQLite y migración transaccional del catálogo 0.1.0, conservando el original.
- Fotografías separadas del catálogo, identificadas por contenido, miniaturas de disco, vista ampliada, selección de portada y limpieza de fotos sin uso.
- Captura con fichero de salida de cámara y selección de imágenes de hasta 3200 px de lado largo (JPEG de alta calidad).
- Escaneo EAN-13, EAN-8, UPC-A, UPC-E, Code 128 y Code 39 con ZXing.
- Validación y normalización ISBN-10/13, aviso de duplicados equivalentes y búsqueda manual o tras escanear.
- Consulta voluntaria a Open Library con revisión de resultados y carátula opcional.
- Exportación CSV/JSON por registro; se conserva el esquema portable anterior. Importación hasta 64 MiB provisionalmente.
- Paginación del catálogo para reducir consumo de memoria; procesamiento de imágenes, consultas y respaldos en segundo plano.
- Pruebas ISBN y prueba de migración/recuperación en Robolectric.

## 0.1.0 (desarrollo)
- Núcleo Android nativo Java, tema Gruvbox claro/oscuro y vistas adaptables.
- Catálogo local con categorías, atributos especializados y personalizados.
- Imágenes, búsqueda, filtros, estados, serie/tomos y estadísticas básicas.
- Importación y exportación CSV/JSON, respaldo portable y confirmación de duplicados manual.
- Prueba JVM del parser CSV y workflow Android.
