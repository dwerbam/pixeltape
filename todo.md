# TODO — PIXEL TAPE

 backlog de mejoras, **sin implementar** hasta revisarlas. Estado:
 `propuesta` → `aprobada` → `hecha`.

## Usabilidad (aprobadas el 28/12/2026)

1. **Acciones rápidas de cola** — `hecha` (`aa8574b`, validada en teléfono)
   - Menú al mantener pulsado un tema: Reproducir ahora / Reproducir a
     continuación / Añadir a la cola / Descargar.
   - Acción “Reproducir a continuación” (además del actual “+ al final”).
   - Añadir carpetas completas a la cola desde EXPLORAR y LOCAL
     (ignorar imágenes y listas `.m3u`).
   - Esfuerzo: medio-bajo.

2. **Mini-reproductor global** — `hecha` (validada en teléfono)
   - Barra compacta sobre la navegación inferior en EXPLORAR/LOCAL/AJUSTES:
     portada/título, pausar/reanudar, siguiente, toque → PLAY.
   - Coordinar con la barra flotante de descargas existente.
   - Esfuerzo: medio-bajo.

3. **Restaurar la sesión** — `hecha` (validada en teléfono, commit pendiente de este bloque)
   - Persistir cola “Up next”, tema/índice actuales, posición dentro
     del tema, pestaña activa y scroll por pestaña.
   - Al volver: reproducción **pausada**, nunca automática.
   - Esfuerzo: medio.
   - Priorizar lo último: solo si perder la cola al cerrar molesta.

## Visuales (propuestas — revisar)

V1. **Portadas en filas de EXPLORAR/LOCAL** — `descartada` (28/12/2026, no convence)
   - Miniatura cuadrada a la izquierda de cada carpeta/álbum cuando
     haya `folder.jpg`/`cover.*` (sin descargar carpetas enteras solo
     para la miniatura: perezoso con caché en disco).
   - En LOCAL, las pistas podrían mostrar la miniatura del álbum en
     vez del icono de disco genérico.
   - Ganancia: se reconoce el álbum sin abrirlo. Riesgo: rendimiento
     y datos si se precarga todo; mitigar con caché + carga visible.
   - Decisión: no implementar por ahora; la portada ya sale al entrar
     en la carpeta y en PLAY.

V2. **Modo “deck” en PLAY: cassette o portada a pantalla casi completa** — `hecha` (validada en teléfono)
   - Alternar con un toque entre cassette y portada grande centrada,
     respetando el scroll guardado y sin tapar los controles.
   - Ganancia: ver la carátula en grande sin abrir el visor.
     Alternativa más simple: portada a mayor tamaño que el actual.

V3. **Theming / color del álbum en toda la pantalla** — `hecha` (validada en teléfono)
   - Extraer 1–2 colores de la portada (o de la identidad por álbum ya
     existente) y aplicarlos a bordes/acento de PLAY y del mini-reproductor.
   - Ganancia: cada álbum “suena” a un color. Riesgo: contraste y
     legibilidad; limitar a bordes y acentos, nunca al fondo de texto.

V4. **Ticker animado para títulos largos** — `hecha` (validada en teléfono)
   - Cuando el título/tema no cabe, desplazarlo en horizontal animado
     (marquesina) en vez de truncarlo con `…`: PLAY (título grande y
     subtítulo/ruta), mini-reproductor y, si sobra hueco, filas con
     nombres muy largos. Pausa entre vueltas, respeta el scroll guardado
     (sin saltos al cambiar de tab) y no anima si cabe.
   - Esfuerzo: bajo-medio.

## Rendimiento (revisado 30/12/2026)

U1. **Carpetas cerradas en LOCAL + fila en dos líneas** — `hecha` (validada en teléfono)
   - LOCAL arranca con carpetas de primer nivel cerradas (`▸`); toque en la
     fila para desplegar/replegar. La búsqueda fuzzy sigue plana (resultados
     directos sin desplegar).
   - Fila de carpeta: título completo arriba; debajo `n · tamaño` a la
     izquierda y ▶ ⋮ ≣+ 🗑 a la derecha. Borrar carpeta usa el mismo icono
     `Delete` que los ficheros (sin botón rosa grande).
   - Al tocar una canción (LOCAL y EXPLORAR) se pregunta el alcance:
     “🎧 Solo esta canción” / “💿 Álbum completo · N” / Cancelar. Con 1 tema
     en la carpeta reproduce directo. Los menús ⋮ no preguntan.
   - Esfuerzo: bajo-medio.

R1. **Listas perezosas (solo lo visible en pantalla)** — `hecha` (validada en teléfono)
   - **EXPLORAR ya está bien**: usa `LazyColumn` con `key` por
     `sourceId|remotePath` (solo compone las filas visibles). No tocar.
   - **LOCAL sí compone todo**: árbol recursivo y resultados de búsqueda
     dentro de `verticalScroll` (en el teléfono: 268 pistas). Cada filtro
     por carpeta recorre la lista completa en cada recomposición.
   - **UP NEXT también**: `forEachIndexed` dentro de `verticalScroll`
     en PLAY; con colas de álbumes enteros compone cientos de filas.
   - Plan: aplanar LOCAL a una sola `LazyColumn` (`key` por id, filas
     carpeta/pista como tipos de item, con estado de expansión) y dejar
     UP NEXT como bloque perezoso dentro de PLAY, o como `LazyColumn`
     anidada de altura fija. Conservar el scroll restaurado (hoy es
     `ScrollState`; pasaría a `LazyListState`).
   - Esfuerzo: medio. Ganancia: scroll fluido y arranque en frío con
     bibliotecas grandes.

R2. **Memoizar derivados en recomposición** — `hecha` (validada en teléfono, commit `482d737`)
   - `remember(tracks, vm.localFilter)` para resultados fuzzy y totales
     de carpeta; índice `Set`/`Map` de ids locales para
     `hasLocal`/`inQueue` en EXPLORAR (hoy `any`/`count` por fila).
   - Cachear por trabajo (label+done+total+pct) en el panel de descargas
     para no filtrar `items` por cada job en cada recomposición.
   - Esfuerzo: bajo. Ganancia: menos CPU al teclear en buscadores.

R3. **Carga de portada sin bloquear PLAY** — `hecha` (validada en teléfono, commits `482d737`+push)
   - Hoy la búsqueda de imagen remota lista carpeta y padre por cada
     cambio de tema; reutilizar el listado si la carpeta no cambió y
     limitar concurrencia. Sin cambios de UI.
   - Esfuerzo: bajo.

## Funcionales (propuestas — revisar)

F1. **Podcasts (RSS)** — `hecha` en rama `feat/podcasts` (pendiente validación en teléfono; verificada en emulador con feed real) · esfuerzo: medio-alto
  Pensado como fuente nueva, no como carpeta WebDAV:
   - **Modelo**: suscripción = URL de feed RSS/Atom + título/imagen del
     feed. Episodio = título, fecha, duración, enclosure (URL de audio),
     miniatura del episodio si existe. Sin descarga local obligatoria:
     streaming directo; opcional “guardar episodio” reutilizando la
     cola de descargas (Range no siempre disponible en CDNs: descargar
     a temp y marcar hecho, sin reanudar si el servidor no da 206).
   - **Datos**: tablas nuevas `podcast_feeds` / `podcast_episodes`
     (Room v2 con migración no destructiva, o `fallbackToDestructiveMigration`
     actual si se acepta perder solo datos de podcasts). Enlaces de
     episodios con la cola “Up next” como cualquier `RemoteEntry`
     sintético (sourceId = `podcast:<id>`, mediaItem por URL directa).
   - **UI**: sección en AJUSTES “Podcasts” para añadir/quitar feeds;
     pestaña o bloque dentro de EXPLORAR “Podcasts” con lista de
     episodios (nuevos primero, badge “nuevo”, duración, fecha).
     Acciones iguales: tocar = reproducir, `+` = encolar, ⬇ = guardar
     offline. Sin tocar carpetas del servidor.
   - **Auto-check**: al abrir EXPLORAR, refrescar feeds en segundo plano
     (ETag/Last-Modified si el feed los da) y marcar episodios nuevos;
     nada de polling agresivo ni cuenta obligatoria.
   - **Límites**: feeds con enclosure no-audio se ignoran con aviso;
     redirects http→https se siguen; algunas CDNs cortan el Range
     (descarga sin reanudar). Nada de scraping de plataformas cerradas.

F2. **Historial / “Recientes”** — `hecha` (validada en teléfono)
   - Últimos temas reproducidos (locales y remotos) con hora, en PLAY
     bajo la cola o en una sección de EXPLORAR; tocar reproduce.
   - Ganancia: volver a lo último sin recordar carpeta.

F3. **Filtros y ordenación en EXPLORAR/LOCAL** — `hecha` (commit `9135fd3`)
   - Ordenar por nombre/fecha/tamaño y filtrar por tipo
     (audio/lista/carpeta/imagen), persistido por pestaña.
   - Ganancia: bibliotecas grandes sin abrir cada carpeta a mano.

F4. **Compartir fuente por QR** — `hecha` (validada en teléfono)
   - Cada SOURCE en AJUSTES muestra un QR para compartir el enlace con
     otro usuario de la app.
   - **Contenido del QR**: enlace `pixeltape://source?...` (o JSON
     compacto) con protocolo (WebDAV/SFTP), host/URL, usuario, carpeta
     inicial y nombre.
   - **Al pulsar “Generar QR”**: diálogo previo **“¿Incluir la
     password?”** — Sin clave (defecto): el receptor crea la fuente y
     la app le pide la clave allí. Con clave: aviso explícito de que
     el QR *es* la credencial y confirmación antes de mostrarlo.
   - **Generar**: librería QR ligera en `native-app` y pantalla con el
     QR a pantalla completa, sin datos personales del teléfono.
   - **Recibir**: botón “Escanear QR” en AJUSTES (cámara) + pegar
     enlace manualmente; valida esquema/host y confirma antes de
     guardar. SFTP por QR: igual, con clave pedida tras escanear si
     no venía incluida.
   - Ganancia: pasar una fuente a otro móvil sin dictar URL/usuario.
   - Riesgo: fuga accidental de clave si se incluye; mitigar con el
     aviso y el defecto sin clave.

F5. **Podcasts: directorio y buscador de feeds** — `hecha` en rama `feat/podcasts` (5ª tab PODCASTS; iTunes principal + gPodder complementario; país ES/US según idioma; refresh al abrir con ETag + botón Refresh) (amplía F1)
   - Para descubrir RSS hace falta directorio: buscador integrado con
     un índice curado (sin cuenta) + búsqueda por URL directa.
   - **Fuentes de índice a evaluar** (sin scraping de plataformas
     cerradas): **iTunes Search API** de Apple (pública, devuelve
     `feedUrl`, artista y artwork; sin clave) como buscador principal;
     **gpodder.net** (índice abierto de podcasts, admite búsqueda y
     categorías) como complementario; lista curada propia en el repo
     (JSON versionado) para “destacados” sin depender de red.
   - **Flujo**: buscar → resultados (título, autor, artwork, nº episodios
     aprox.) → “Añadir” = suscribir feed (tabla `podcast_feeds`) →
     X episodios en EXPLORAR/Podcasts como en F1 (streaming, `+` cola,
     ⬇ offline). Añadir por URL pegada sigue disponible para feeds
     fuera del índice.
   - **Decisiones pendientes**: ¿5ª tab “PODCASTS” o bloque dentro de
     EXPLORAR? ¿índice solo iTunes o también gpodder/curado? ¿idioma/
     categorías del directorio por defecto? ¿actualizar feeds al abrir
     (ETag) o con botón “Actualizar” además?
   - Esfuerzo: medio-alto (depende de las decisiones anteriores).

## Inspiración Pocket Casts (referencia usuario: Pocket Casts Android)

Revisado 28/12/2026 (docs públicas, sin cuenta). Ideas **clonables**
adaptadas a PIXEL TAPE (música propia + podcasts RSS); lo demás, no.

### Clonar / adaptar (propuestas)

P1. **Efectos de reproducción por fuente/tema** — `hecha` en rama `feat/podcasts` (por canal de podcast: velocidad 0.5x–3x, recorte de silencios suave/medio/agresivo con `SilenceSkippingAudioProcessor` de Media3 y boost PCM −12/+6 dB con procesador propio; se aplica en `PlaybackService.onMediaItemTransition` según `mediaId=podcast:<feedId>|<guid>`. En música normal se restablece a 1x/sin recorte/boost 0)
   - Velocidad 0.5x–3x (pasos 0.1x), **recortar silencios** (suave/medio/agresivo)
     y **boost de volumen**, global y por fuente/carpeta/podcast.
   - En ExoPlayer: `setPlaybackSpeed` + `AudioProcessor` (silencios requiere
     paso de audio; si complica el streaming, aplicar solo a LOCAL).
   - Útil también para audiolibros/charlas en LOCAL, no solo podcasts.

P2. **Sleep timer** — `hecha` (validada en teléfono)
   - Pausar tras X minutos, al terminar el tema/episodio o tras N temas.
   - Simple con un temporizador sobre la cola; sin tocar el servicio.

P3. **Bookmarks por posición** — `propuesta` · bajo-medio
   - Marcar instantes (“guardar este momento”) con nota opcional;
     lista en PLAY/EXPLORAR y salto directo. Tabla `bookmarks`
     (mediaId/ruta, posición ms, nota, fecha).
   - En Pocket Casts es de pago (Plus); aquí sería local y simple.

P4. **Salto ±30s/±10s y skip intro/outro por fuente** — `descartada` (31/12/2026: el usuario no vio utilidad en la variante por fuente/carpeta; los botones fijos −10s/+30s se mantienen. El skip intro/outro quedó como ajuste por canal de podcast dentro de P1)
   - Botones de salto configurable (p. ej. −10s/+30s) junto a prev/next
     y “saltar primeros/últimos X s” por carpeta, fuente o podcast.
   - Barato: seek relativo + offset al empezar cada MediaItem.

P5. **Capítulos** — `hecha` en rama `feat/podcasts` (solo podcasts)
  - Leer capítulos del feed (Podcasting 2.0 `podcast:chapters` JSON) y navegar/saltar
    entre ellos en PLAY, con mini-lista. Sin capítulos: invisible.
   - Depende de F1 (podcasts); en música propia, inútil salvo MP3 con
     capítulos embebidos (raro).

P6. **Smart Playlists / filtros guardados** — `hecha` en rama `feat/podcasts` (filtros de episodios por canal Todos/Nuevos/Sin escuchar/Descargados + auto-descarga y reciclado por canal; las playlists con reglas generales siguen como propuesta aparte)
   - Listas con reglas (no vistas, <25 min, por fuente/carpeta, favoritas)
     que se rellenan solas; “Reproducir todo” y auto-descarga opcional
     de lo primero de la lista (como los filtros de Pocket Casts).
   - Encaja con F2 (recientes) y F3 (filtros de EXPLORAR/LOCAL).
   - **Auto-descarga tipo Pocket Casts** — `hecha` en rama `feat/podcasts` (por canal: auto-descargar novedades solo Wi-Fi opcional, límite GB, guardar máx. N episodios y reciclado borrando los más antiguos; borrado automático tras escuchar y por antigüedad)
     al aparecer capítulos/episodios nuevos, descargar solo hasta un
     límite por feed/fuente — nº máximo de episodios, cuota en GB y/o
     borrar automáticamente los más antiguos (por antigüedad o por
     haberlos escuchado). Solo Wi-Fi opcional. Requiere F1 (podcasts);
     para música propia, equivalente: auto-guardar carpeta al encolarla
     con límite por carpeta. A diseñar con F1/F5.

P7. **Descubrir/directorio** — cubierto por F5 (iTunes/gpodder/curado),
   sin el buscador propietario ni cuenta de Pocket Casts.

### No clonar

- Cuenta/sync en la nube, multi-dispositivo y almacenamiento en la nube
  de Pocket Casts: PIXEL TAPE es local-first (WebDAV/SFTP propios).
- Transcripciones automáticas/VTT y clips para compartir: esfuerzo alto,
  valor bajo aquí (sí se anotan *bookmarks* locales P3).
- Temas/iconos de pago, Wear OS/watch apps, Chromecast/AirPlay:
  fuera de alcance; el look retro ya es la identidad.

## Orden sugerido (a confirmar)

1. Usabilidad 1 (acciones de cola) → 2 (mini-reproductor) → 3 (sesión).
2. F4 (QR por fuente): bajo-medio, independiente y de alto valor al compartir.
3. Podcasts F1+F5 como bloque independiente, tras decidir persistencia
   y directorio/buscador de feeds. V1 descartada.
