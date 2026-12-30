# TODO — PIXEL TAPE

 backlog de mejoras, **sin implementar** hasta revisarlas. Estado:
 `propuesta` → `aprobada` → `hecha`.

## Usabilidad (aprobadas el 28/12/2026)

1. **Acciones rápidas de cola** — `aprobada`
   - Menú al mantener pulsado un tema: Reproducir ahora / Reproducir a
     continuación / Añadir a la cola / Descargar.
   - Acción “Reproducir a continuación” (además del actual “+ al final”).
   - Añadir carpetas completas a la cola desde EXPLORAR y LOCAL
     (ignorar imágenes y listas `.m3u`).
   - Esfuerzo: medio-bajo.

2. **Mini-reproductor global** — `aprobada`
   - Barra compacta sobre la navegación inferior en EXPLORAR/LOCAL/AJUSTES:
     portada/título, pausar/reanudar, siguiente, toque → PLAY.
   - Coordinar con la barra flotante de descargas existente.
   - Esfuerzo: medio-bajo.

3. **Restaurar la sesión** — `aprobada`
   - Persistir cola “Up next”, tema/índice actuales, posición dentro
     del tema, pestaña activa y scroll por pestaña.
   - Al volver: reproducción **pausada**, nunca automática.
   - Esfuerzo: medio.
   - Priorizar lo último: solo si perder la cola al cerrar molesta.

## Visuales (propuestas — revisar)

V1. **Portadas en filas de EXPLORAR/LOCAL** — `propuesta`
   - Miniatura cuadrada a la izquierda de cada carpeta/álbum cuando
     haya `folder.jpg`/`cover.*` (sin descargar carpetas enteras solo
     para la miniatura: perezoso con caché en disco).
   - En LOCAL, las pistas podrían mostrar la miniatura del álbum en
     vez del icono de disco genérico.
   - Ganancia: se reconoce el álbum sin abrirlo. Riesgo: rendimiento
     y datos si se precarga todo; mitigar con caché + carga visible.

V2. **Modo “deck” en PLAY: cassette o portada a pantalla casi completa** — `propuesta`
   - Alternar con un toque entre cassette y portada grande centrada,
     respetando el scroll guardado y sin tapar los controles.
   - Ganancia: ver la carátula en grande sin abrir el visor.
     Alternativa más simple: portada a mayor tamaño que el actual.

V3. **Theming / color del álbum en toda la pantalla** — `propuesta`
   - Extraer 1–2 colores de la portada (o de la identidad por álbum ya
     existente) y aplicarlos a bordes/acento de PLAY y del mini-reproductor.
   - Ganancia: cada álbum “suena” a un color. Riesgo: contraste y
     legibilidad; limitar a bordes y acentos, nunca al fondo de texto.

## Funcionales (propuestas — revisar)

F1. **Podcasts (RSS)** — `propuesta` · esfuerzo: medio-alto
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

F2. **Historial / “Recientes”** — `propuesta` · esfuerzo: bajo-medio
   - Últimos temas reproducidos (locales y remotos) con hora, en PLAY
     bajo la cola o en una sección de EXPLORAR; tocar reproduce.
   - Ganancia: volver a lo último sin recordar carpeta.

F3. **Filtros y ordenación en EXPLORAR/LOCAL** — `propuesta` · esfuerzo: bajo
   - Ordenar por nombre/fecha/tamaño y filtrar por tipo
     (audio/lista/carpeta/imagen), persistido por pestaña.
   - Ganancia: bibliotecas grandes sin abrir cada carpeta a mano.

## Orden sugerido (a confirmar)

1. Usabilidad 1 (acciones de cola) → 2 (mini-reproductor) → 3 (sesión).
2. Visual V1 (miniaturas) si se acepta el coste de caché.
3. Podcasts (F1) como bloque independiente, tras decidir persistencia.
