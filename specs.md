# PIXEL TAPE — Specs

App Android nativa (Kotlin/Compose/Media3). Reproduce por streaming o
LOCAL desde fuentes propias **WebDAV/SFTP**; descarga álbumes completos
conservando carpetas; sigue sonando en fondo con pantalla apagada.

## Global

- Tabs: **PLAY / EXPLORAR / LOCAL / AJUSTES**, cabecera fija por tab
  (PLAY muestra la marca `PIXEL TAPE`).
- UI centrada, máx. 560dp. i18n **EN/ES/IT/FR/DE/PT** persistido
  (defecto EN). Textos cortos y minimalistas.

## PLAY

- Cassette SVG/Canvas por álbum: identidad derivada del hash
  (paleta/manchas/tipo/serie `No xxxx`), bobinas en el mismo sentido
  (menos cinta = más rápido), packs según progreso.
- Controles: prev/play-pause/next, shuffle, repeat OFF/ALL/ONE, VOL.
  Slider hace seek solo al soltar.
- EQ de **altura fija** (26dp, el panel nunca salta). Nivel real solo
  si `Visualizer` confirma señal; si no, animación explícita.
- **Portada**: si la carpeta/padre tiene imagen (`folder/cover/front.jpg`
  o similar), se muestra sobre el cassette; al tocarla se amplía en
  visor. Sin portada, solo cassette.
- Fondo: `MediaSessionService` foreground `mediaPlayback` + WakeLock +
  AudioFocus + notificación con controles/artwork. No para al apagar
  pantalla ni al cerrar la app desde Recientes. Pausa si salen auriculares.

## EXPLORAR

- Lista fusionada de fuentes configuradas; carpetas, audio, `.m3u/.m3u8`
  e imágenes. Buscador oculto tras lupa (foco al abrir).
- **Pull-to-refresh**: recarga la carpeta actual.
- Al entrar en una carpeta, su **portada sale grande arriba** centrada;
  al tocarla (o tocar la fila de imagen) se abre el visor. Las imágenes
  **nunca** entran en la cola de audio.
- Toque en pista: reproduce (streaming o LOCAL si ya está guardada).
  Toque en lista `.m3u`: suena en su orden (relativas, externas y
  cruzadas con LOCAL).
- Icono derecha: descargar pista/álbum (álbum = recursivo).
  Marca estado: ✔ guardado, ⏳ en cola, subtítulo `· Guardada/En cola`
  en verde; carpetas con algo guardado también se marcan.
- **Deduplicación al encolar**: por `localId` (fuente+ruta). Si ya está
  en LOCAL o en cola/pausado no se duplica; si un álbum mezcla nuevo y
  conocido, solo entra lo nuevo. Aviso: “Ya está en la cola o guardado”.

## LOCAL

- Árbol espejo del servidor por fuente (sin mezclar): cabeceras con
  conteo/tamaño, icono ▶ para reproducir carpeta (solo audio) y 🗑.
- Buscador fuzzy tras lupa: sin acentos, subsecuencia por palabra;
  al coincidir un álbum aparecen también sus canciones. Al cerrar
  con X se limpia y se oculta.
- **Cola persistente** en Room: un trabajo a la vez, spool a disco,
  `Range`/skip con append solo si 206, reintentos con backoff,
  pausa/seguir/cancelar/reintentar/ocultar. Al terminar: copia a SAF
  si hay carpeta, o temporal indexado como caché. Barra flotante
  enlazada al panel COLA.

## AJUSTES / Datos

- Fuentes múltiples WebDAV/SFTP (nombre, host/URL, usuario, clave,
  ruta inicial). Contraseñas solo en `EncryptedSharedPreferences`
  (Keystore, AES256-GCM); Room guarda el resto. Esquema v1 con
  `fallbackToDestructiveMigration`.
- Destino SAF interno/SD persistido (uri+nombre); sin carpeta → caché
  interna. Conservar estructura de carpetas del servidor.
- Certificados: pinning por host (`host → SHA-256`) solo tras aceptar
  en diálogo (titular/emisor/caducidad/huella). Si cambia, repregunta.
- Streaming WebDAV: `Authorization` Basic inyectada por el servicio
  vía `?src=<id>`; nunca credencial incrustada en la URL.
- Carpeta inicial por fuente y última ruta navegada persistidas.

## Formatos

- Audio: mp3/ogg/oga/opus/m4a/flac/wav/aac/webm. Listas: m3u/m3u8.
  Imagen (solo portada/visor): jpg/jpeg/png/webp/gif/bmp.
