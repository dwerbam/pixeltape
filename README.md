# PIXEL TAPE

A retro-looking Android music player for your own servers. It streams and
downloads from **WebDAV** and **SFTP** sources, mirrors whole albums for
offline listening, and keeps playing in the background with the screen off.

<p align="center">
  <img src="docs/screenshots/play-560.png" alt="Play — cassette with the album cover silkscreened on it" width="280">
  <img src="docs/screenshots/explore-560.png" alt="Explore — browse WebDAV/SFTP folders, saved badges" width="280">
  <img src="docs/screenshots/local-560.png" alt="Local — downloaded albums and podcast episodes, grouped by folder" width="280">
</p>

<p align="center">
  <img src="docs/screenshots/podcasts-560.png" alt="Podcasts — channel cover, NEW badges, downloaded/streamed episodes" width="280">
</p>

> Screenshots use synthetic demo data on an emulator — no real library,
> account, or device content.

## Highlights

- **Hybrid listening** — stream on the fly, or save tracks/albums to
  LOCAL and play offline. WebDAV and SFTP sources side by side.
- **Retro cassette deck** — per-album cassette identity (colors, spots,
  tape type, serial), reels turning together (less tape = faster), and
  the album cover **silkscreened onto the cassette shell**
  (`folder.jpg`/`cover.*` from the track's folder). Tap COVER for the
  full artwork. Images never enter the audio queue.
- **Persistent download queue** — survives restarts, resumes with
  `Range`/skip, retries with backoff, pause/resume/cancel. Deduplication:
  nothing already saved or queued is enqueued again.
- **Background playback** — foreground media service with notification
  controls, wake lock and audio focus; closing the app from Recents
  does not stop the music. Playback errors are shown in Play.
- **Made for real libraries** — `.m3u`/`.m3u8` playlists, folder covers,
  pull-to-refresh, fuzzy search, saved/queued badges, SAF destination
  folder (internal/SD) preserving the server folder structure.
- **Podcasts** — RSS/Atom feeds with ETag refresh, directory search
  (iTunes + gPodder), add-by-URL, per-channel screens, `NEW & UNPLAYED`
  mixed home, chapters, and per-channel effects: playback speed,
  silence trimming, volume boost, skip intro/outro. Auto-download
  (Wi-Fi only, last 5 episodes, 1 GB cap by default) and automatic
  recycling of played episodes (after 30 days by default). Downloaded
  episodes play from disk, even when the CDN refuses streaming.
- **Reverse lookup from Play** — tap the title, subtitle, or the yellow
  podcast chip to jump straight to where what you're hearing came from:
  the podcast channel, its LOCAL folder, or its EXPLORE folder.
- **Private by design** — passwords only in Android Keystore-backed
  encrypted storage; certificate pinning per host only after you accept
  the dialog. Six UI languages: EN/ES/IT/FR/DE/PT. See [`specs.md`](specs.md).

## Build

Requires JDK 21 or 23 and the Android SDK (compileSdk 35).

```bash
cd native-app
./gradlew assembleDebug
# APK: native-app/app/build/outputs/apk/debug/app-debug.apk
```

Releases are built automatically by GitHub Actions on tags (`vX.Y.Z`)
and published as GitHub Releases with the APK attached.

## Stack

Kotlin + Jetpack Compose + Media3/ExoPlayer, OkHttp (WebDAV), JSch
(SFTP), Room, SAF. Package: `com.dwerbam.pixeltape`.
