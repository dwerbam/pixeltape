# TODO — PIXEL TAPE

Estado a 31/12/2026, tras fusionar `feat/podcasts` en `main` (`09c3381`, v1.2.0).
Estados: `hecha` · `descartada` · `pendiente` (sin implementar).

## Hecho

### Usabilidad
1. **Acciones rápidas de cola** — `hecha`
   - Menú ⋮ (reproducir ahora / a continuación / añadir a cola / descargar),
     carpetas completas a la cola desde EXPLORAR y LOCAL (sin imágenes ni `.m3u`).
2. **Mini-reproductor global** — `hecha`
3. **Restaurar sesión** — `hecha` (cola, tema, posición, pestaña y scroll; vuelve pausada)

### Visuales
- **V2 Modo deck** (cassette ⇄ portada grande) — `hecha`
- **V3 Theming por álbum** (color dominante en bordes/acento) — `hecha`
- **V4 Ticker** para títulos largos (PLAY, mini y subtítulo tiny) — `hecha`
- **Cassette serigrafiado** a proporción real 100,4×63,8 mm, portada recortada a la silueta — `hecha`

### Rendimiento
- **U1** Carpetas cerradas en LOCAL + filas en dos líneas + prompt canción/álbum — `hecha`
- **R1** Listas perezosas (EXPLORAR/LOCAL/UP NEXT) — `hecha`
- **R2** Derivados memoizados — `hecha`
- **R3** Portada en PLAY sin releer por tema (caché por fuente|carpeta) — `hecha`

### Funcionales
- **F2 Recientes** — `hecha`
- **F3 Filtros y ordenación** (EXPLORAR/LOCAL, persistidos por pestaña) — `hecha`
- **F4 QR por fuente** (generar/escanear integrado, pegar enlace) — `hecha`
- **Sleep timer** en PLAY — `hecha`
- **Saltos −10s / +30s** fijos en PLAY — `hecha`
- **Búsqueda inversa desde PLAY** (título/chip → canal, carpeta LOCAL o EXPLORAR) — `hecha`

### Podcasts
- **F1 RSS** — `hecha`
  - Room v2 `podcast_feeds`/`podcast_episodes` (migración no destructiva), parser RSS/Atom, ETag/Last-Modified (304), streaming directo o fichero local si descargado, progreso guardado.
  - Solo los **3 más recientes** quedan como NEW al suscribir.
- **F5 Directorio** — `hecha`
  - 5ª pestaña PODCASTS; buscador en **pantalla separada** (iTunes principal + gPodder complementario), alta por URL.
  - Pantalla principal: **MY CHANNELS** (con portada) + mezclado **NEW & UNPLAYED** (descargado/online).
  - Pantalla propia por canal (cabecera, efectos, filtros, episodios) y acciones rápidas (marcar todo, borrar descargas, aplicar reciclado ya).
- **P1 Efectos por canal** — `hecha`
  - Velocidad 0,5x–3x, recorte de silencios (Media3), boost PCM −12/+6 dB, skip intro/outro. Diálogo con comboboxes; OK guarda y cierra.
  - Defectos: auto-descarga ON (solo Wi-Fi), guardar últimos **5**, límite **1 GB**, borrar escuchados a los **30 días**.
- **P5 Capítulos** (`podcast:chapters` JSON) — `hecha`
- **Auto-descarga y reciclado por canal** — `hecha` (límite GB, máx. episodios, borrado tras escuchar/por antigüedad)

### Seguridad / CI
- Secret Scanning + push protection + Dependabot (configurados) — `hecha`
- CodeQL manual java-kotlin en `main` — `hecha` (run verde en `09c3381`)
- Dependabot: PRs de BOM/acciones/Kotlin pendientes de revisión separada — `pendiente` de revisión humana, no de implementación

## Descartado (no implementar)

- **V1 Portadas en filas EXPLORAR/LOCAL** — descartada 28/12/2026 (la portada ya sale al abrir la carpeta y en PLAY).
- **P3 Bookmarks por posición** — descartada 31/12/2026 (no gusta).
- **P4 Saltos configurables por fuente/carpeta** — descartada 31/12/2026 (se mantienen −10s/+30s fijos; el skip intro/outro vive por canal en P1).
- **P6 Smart Playlists generales** — descartada 31/12/2026 (no gusta). Lo hecho de P6 se limita a filtros por canal de podcast + auto-descarga/reciclado.
- **No clonar de Pocket Casts**: cuenta/sync en la nube, transcripciones/clips, temas de pago, Wear OS, Chromecast/AirPlay.

## Pendiente

_Nada pendiente de implementar._ Sin ítems en `propuesta`.

Notas para retomar cuando se quiera:
- La rama local `feat/podcasts` ya está fusionada en `main`; se puede borrar.
- La validación en teléfono del bloque de podcasts quedó hecha durante la revisión (uso real); queda solo decidir PRs de Dependabot y futuros tags.
