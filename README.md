# PIXEL TAPE — Android nativa

Reproductor retro para Android que reproduce y descarga música desde tus
propios servidores **WebDAV** o **SFTP**, con escucha sin conexión en LOCAL.
La reproducción continúa en segundo plano con la pantalla apagada.

## Qué hace

- **PLAY**: cassette animado propio por álbum (misma dirección en ambas
  bobinas; la de menos cinta gira más rápido), controles de transporte,
  shuffle/repeat, volumen y visualizador de altura fija. Nunca se muestra
  señal falsa: si el `Visualizer` del sistema no entrega onda real, la UI
  usa animación explícita.
- **EXPLORAR**: lista fusionada de tus fuentes WebDAV/SFTP. Descarga
  canciones sueltas o álbumes completos (recursivo) con el icono de la fila.
  Soporta listas `.m3u`/`.m3u8`: al tocar una lista suena en su orden.
- **LOCAL**: árbol espejo del servidor (sin mezclar fuentes), búsqueda
  difusa (sin acentos, por subsecuencia; al encontrar un álbum aparecen
  también sus canciones), reproducción por carpeta y cola de descargas
  persistente con pausa/seguir/cancelar y reanudación por `Range`.
- **AJUSTES**: fuentes múltiples (URL/usuario/clave y carpeta inicial),
  carpeta destino SAF en interno/SD, idioma de la interfaz
  (EN/ES/IT/FR/DE/PT) persistido.

## Datos y seguridad

- Fuentes y cola en Room; contraseñas solo en
  `EncryptedSharedPreferences` (Keystore). Nunca en claro en la BD.
- Certificados: pinning por host solo tras confirmación explícita del
  usuario en el diálogo. Si la huella cambia, vuelve a preguntar.
- Descargas siempre a disco (temporal + copia a SAF si hay carpeta
  elegida); nunca un fichero entero en memoria.
- Al reproducir por WebDAV se inyecta `Authorization` Basic por fuente en
  el servicio (`?src=<id>`); no se incrusta la credencial en la URL.

## Compilar

Requisitos: JDK 21 o 23 y Android SDK (compileSdk 35).

```bash
cd native-app
export JAVA_HOME=$(/usr/libexec/java_home -v 23)   # macOS; en Linux, tu JDK 21/23
./gradlew assembleDebug
```

APK de debug: `native-app/app/build/outputs/apk/debug/app-debug.apk`.

`local.properties` (con `sdk.dir`) es local y está en `.gitignore`.

## Notas

- Segundo plano: `MediaSessionService` foreground `mediaPlayback` con
  WakeLock, AudioFocus y notificación con controles. Cerrar la app desde
  Recientes no detiene la música en curso.
- El slider de posición solo hace seek al soltar (`onValueChangeFinished`).
- Idioma por defecto: inglés. Se cambia en AJUSTES y persiste al reiniciar.
