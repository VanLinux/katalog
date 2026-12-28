# Katalog 0.9.0 / 1.0.0 · Sincronización por red local

Disponible en Android 8+ y las ediciones de escritorio Linux/Windows x64. El catálogo permanece local. Antes de actualizar o sincronizar, conserva un respaldo independiente .katalog. El protocolo de red requiere 0.9.0 o posterior en ambos extremos; los intercambios manuales de 0.8.0 siguen disponibles.

## Conectar

1. Conecta los dispositivos a la misma red privada IPv4 (Wi-Fi/Ethernet), sin aislamiento de clientes. Abre Administrar → Sincronización por red local en Android, o Red local en escritorio.
2. En uno, pulsa **Autorizar dispositivo** y nombra al otro equipo. Selecciona la dirección IP de esa red e inicia el anfitrión. Elige revisar todo (predeterminado) o aceptar automáticamente altas/actualizaciones causales sin conflictos ni borrados.
3. En el otro, escanea el QR con Android, o copia y pega el código privado desde el anfitrión. Guarda un nombre. Cada autorización de anfitrión genera una clave distinta de 256 bits. No compartas la clave; cualquier poseedor puede acceder a la sesión abierta de ese perfil. Revocar la autorización elimina la clave guardada; desvincular quita el código local.
4. Pulsa **Sincronizar ahora** en el cliente. Recibe el catálogo, muestra la revisión, y aplica los cambios confirmados localmente. Después envía el catálogo combinado de vuelta. El anfitrión recibe una propuesta y revisa antes de aplicar (o aplica cambios seguros si lo habilitaste). La confirmación de recepción no significa que el otro equipo haya guardado los cambios.
5. Si se interrumpe la conexión, el guardado local que terminó se conserva. Repite el intercambio; las revisiones causales evitan duplicados. Si la IP cambia por DHCP, abre de nuevo el anfitrión con el mismo perfil y actualiza el código del cliente.

Si el anfitrión no está disponible, comprueba la IP, misma red y firewall. Solo hace falta permitir TCP **47892** entrante para el proceso Katalog en una red privada; no desactives el firewall ni configures reenvío de puertos. Por diseño no se permiten endpoints IPv4 públicos ni nombres de dominio. Esta beta no incluye descubrimiento mDNS, IPv6 o NAT traversal.

## Automático y conflictos

El modo **Auto cada 2 min** en el cliente intenta conectar inmediatamente y luego cada dos minutos mientras el panel está abierto (Android: en primer plano y desbloqueado). El anfitrión debe permanecer abierto y tener activada la aceptación segura para sincronizar sin intervención; vuelve a escuchar después de aplicar. Cualquier borrado o conflicto exige revisión. Cierra el panel para detener el servicio. En Android el anfitrión se cierra al salir al fondo, al bloquear, al destruir la actividad o al salir del panel. No se ejecutan servicios en segundo plano ni se despierta el teléfono. Una IP cambiada debe actualizarse manualmente; no hay sincronización por internet.

Se usa el motor de relojes vectoriales de 0.8.0. Los metadatos se intercambian completos (incluyendo revisiones y tombstones) y se aplican solo los cambios lógicos necesarios; las fotografías se solicitan por SHA-256 únicamente si no están disponibles e íntegras en el receptor. Para usar los mismos controles y validaciones de importación se crea provisionalmente un .katalog local completo con las fotos reutilizadas, por lo que se necesita espacio libre. Los perfiles no se exportan con la colección. Las categorías se unen, su orden y las definiciones locales incompatibles prevalecen.

## Transporte y límites

El protocolo Katalog LAN v1 usa TCP con autenticación mutua HMAC-SHA-256 sobre nonces aleatorios nuevos en cada sesión. La clave aleatoria de vinculación se comparte solo fuera de banda (QR/código); las dos direcciones usan claves de sesión independientes derivadas con HMAC-SHA-256 y registros AES-256-GCM con nonces secuenciales y longitud autenticada. Solo se acepta una conexión activa y una propuesta pendiente a la vez; los temporales se validan y se eliminan tras la revisión. El servidor se enlaza a la IP elegida, no a las interfaces públicas. La revisión de archivo conserva las validaciones y límites de .katalog (64 MiB metadatos, 8 MiB por fotografía, 16 GiB total, 100 000 referencias únicas).

Es un protocolo de desarrollo con primitivas estándar, no una implementación TLS ni una auditoría de seguridad independiente; no ofrece secreto hacia adelante si la clave de vinculación se compromete. Las claves se guardan en almacenamiento privado local de la aplicación (en escritorio con permisos de archivo restringidos cuando el sistema lo admite). Protege el dispositivo y revoca claves expuestas. Los datos locales, respaldos CSV/JSON/.katalog y temporales no están cifrados en reposo por Katalog. La protección PIN de Android no cifra la base de datos. No expongas el puerto a internet.

## Verificación

El conjunto de pruebas Java de escritorio realiza conexiones TCP loopback cifradas reales, prueba rechazo de clave equivocada, transferencia bidireccional, reutilización de imágenes, conflicto edición/borrado, propagación causal y perfiles. El pipeline Android compila, ejecuta lint y sus pruebas de migración, importación, seguridad y sincronización offline. Es necesaria una prueba final con teléfono real y redes Wi-Fi/Windows/Linux antes de considerar estable.
