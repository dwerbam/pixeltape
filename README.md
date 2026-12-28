# PIXEL TAPE

A retro-looking Android music player for your own servers. It streams and
downloads from **WebDAV** and **SFTP** sources, mirrors whole albums for
offline listening, and keeps playing in the background with the screen off.

![Play](docs/screenshots/play.png)
![Explore](docs/screenshots/explore.png)
![Local](docs/screenshots/local.png)

> Screenshots use synthetic demo data on an emulator — no real library,
> account, or device content.

## Highlights

- **Hybrid listening** — stream on the fly, or save tracks/albums to
  LOCAL and play offline. WebDAV and SFTP sources side by side.
- **Retro cassette deck** — per-album cassette identity (colors, spots,
  tape type, serial), reels turning together (less tape = faster),
  folder covers in Explore and Play (tap to enlarge). Images never
  enter the audio queue.
- **Persistent download queue** — survives restarts, resumes with
  `Range`/skip, retries with backoff, pause/resume/cancel. Deduplication:
  nothing already saved or queued is enqueued again.
- **Background playback** — foreground media service with notification
  controls, wake lock and audio focus; closing the app from Recents
  does not stop the music.
- **Made for real libraries** — `.m3u`/`.m3u8` playlists, folder covers
  (`folder.jpg`, `cover.*`, …), pull-to-refresh, fuzzy search, saved/
  queued badges, SAF destination folder (internal/SD) preserving the
  server folder structure.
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
