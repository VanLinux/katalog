# Katalog

Catálogo personal universal para Android, con una interfaz Gruvbox y funcionamiento local sin cuentas ni publicidad.

**Versión 0.2.0 — desarrollo, no estable.** Android 8.0 (API 26) o posterior; interfaz en español.

## Funciones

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
- Importar y exportar CSV y JSON mediante el selector de documentos de Android. El JSON lleva imágenes y categorías, y es el respaldo preferente.
- Tema claro y oscuro, y enlace a Releases.

## Compilar y probar

Requisitos: JDK 17, Gradle 8.9, SDK Android API 35 y Build Tools 35.0.0. Abrir el repositorio con Android Studio o ejecutar:

```bash
bash tests/run.sh
gradle :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

APK de prueba: `app/build/outputs/apk/debug/app-debug.apk`. El workflow de GitHub Actions genera un artefacto si la compilación y lint terminan correctamente. No contiene firma permanente de distribución.

## Datos y respaldos

Almacenamiento local SQLite privado, con migración transaccional de la 0.1.0; identificadores UUID y fecha de modificación preservados. Las imágenes se guardan en el directorio privado photos/ con referencias SHA-256 y miniaturas. El JSON/CSV de intercambio conserva el esquema 1. No requiere Internet salvo consulta opcional a Open Library. La migración conserva el archivo catalog-v1.json original y no vuelve a ejecutarse después de completarse. La importación combina por UUID sin sobrescribir fichas existentes. No elimina fichas actuales. Para recuperar una copia idéntica en un dispositivo nuevo, importar JSON a un catálogo vacío. Los datos e imágenes permanecen en el almacenamiento de la app hasta exportarlos; desinstalar elimina los datos locales.

- CSV acepta coma, punto y coma o tabulador; UTF-8, comillas dobles y saltos de línea dentro de celdas. Se requiere la columna `Título`, `title` o `titulo`. `category` o `Categoría` son opcionales; por defecto Libros. Otras columnas se guardan como campos personalizados. Exportación propia incluye `fields_json`, `photos_json`, `category_fields_json` para conservar información. Las columnas visibles editadas prevalecen sobre los campos coincidentes en `fields_json`.
- JSON incluye categorías, registros, atributos y fotos codificadas en base64. Conserva categorías vacías; CSV no garantiza conservar categorías sin registros.
- Ya no existe el límite de 40 MiB del catálogo activo. La importación CSV/JSON mantiene un límite provisional de 64 MiB y 8 MiB por imagen; la exportación escribe por registro y puede producir archivos mayores. El respaldo ZIP con importación en streaming se desarrollará en 0.3.x. Es recomendable exportar periódicamente.
- Los APK debug de distintos ejecutores CI pueden utilizar firmas distintas: antes de desinstalar una versión anterior, guarda un JSON y comprueba que el archivo exista. Una actualización con la misma firma conserva los datos y activa la migración; una reinstalación requiere importar el respaldo. No se ha configurado aún una firma permanente.
- Las cifras monetarias se suman por moneda, sin conversión ni actualización automática de valores. El precio y valor se interpretan como importe total declarado por ficha, no precio unitario.
- Al importar no se deduplican automáticamente los códigos de distintos UUID; el usuario revisará esos casos en un importador avanzado.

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
| 0.9.x | Beta: rendimiento, migraciones, recuperación de respaldo, pruebas multiplataforma y accesibilidad. |
| 1.0.0 | Estable tras pruebas de instalación, actualización, importación/exportación y recuperación sin pérdida de datos. |

La licencia se conserva en `LICENSE`.
