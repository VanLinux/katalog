# Consulta de metadatos (0.5.0)

En una ficha nueva o existente, pulsa **Buscar metadatos**. Elige el servicio; comprueba los criterios y el resultado de edición antes de usar **Rellenar vacíos** o **Reemplazar**. El código, si está presente, tiene prioridad. Borra un código anterior si quieres buscar por título. Una carátula se descarga únicamente al seleccionar la opción y puede no estar disponible; conserva la posibilidad de fotografiar o seleccionar una imagen.

- [Open Library](https://openlibrary.org/dev/docs/api/search): libros, revistas, cómics y manga indexados. La búsqueda distingue obra y edición cuando la API proporciona edición; los datos de primera publicación no sustituyen el año de edición. Se muestran hasta doce resultados. El botón Consultar ISBN mantiene el flujo anterior.
- [Google Books](https://developers.google.com/books/docs/v1/using): libros, cómics y manga indexados, por ISBN, título y autor. Habilita Books API en un proyecto de Google Cloud y usa una clave API propia. No se guarda la clave en preferencias, fichas, código ni respaldos. Las cuotas y permisos pertenecen al proyecto.
- [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API/Search): ediciones físicas de discos, formato, artista, sello, país, número de catálogo y pistas si están disponibles. La búsqueda se limita a una solicitud por segundo y la carátula se consulta en Cover Art Archive bajo demanda.
- [Discogs](https://support.discogs.com/hc/en-us/articles/360009334593-API-Terms-of-Use): se abre su página de búsqueda de ediciones, sin integrar ni almacenar automáticamente datos o imágenes de su API por sus condiciones de almacenamiento y redistribución. Consulta la edición y registra tu información manualmente.
- No se integra AniList como fuente persistente por sus [condiciones de uso](https://docs.anilist.co/guide/terms-of-use); los cómics y manga se buscan por edición bibliográfica, no por capítulos de servicios en línea.

La aplicación trabaja localmente cuando no se usan estas consultas. Solo envía los criterios escritos al proveedor elegido y la clave si se utiliza Google Books. No envía la colección, fotografías, préstamos ni valores. Los servicios externos pueden tener límites de uso, cambios, errores o resultados incompletos. Revisa los metadatos y derechos aplicables a las imágenes antes de compartir respaldos con terceros. No se descargan libros, música ni archivos de contenido protegido.

Pruebas automatizadas de analizadores mediante respuestas ficticias; las consultas reales requieren conexión y, para Google Books, una clave válida. 
