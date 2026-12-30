# Katalog

Catálogo personal universal para Android, Linux y Windows, con una interfaz Gruvbox y funcionamiento local sin cuentas ni publicidad.

**Versión 1.1.0 — tipos de objeto y Goodreads.** Android 8.0 (API 26) o posterior; interfaz en español.

## Funciones
- Goodreads por CSV: importar con revisión, comparar ISBN/ID y exportar novedades por comparación; sin cuenta, credenciales ni API privada. [Guía](docs/goodreads.md).
- Tipos de objeto personalizables con plantillas, campos tipados, valores predeterminados; libros digitales y vínculos entre ejemplares, seguimiento de lectura y referencias locales a archivos/URL.
- Instaladores actualizables DEB (Ubuntu/Debian x64), RPM (Fedora x64), BIN autónomo (Linux x64 con glibc 2.35+) y MSI (Windows x64), identidad fija, datos fuera del directorio de instalación y comprobación de nuevas versiones estables. Android conserva applicationId y versionCode creciente; la distribución exige una clave permanente (ver [firma](docs/signing.md)). Descargas en [GitHub Releases](https://github.com/VanLinux/katalog/releases).
- Sincronización por red local cifrada y autenticada entre Android y escritorio (ambos pueden ser anfitrión). Vinculación por QR/código privado, perfiles revocables, intercambio bidireccional, transferencia solo de fotos faltantes, revisión de borrados y conflictos, modo automático seguro cada dos minutos con el panel abierto. Consulta [red local](docs/lan-sync.md).
- Primera aplicación de escritorio Java Swing (Linux y Windows x64), catálogo local, edición de datos y carátulas, búsqueda y filtros, exportación de inventario CSV y paquetes .katalog.
- Sincronización manual bidireccional por archivo .katalog con revisiones por dispositivo y ficha, resolución explícita de conflictos, conservación de ambos ejemplares y marcadores de borrado. No requiere registro, red local ni nube. Los respaldos anteriores siguen siendo importables.
- Protección opcional mediante PIN local de 6–12 dígitos, biometría fuerte de Android, bloqueo manual y después de salir, espera progresiva tras errores y protección de pantalla. No cifra la base SQLite ni los respaldos.
- Comprobación manual de versiones en GitHub Releases y compilaciones de prueba en Actions. Flujo de firma permanente del propietario con verificación de APK, huella de certificado, SHA-256 y publicación opcional como pre-release.
- Filtros combinados: categorías y estados múltiples, autor, género, etiquetas, ubicación, campos personalizados, año, fecha y precio de adquisición (por moneda), portada y lectura. Búsqueda sin distinguir acentos, términos en cualquier orden y equivalencias ISBN.
- Panel estadístico para el catálogo completo o el filtro activo: composición, estados, ejemplares, lectura, adquisiciones mensuales, importes por moneda y gráfica de valoraciones históricas. Reportes HTML imprimible, indicadores CSV e inventario CSV; sin fotografías ni notas privadas.
- Inicio compacto y cuadrícula adaptable; opciones de orden adicionales y edición masiva desde el menú de vista.
- Búsqueda opcional de metadatos por título, autor o código: Open Library, Google Books (clave API propia) y MusicBrainz, selección de resultados de edición, vista previa, fuente y carátula opcional; enlace de búsqueda en Discogs. La integración bibliográfica también sirve para cómics y mangas con ediciones indexadas.
- Ficha de detalle, vistas dinámicas, series por categoría y edición, préstamos con devolución e historial, progreso de lectura, deseos priorizados, valoraciones históricas y edición masiva de campos descriptivos.
- Campos especializados tipados, obligatorios y reordenables por categoría. Las reglas se incluyen en JSON, respaldo completo y CSV por ficha; al importar se conservan configuraciones de campo existentes.

- Alta, edición, eliminación, búsqueda, filtros, orden y vista de lista o carátulas; cuadrícula adaptable.
- Nueve categorías especializadas (libros, cómics, mangas, revistas, CD, vinilos, cassettes, películas y videojuegos).
- Categorías y campos de texto personalizados, tanto por categoría como por ficha.
- Datos bibliográficos, editoriales, ISBN/ISSN, edición, tomos, ubicación, estado, conservación, adquisición, valor, notas, lectura y préstamo.
- Hasta doce imágenes por ficha: captura de cámara de alta resolución y selección de imágenes del dispositivo (JPEG hasta 3200 px de lado largo), miniaturas, vista ampliada, selección de portada.
- Aviso de posibles duplicados por código al guardar manualmente, incluidas equivalencias ISBN-10/ISBN-13.
- Escáner de códigos EAN/UPC, Code 128 y Code 39 mediante ZXing y validación ISBN.
- Consulta opcional de metadatos y portada en Open Library; confirmado por el usuario, sin enviar el catálogo.
- SQLite con fotos en archivos separados, miniaturas y limpieza de archivos sin referencia.
- Indicadores por categoría/estado y moneda, y progreso básico de series/tomos.
- Importar y exportar CSV y JSON; mapeo de columnas, categoría predeterminada, validación de filas, vista previa y estrategias para duplicados.
- Respaldo completo .katalog y ZIP con fotos independientes, sin base64; verificación SHA-256 y restauración transaccional. CSV con fotos o solo datos.
- Workflow opcional de firma permanente; ver [firma](docs/signing.md).
- Tema claro y oscuro, y enlace a Releases.

## Instalar y actualizar

Consulta [instalación y actualización sin pérdida de datos](docs/install.md). El APK debug de 0.9.0 no se puede convertir en un APK distribuido con otra firma: se requiere una migración de respaldo inicial si no se conserva la clave anterior. Las versiones firmadas de distribución conservan la misma identidad.

## Compilar y probar

Requisitos: JDK 17, Gradle 8.9, SDK Android API 35 y Build Tools 35.0.0. Abrir el repositorio con Android Studio o ejecutar:

```bash
bash tests/run.sh
gradle :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

APK de prueba: `app/build/outputs/apk/debug/app-debug.apk`. El workflow de GitHub Actions genera un artefacto si la compilación y lint terminan correctamente. El APK debug no tiene firma permanente de distribución. El workflow manual Signed Android APK puede utilizar una clave privada configurada por el propietario.

## Datos y respaldos

Almacenamiento local SQLite privado, con migración transaccional de la 0.1.0; identificadores UUID y fecha de modificación preservados. Las imágenes se guardan en el directorio privado photos/ con referencias SHA-256 y miniaturas. El JSON/CSV de intercambio conserva el esquema 1. No requiere Internet salvo consultas opcionales de metadatos. La migración conserva el archivo catalog-v1.json original y no vuelve a ejecutarse después de completarse. La importación permite elegir si omitir coincidencias, conservar UUID distintos o actualizar fichas de UUID coincidente. No elimina fichas ausentes en el respaldo. Para recuperar una copia completa en un dispositivo nuevo, importar .katalog o ZIP a un catálogo vacío conservando ejemplares distintos. Los datos e imágenes permanecen en el almacenamiento de la app hasta exportarlos; desinstalar elimina los datos locales.

- CSV acepta coma, punto y coma o tabulador; UTF-8, comillas dobles y saltos de línea dentro de celdas. Se requiere asociar una columna a Título (o usar los metadatos propios). Se sugieren asociaciones para encabezados conocidos y se pueden omitir columnas. La categoría predeterminada es seleccionable. Otras columnas pueden guardarse como campos personalizados. Exportación propia incluye `fields_json`, `photos_json`, `category_fields_json` para conservar información. Las columnas visibles editadas prevalecen sobre los campos coincidentes en `fields_json`.
- JSON incluye categorías, registros, atributos y fotos codificadas en base64. Conserva categorías vacías; CSV no garantiza conservar categorías sin registros.
- Ya no existe el límite de 40 MiB del catálogo activo. La importación CSV/JSON mantiene un límite provisional de 64 MiB y 8 MiB por imagen; la exportación escribe por registro y puede producir archivos mayores. El formato .katalog/ZIP separa las fotografías y las procesa una a una; límite de seguridad de 16 GiB de contenido sin comprimir, 64 MiB de manifiesto, 8 MiB por foto y 100 000 fotos únicas. Es recomendable exportar periódicamente; consulta [la especificación](docs/backup-format.md).
- Los APK debug de distintos ejecutores CI pueden utilizar firmas distintas: antes de desinstalar una versión anterior, guarda un JSON y comprueba que el archivo exista. Una actualización con la misma firma conserva los datos y activa la migración; una reinstalación requiere importar el respaldo. Se ha preparado el workflow, pero la clave permanente debe generarse y configurarse por el propietario. Ver [firma](docs/signing.md).
- Las cifras monetarias se suman por moneda, sin conversión ni actualización automática de valores. El precio y valor se interpretan como importe total declarado por ficha, no precio unitario.
- Los respaldos JSON y .katalog/ZIP preservan por defecto UUID distintos, incluso con ISBN repetido. CSV omite por defecto posibles coincidencias. El usuario puede seleccionar otra estrategia antes de aplicar. Una actualización por UUID reemplaza la ficha completa, incluidas sus fotos. Las filas inválidas se muestran y solo se excluyen si se confirma la importación.
- [CSV de ejemplo](docs/example-import.csv) con datos ficticios para probar el mapeo.

## Roadmap hasta 1.0

| Versión | Objetivo |
|---|---|
| 0.1.x | Validación en dispositivos reales, correcciones de compatibilidad, experiencia de captura y accesibilidad. |
| 0.2.x | SQLite/migración del esquema 1, fotos de alta resolución, miniaturas y gestión de almacenamiento; escáner ISBN/EAN/UPC y primera integración Open Library. |
| 0.3.x | Importador con mapeo de columnas, vista previa por registro, estrategias de duplicados y validación; respaldo ZIP completo; formato portable .katalog documentado. |
| 0.4.x | Campos tipados, obligatorios y reordenables; detalle de ficha; series, variantes, edición masiva, listas de deseos, préstamos con historial, lectura, valores históricos, colecciones inteligentes. |
| 0.5.x | Metadatos ISBN (Open Library/Google Books), música (MusicBrainz/Discogs), cómics y manga según disponibilidad y términos; portada y selección manual de resultados. |
| 0.6.x | Búsqueda y estadística avanzada, filtros combinados, exportación de reportes y mejoras de visualización. |
| 0.7.x | Protección opcional con PIN/biometría, comprobación de nuevas versiones, firma de distribución. |
| 0.8.x | Aplicación de escritorio Ubuntu/Windows y sincronización opcional, sin cuentas obligatorias; conflictos y borrados gestionados. |
| 0.9.x | Beta: sincronización local cifrada, perfiles vinculados, revisión de conflictos y borrados, pruebas multiplataforma y accesibilidad. |
| 1.0.0 | Primera distribución: paquetes actualizables, verificación de firma permanente, pruebas de actualización de paquetes y conservación de datos; quedan pruebas físicas y auditoría externa. |
| 1.0.1 | RPM para Fedora y BIN autónomo para Linux, con actualizaciones por formato. |
| 1.1.0 | Goodreads por CSV, tipos personalizados, libros digitales, vínculos entre ejemplares y seguimiento de lectura. |

La licencia se conserva en `LICENSE`.
