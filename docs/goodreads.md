# Katalog 1.1.0: Goodreads y tipos personalizados

## Goodreads

En Android: Administrar → Goodreads. En escritorio: botón Goodreads.

1. En https://www.goodreads.com/review/import inicia sesión directamente en Goodreads y exporta la biblioteca CSV. Katalog no recibe ni almacena tu contraseña.
2. Abre Comparar/importar CSV de Goodreads. Katalog identifica coincidencias exactas por ISBN válido (ISBN-10 se normaliza a ISBN-13) o Book Id. Si hay varias copias o datos discordantes, no se aplica la fila automáticamente; revisa manualmente. Título y autor son solo indicios, no identidad de edición.
3. Importa rellenando los campos vacíos, o selecciona explícitamente actualizar los datos de lectura. Se conservan las fotos, el estado de propiedad, los UUID y los demás campos existentes. No se eliminan fichas. Si Goodreads no declara propiedad, el libro se registra como Sin confirmar o Deseado. Las fechas y estrellas se importan cuando son válidas.
4. Exporta todos los libros identificados por ISBN válido o, después de comparar un CSV reciente, solo los que faltan en Goodreads. El CSV excluye ISBN inválidos/ausentes y deduplica copias de la misma edición y obras vinculadas. Revísalo, y súbelo en Goodreads mediante Import from a File. El archivo generado no es una confirmación de que Goodreads haya aceptado cada libro.
5. Para conocer el resultado, vuelve a exportar Goodreads y compara. No hay sincronización automática, eliminación remota ni transferencia de carátulas personales a Goodreads. Goodreads decide qué columnas y ediciones acepta. Prueba primero un pequeño lote.

## Tipos de objeto

Crea un tipo nuevo en Administrar / Tipos de objeto. Puedes partir de cero o copiar campos y reglas de otra categoría. Configura orden, tipo, opciones, obligatoriedad y valor predeterminado (solo fichas nuevas). Se mantiene el título común obligatorio; los campos especializados no sustituyen los campos originales.

El tipo «Libros digitales» se añade sin sobrescribir un tipo del mismo nombre existente. Tiene ISBN, formato, plataforma, tamaño, archivo local y enlace. Vincula archivos explícitamente con el selector, y ábrelos con un lector instalado. No se copian ebooks a Katalog ni se transfieren por red. Las rutas y permisos pueden no existir en otro dispositivo: vuelve a vincular el documento allí. Las referencias son metadatos y pueden aparecer en respaldos; no almacenes credenciales en enlaces.

Vincula ejemplares de una misma obra desde su ficha. Se guardan como ejemplares independientes; no se mezclan sus atributos. Los vínculos apuntan a un identificador de grupo conservado en metadatos. Para lectura puedes indicar estado, páginas, porcentaje, fechas ISO, calificación y reseña. La sincronización existente incluye los nuevos campos y categorías; ante reglas concurrentes del mismo campo conserva la configuración local. Actualiza todos los dispositivos antes de sincronizar. No se borra ni renombra en masa una categoría para evitar perder campos.

En escritorio la búsqueda de metadatos usa Open Library o Google Books (clave API propia opcional según proveedor), con confirmación antes de rellenar y descargar carátula.
