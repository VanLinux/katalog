# Respaldo Katalog v1 (desde 0.3.0)

Los archivos `.katalog` y `.zip` generados por la aplicación tienen la misma estructura ZIP estándar. El encabezado ZIP, no la extensión, identifica el contenedor.

```
manifest.json
photos/
  <SHA-256 en minúsculas>.img
  ...
```

El primer miembro del ZIP es `manifest.json`, UTF-8:

```json
{
  "format": "katalog-backup",
  "version": 1,
  "createdAt": 1798500000000,
  "catalog": {
    "schema": 1,
    "categories": {"Libros": ["ISBN-13"]},
    "items": [{
      "id": "8f4fe763-1a6f-4c68-8cc0-c945be3f9c22",
      "category": "Libros",
      "fields": {"Título": "Ejemplo"},
      "updatedAt": 1798500000000,
      "photos": []
    }]
  }
}
```

`photos` es una lista ordenada de referencias SHA-256 hexadecimales de 64 caracteres. La primera es la portada. Para cada referencia presente en cualquier ficha existe un único miembro `photos/<referencia>.img` con los bytes originales almacenados por Katalog. La extensión .img es genérica: el contenido puede ser JPEG, PNG u otro formato soportado. Si dos registros comparten una imagen, se guarda una sola copia. Las miniaturas se regeneran localmente.

El importador verifica formato y versión, estructura de metadatos, nombres de miembros, ausencia de entradas repetidas o desconocidas, presencia de todas las imágenes, límites de tamaño y SHA-256 de cada imagen. No extrae rutas de archivos arbitrarias. El respaldo se lee secuencialmente, una imagen por vez, y las modificaciones SQLite se aplican transaccionalmente solo después de validar todas las entradas. Los archivos creados por una restauración fallida y sin referencias se eliminan.

Límites de seguridad: manifiesto de 64 MiB, 8 MiB por fotografía, 100 000 imágenes únicas y 16 GiB de contenido sin comprimir. Se requiere espacio libre en el dispositivo. Los metadatos permanecen en memoria. El ZIP no está cifrado; contiene los datos e imágenes privados del catálogo. No incluye las preferencias visuales, credenciales, miniaturas ni archivos huérfanos.

## Importación
- **Omitir coincidencias:** omite UUID que ya existen y posibles duplicados por código o título/autor/edición/tomo/año (solo si al menos una ficha carece de identificador).
- **Conservar ejemplares distintos:** conserva UUID diferentes incluso si se repite un ISBN. Omite UUID existentes. Es el valor predeterminado para respaldos JSON/ZIP.
- **Actualizar UUID existentes:** reemplaza la ficha completa si su UUID coincide; mantiene los UUID distintos. No elimina fichas que no aparecen en el archivo.

Los datos CSV y JSON anteriores conservan su esquema compatible. Un CSV sin fotografías exporta metadatos; no constituye un respaldo completo. Para restaurar una copia completa en otro dispositivo, usar .katalog o ZIP y conservar ejemplares distintos en una instalación vacía.
