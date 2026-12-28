# Estadísticas y reportes (0.6.0)

## Búsqueda y filtros

Busca por varios términos, en cualquier orden, en título, autor, códigos, etiquetas y demás campos descriptivos. Se ignoran diferencias de mayúsculas y acentos; los ISBN válidos se reconocen con o sin guiones y con equivalencia ISBN-10/13.

El botón **Filtros** permite combinar categorías y estados (selección múltiple); autor, género, etiqueta, ubicación, cualquier campo personalizado, año, fechas de adquisición, moneda y rango de precio, carátula y lectura. Dentro de cada grupo de selección múltiple basta una coincidencia; el resto de criterios se combinan con AND. Para un intervalo de precios es obligatorio indicar moneda. Los valores ausentes o no válidos no son coincidencias de intervalos. Las fechas se escriben en formato AAAA-MM-DD. Se pueden quitar todos los filtros o borrar por separado la búsqueda. El menú de opciones da acceso al orden, formato de vista, edición masiva y exportación de inventario.

## Indicadores

En **Estadísticas** puedes alternar entre Catálogo completo y Filtro actual. Los totales por categoría, estado, deseos y carátula cuentan fichas. Las fichas propias son En colección y Prestado. El recuento de ejemplares propios suma la cantidad declarada por ficha (1 si está vacía); las cantidades no válidas se excluyen y se muestran por separado. Las adquisiciones mensuales cuentan las fichas propias con fecha válida; se muestran los últimos 12 meses con adquisiciones y todos los meses con datos se exportan.

Los costos y valores declarados corresponden al importe total por ficha (no precio unitario). Se suman por moneda, sin conversión, y se indica cuántas fichas tienen un importe válido. Los valores vacíos, negativos o fuera del rango admitido se excluyen; no se sustituyen por cero. Una valoración con moneda explícita utiliza esa moneda, aunque difiera de la moneda de adquisición.

La gráfica de valoraciones toma las fichas propias actuales incluidas en el alcance, no reconstruye la composición histórica del catálogo. A partir de los eventos de **Registrar valoración**, se toma el último importe conocido de cada ficha al cierre de cada mes; en eventos con la misma fecha prevalece el último registrado. Una ficha sin historial fechado no aparece en esa suma. Si cambia la moneda de una valoración deja de contarse en la moneda anterior; una serie mensual sin datos se deja vacía. Se muestran hasta 24 meses terminando en el mes del último registro histórico. La cobertura (fichas con valoración / fichas propias del alcance) permite detectar cambios de muestra. No se extrapolan valores ni se mezclan monedas.

Las series se agrupan por categoría, nombre y edición; cuentan números de tomo distintos poseídos, las fichas deseadas no cubren faltantes. Los datos existentes no se migran ni se modifican por calcular estadísticas.

## Exportar reportes

Estadísticas → Exportar reporte:
- **HTML imprimible**: resumen, distribución, lectura, importes, adquisiciones, valores mensuales, series e inventario compacto. Es un archivo local sin dependencias, puede abrirse en un navegador e imprimirse o guardarse como PDF mediante la función de impresión del dispositivo.
- **CSV de indicadores**: tabla analítica con indicador, grupo, periodo, moneda, valor, fichas con dato y alcance. Se pueden procesar los indicadores en una hoja de cálculo.
- **CSV de inventario**: fichas del alcance con información descriptiva, de adquisición, valoración, estado y carátula presente/ausente. No contiene notas, fotografías ni datos personales de préstamos. Se protegen las celdas que podrían interpretarse como fórmulas.

Los reportes no reemplazan el respaldo JSON, CSV completo o .katalog. La importación/exportación de respaldos permanece compatible con las versiones anteriores.
