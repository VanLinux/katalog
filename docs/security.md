# Protección de acceso (0.7.0)

En **Administrar → Seguridad** puedes activar un PIN de 6 a 12 dígitos. Se requiere repetirlo al configurar. No existe cuenta, envío de PIN ni recuperación por correo. Conserva un respaldo completo fuera de la app y recuerda el PIN.

- El verificador de PIN utiliza una sal aleatoria de 32 bytes, PBKDF2-HMAC-SHA-256 (600 000 iteraciones), una clave HMAC no exportable en Android Keystore y comparación de tiempo constante.
- Desde el quinto intento incorrecto se impone una espera de 30 segundos; aumenta en intentos posteriores hasta 15 minutos. El estado se conserva en preferencias privadas, usando reloj monotónico y reloj de pared. La biometría correctamente autenticada puede desbloquear y reiniciar los intentos si estaba habilitada.
- Puedes bloquear manualmente, al iniciar la aplicación de nuevo y cuando regresas después de estar fuera: inmediato, 30 segundos (predeterminado), 1 minuto o 5 minutos. La elección de tiempo se refiere a salir de la aplicación, no a inactividad mientras se lee una ficha. Se conservan los borradores y se posponen resultados de la cámara, selector de archivos y operaciones durante el bloqueo.
- El PIN actual se requiere para cambiarlo, desactivar el acceso protegido, habilitar/deshabilitar biometría o cambiar el tiempo. La biometría fuerte se gestiona con el diálogo de Android; se requiere que esté disponible y registrada. Katalog no accede a ni almacena huellas o datos biométricos. Si falta biometría, el PIN sigue disponible.
- Con PIN activo se protege la ventana de la app y sus diálogos mediante FLAG_SECURE; la pantalla de bloqueo también está protegida. Puede variar según los componentes del sistema, dispositivos y versiones de Android. La cámara, el selector de archivos y el navegador son aplicaciones externas.
- **Bloqueo de acceso, no cifrado de datos.** La base SQLite, imágenes y respaldos conservan el formato anterior. La aplicación no exporta el PIN, su verificador ni la configuración de seguridad. Una persona con acceso privilegiado al dispositivo puede acceder a archivos o modificar la aplicación; no se garantiza protección ante un dispositivo rooteado o comprometido. Los respaldos deben guardarse en un lugar seguro.
- Si olvidas el PIN, usa biometría si ya estaba habilitada. Puedes entonces exportar un respaldo; para modificar el PIN se exige el PIN anterior. Si ninguna opción está disponible, no hay bypass del PIN. Reinstalar o borrar datos elimina la colección local; solo hazlo tras confirmar que tienes un respaldo externo utilizable.

## Actualizaciones

En **Administrar → Buscar actualizaciones** se consulta de forma explícita la API pública de GitHub, sin compartir los datos de la colección. Se compara la versión numéricamente. Se consideran etiquetados de Releases con el APK de distribución de Katalog y artefactos de prueba no caducados de la rama main. Una falla de consulta se distingue de la ausencia de una versión nueva. No se descargan ni instalan paquetes automáticamente ni se asume que una compilación de prueba tiene la misma firma que la instalada.

La firma de distribución es independiente del bloqueo con PIN. Consulta [firma permanente](signing.md).
