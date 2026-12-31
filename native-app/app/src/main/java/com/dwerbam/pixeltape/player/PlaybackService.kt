package com.dwerbam.pixeltape.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dwerbam.pixeltape.MainActivity
import com.dwerbam.pixeltape.data.ConfigStore
import com.dwerbam.pixeltape.data.RemoteEntry
import com.dwerbam.pixeltape.data.Source
import com.dwerbam.pixeltape.podcast.PodcastEffects
import com.dwerbam.pixeltape.net.WebDavClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class PlaybackState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val queueSize: Int = 0,
    val currentIndex: Int = -1,
    val title: String = "— NO CASSETTE —",
    val subtitle: String = "",
    val audioLevel: Float = 0f,
    val visualizerReal: Boolean = false,
    val accentArgb: Int = 0,
    val hasCover: Boolean = false,
    val playbackError: String = "",
    // Efectos por canal de podcast (P1); valores por defecto = sin tocar música.
    val podcastSpeed: Float = 1f,
    val podcastTrim: String = "off",
    val podcastBoostDb: Float = 0f,
    val podcastFeedTitle: String = ""
)

object PlayerState {
    val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()
    fun publish(p: Player, title: String = _state.value.title, subtitle: String = _state.value.subtitle) {
        val prev = _state.value
        val trackChanged = title != prev.title || subtitle != prev.subtitle
        val err = if (trackChanged) "" else prev.playbackError
        val next = PlaybackState(
            isPlaying = p.isPlaying,
            positionMs = if (p.duration > 0) p.currentPosition else 0L,
            durationMs = if (p.duration > 0) p.duration else 0L,
            queueSize = p.mediaItemCount,
            currentIndex = p.currentMediaItemIndex,
            title = title,
            subtitle = subtitle,
            audioLevel = prev.audioLevel,
            visualizerReal = prev.visualizerReal,
            // Al cambiar de tema, la portada/acento anteriores ya no valen (PLAY los recarga).
            accentArgb = if (trackChanged) 0 else prev.accentArgb,
            hasCover = if (trackChanged) false else prev.hasCover,
            podcastSpeed = prev.podcastSpeed,
            podcastTrim = prev.podcastTrim,
            podcastBoostDb = prev.podcastBoostDb,
            podcastFeedTitle = prev.podcastFeedTitle,
            playbackError = err
        )
        if (next != prev) _state.value = next
    }
    /** Invalida portada/acento sin tocar título/subtítulo (transiciones del servicio). */
    fun invalidateCover() {
        val prev = _state.value
        if (prev.accentArgb == 0 && !prev.hasCover) return
        _state.value = prev.copy(accentArgb = 0, hasCover = false)
    }
    fun publishAccent(argb: Int) {
        if (argb == 0 || _state.value.accentArgb == argb) return
        _state.value = _state.value.copy(accentArgb = argb)
    }
    fun publishHasCover(has: Boolean) {
        if (_state.value.hasCover == has) return
        _state.value = _state.value.copy(hasCover = has)
    }
    fun publishPlaybackError(message: String) {
        _state.value = _state.value.copy(playbackError = message)
    }
    fun clearPlaybackError() {
        if (_state.value.playbackError.isBlank()) return
        _state.value = _state.value.copy(playbackError = "")
    }
    /** Efectos del canal actual (P1): velocidad/silencios/boost visibles en PLAY. */
    fun publishPodcastEffects(effects: PodcastEffects?, feedTitle: String?) {
        _state.value = _state.value.copy(
            podcastSpeed = effects?.speed ?: 1f,
            podcastTrim = effects?.trimSilence ?: "off",
            podcastBoostDb = effects?.volumeBoostDb ?: 0f,
            podcastFeedTitle = feedTitle ?: ""
        )
    }
    fun publishLevel(level: Float, real: Boolean = true) {
        val next = _state.value.copy(
            audioLevel = level.coerceIn(0f, 1f),
            visualizerReal = real
        )
        if (next != _state.value) _state.value = next
    }
    fun publishVisualizerUnavailable() {
        val next = _state.value.copy(audioLevel = 0f, visualizerReal = false)
        if (next != _state.value) _state.value = next
    }
}

/** Foreground mediaPlayback: sigue sonando con pantalla apagada y al cerrar la app. */
@OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private lateinit var config: ConfigStore
    private var webdav: WebDavClient? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var visualizer: android.media.audiofx.Visualizer? = null
    private var visualizerJob: Job? = null
    private var podcastBoostProcessor: VolumeBoostAudioProcessor? = null
    private var podcastSilenceProcessor: SilenceSkippingAudioProcessor? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore.get(this)
        webdav = WebDavClient(
            pinsProvider = { config.certPins },
            pinConsumer = { h, s -> config.certPins = config.certPins + (h to s) }
        )
        ensureChannel()
        // Authorization Basic por fuente vía ?src=<id> (userinfo en URL da 401).
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("PIXEL TAPE/1.0 native")
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(emptyMap())
        val switchingFactory = object : DataSource.Factory {
            override fun createDataSource(): DataSource {
                val http = httpFactory.createDataSource()
                return object : DataSource by http {
                    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                        val url = dataSpec.uri.toString()
                        val srcId = runCatching {
                            Uri.parse(url).getQueryParameter("src")
                        }.getOrNull()
                        val src = srcId?.let { config.sourceById(it) } ?: config.activeSource()
                        val spec = if (src != null && src.protocol == com.dwerbam.pixeltape.data.Protocol.WEBDAV) {
                            val clean = cleanStreamUrl(dataSpec.uri)
                            val auth = basicAuth(src)
                            dataSpec.buildUpon()
                                .setUri(clean)
                                .setHttpRequestHeaders(mapOf("Authorization" to auth))
                                .build()
                        } else dataSpec
                        return http.open(spec)
                    }
                }
            }
        }
        val dataSourceFactory = DefaultDataSource.Factory(this@PlaybackService, switchingFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(this@PlaybackService).setDataSourceFactory(dataSourceFactory)
        // Cadena de audio: boost por canal (P1) va antes del procesador de silencios de Media3.
        // AudioTrack puede usar params de plataforma según dispositivo; el processor sigue aplicando en la mayoría.
        val boostProcessor = VolumeBoostAudioProcessor()
        val silenceProcessor = SilenceSkippingAudioProcessor()
        val audioSink = DefaultAudioSink.Builder(this@PlaybackService)
            .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(boostProcessor, silenceProcessor))
            .build()
        podcastBoostProcessor = boostProcessor
        podcastSilenceProcessor = silenceProcessor
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this@PlaybackService) {
            override fun buildAudioSink(
                context: Context,
                pcmEncodingBoolean: Boolean,
                floatOutputBoolean: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink = audioSink
        }
        val p = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true // handleAudioFocus = true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player = p
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) PlayerState.clearPlaybackError()
                PlayerState.publish(p)
                updateWakeLock(isPlaying)
                updateNotification()
                if (isPlaying) { startTicker(); startVisualizer() } else { stopTicker(); stopVisualizer() }
            }
            override fun onPlaybackStateChanged(state: Int) {
                PlayerState.publish(p)
                updateNotification()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // La portada/acento viejos ya no valen; y título/subtítulo se releen del item
                // ACTUAL (publish sin args reutilizaría los del tema anterior y pisaría a PLAY).
                PlayerState.invalidateCover()
                applyPodcastEffectsForItem(p.currentMediaItem)
                val md = p.currentMediaItem?.mediaMetadata
                val t = md?.title?.toString().takeUnless { it.isNullOrBlank() }
                val s = md?.subtitle?.toString().takeUnless { it.isNullOrBlank() }
                if (t != null || s != null) {
                    PlayerState.publish(p, t ?: PlayerState._state.value.title, s ?: PlayerState._state.value.subtitle)
                } else {
                    PlayerState.publish(p)
                }
                updateNotification()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) PlayerState.clearPlaybackError()
                PlayerState.publish(p)
                updateNotification()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Antes el error quedaba solo en logcat (404/HLS/etc.) y PLAY parecía mudo sin causa.
                val msg = error.message ?: error.errorCodeName
                val cause = generateSequence(error.cause) { it.cause }.firstOrNull { it.message != null }?.message
                PlayerState.publishPlaybackError(listOfNotNull(msg, cause).distinct().joinToString(": ").take(160))
                PlayerState.publish(p)
                updateNotification()
            }
        })
        mediaSession = MediaSession.Builder(this, p).build()
        PlayerState.publish(p)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> player?.let { if (it.isPlaying) it.pause() else it.play() }
            ACTION_NEXT -> player?.seekToNextMediaItem()
            ACTION_PREV -> player?.seekToPreviousMediaItem()
            ACTION_STOP -> {
                player?.pause(); player?.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                val nm = getSystemService(NotificationManager::class.java)
                nm.cancel(NOTIF_ID)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p != null && (p.isPlaying || p.playWhenReady)) {
            return
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        ticker?.cancel()
        stopVisualizer()
        releaseWakeLock()
        mediaSession?.run { player.release(); release() }
        mediaSession = null
        player = null
        scope.cancel()
        super.onDestroy()
    }

    /** Aplica velocidad/silencios/boost del canal si el item es un episodio de podcast. */
    private fun applyPodcastEffectsForItem(item: MediaItem?) {
        val p = player ?: return
        val mediaId = item?.mediaId.orEmpty()
        if (!mediaId.startsWith("podcast:")) {
            // Música normal: restablecer.
            runCatching { p.playbackParameters = androidx.media3.common.PlaybackParameters(1f) }
            runCatching { p.setSkipSilenceEnabled(false) }
            podcastBoostProcessor?.gainDb = 0f
            PlayerState.publishPodcastEffects(null, null)
            return
        }
        scope.launch {
            val feedId = mediaId.removePrefix("podcast:")
            // mediaId: podcast:<feedId>|<guid>
            val parts = feedId.split("|", limit = 2)
            val realFeedId = parts.getOrNull(0).orEmpty()
            val feed = runCatching { config.dao.getPodcastFeed(realFeedId) }.getOrNull()
            val effects = if (feed != null) PodcastEffects.fromJson(feed.effectsJson) else PodcastEffects()
            runCatching { p.setPlaybackSpeed(effects.speed.coerceIn(0.5f, 3f)) }
            runCatching { p.setSkipSilenceEnabled(effects.trimSilence != "off") }
            podcastBoostProcessor?.gainDb = effects.volumeBoostDb
            PlayerState.publishPodcastEffects(effects, feed?.title)
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                player?.let { PlayerState.publish(it) }
                delay(500)
            }
        }
    }
    private fun stopTicker() { ticker?.cancel(); ticker = null }

    /** Publica nivel RMS real 0..1; si Visualizer falla, la UI anima. */
    private fun startVisualizer() {
        if (visualizerJob?.isActive == true) return
        val p = player ?: return
        visualizerJob = scope.launch(Dispatchers.IO) {
            try {
                // Al primer play la sesión puede ser 0 (salida global).
                val sessionId = runCatching { p.audioSessionId }.getOrDefault(0)
                val viz = android.media.audiofx.Visualizer(sessionId).apply {
                    captureSize = android.media.audiofx.Visualizer.getCaptureSizeRange()[1]
                    enabled = true
                }
                visualizer = viz
                val wave = ByteArray(viz.captureSize)
                while (isActive) {
                    if (viz.enabled) {
                        val n = try { viz.getWaveForm(wave); wave.size } catch (_: Exception) { 0 }
                        if (n > 0) {
                            var sum = 0.0
                            for (b in wave) {
                                val v = b.toInt() and 0xFF
                                val d = v - 128
                                sum += (d * d).toDouble()
                            }
                            val rms = kotlin.math.sqrt(sum / n) / 128.0
                            val level = (rms * 3.0).toFloat().coerceIn(0f, 1f)
                            PlayerState.publishLevel(level)
                            try {
                                val fft = ByteArray(viz.captureSize / 2)
                                viz.getFft(fft)
                                var energy = 0.0
                                for (b in fft) { val v = b.toInt() and 0xFF; energy += (v * v).toDouble() }
                                val fe = kotlin.math.sqrt(energy / maxOf(1, fft.size)) / 128.0
                                PlayerState.publishLevel((level + fe.toFloat()).coerceIn(0f, 1f))
                            } catch (_: Exception) {}
                        }
                    }
                    delay(80)
                }
            } catch (e: Exception) {
                PlayerState.publishVisualizerUnavailable()
                try { visualizer?.release() } catch (_: Exception) {}
                visualizer = null
            }
        }
    }
    private fun stopVisualizer() {
        visualizerJob?.cancel(); visualizerJob = null
        try { visualizer?.enabled = false } catch (_: Exception) {}
        try { visualizer?.release() } catch (_: Exception) {}
        visualizer = null
        PlayerState.publishLevel(0f, real = false)
    }

    private fun updateWakeLock(playing: Boolean) {
        try {
            val pm = getSystemService(PowerManager::class.java)
            if (playing) {
                if (wakeLock?.isHeld != true) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PixelTape:Playback").apply {
                        setReferenceCounted(false)
                        acquire(12 * 60 * 60 * 1000L) // tope de seguridad 12 h
                    }
                }
            } else {
                releaseWakeLock()
            }
        } catch (_: Exception) {}
    }
    private fun releaseWakeLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Música en segundo plano"
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    private fun serviceIntent(action: String): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cassetteBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(512, 320, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val cyan = Paint().apply { color = AColor.rgb(0, 229, 255); style = Paint.Style.STROKE; strokeWidth = 6f }
        val dark = Paint().apply { color = AColor.rgb(13, 7, 31) }
        val yellow = Paint().apply { color = AColor.rgb(255, 230, 0) }
        val white = Paint().apply { color = AColor.rgb(232, 230, 255) }
        val brown = Paint().apply { color = AColor.rgb(36, 26, 18) }
        c.drawColor(AColor.rgb(23, 10, 51))
        c.drawRect(16f, 48f, 496f, 272f, cyan)
        c.drawRect(64f, 110f, 448f, 210f, dark)
        c.drawCircle(170f, 160f, 62f, brown)
        c.drawCircle(342f, 160f, 30f, brown)
        val ring = Paint().apply { color = AColor.rgb(232, 230, 255); style = Paint.Style.STROKE; strokeWidth = 10f }
        c.drawCircle(170f, 160f, 34f, ring)
        c.drawCircle(342f, 160f, 34f, ring)
        c.drawRect(140f, 238f, 372f, 262f, yellow)
        return bmp
    }

    private fun updateNotification() {
        val p = player ?: return
        val st = PlayerState._state.value
        val hasMedia = p.mediaItemCount > 0 && (st.title != "— NO CASSETTE —" || p.playWhenReady)
        if (!hasMedia && !p.isPlaying && !p.playWhenReady) {
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
            return
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setLargeIcon(cassetteBitmap())
            .setContentTitle(st.title)
            .setContentText(st.subtitle.ifBlank { "PIXEL TAPE" })
            .setContentIntent(openIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(p.isPlaying || p.playWhenReady)
            .addAction(android.R.drawable.ic_media_previous, "Anterior", serviceIntent(ACTION_PREV))
            .addAction(
                if (p.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (p.isPlaying) "Pausar" else "Reproducir",
                serviceIntent(ACTION_PLAY_PAUSE)
            )
            .addAction(android.R.drawable.ic_media_next, "Siguiente", serviceIntent(ACTION_NEXT))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Parar", serviceIntent(ACTION_STOP))
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (_: Exception) {
            runCatching { startForeground(NOTIF_ID, notif) }
        }
    }

    companion object {
        const val CHANNEL_ID = "pixeltape_playback"
        const val NOTIF_ID = 1001
        const val ACTION_PLAY_PAUSE = "com.dwerbam.pixeltape.PLAY_PAUSE"
        const val ACTION_NEXT = "com.dwerbam.pixeltape.NEXT"
        const val ACTION_PREV = "com.dwerbam.pixeltape.PREV"
        const val ACTION_STOP = "com.dwerbam.pixeltape.STOP"

        fun streamUrlFor(entry: RemoteEntry, src: Source, webdav: WebDavClient): String {
            val full = entry.fullPath.ifBlank { entry.remotePath }
            return when (src.protocol) {
                com.dwerbam.pixeltape.data.Protocol.SFTP ->
                    "pixeltape-sftp://" + Uri.encode(full) + "?src=" + Uri.encode(src.id)
                else -> {
                    val base = webdav.urlFor(src, full)
                    base + (if (base.contains('?')) "&" else "?") + "src=" + Uri.encode(src.id)
                }
            }
        }

        fun basicAuth(src: Source): String {
            val raw = "${src.user}:${src.pass}"
            return "Basic " + android.util.Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        }

        fun cleanStreamUrl(uri: Uri): Uri {
            val raw = uri.toString()
            val q = raw.indexOf('?')
            if (q < 0) return uri
            val base = raw.substring(0, q)
            val kept = raw.substring(q + 1).split("&").filter { it.isNotEmpty() && !it.startsWith("src=") }
            val rebuilt = if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
            return Uri.parse(rebuilt)
        }

        fun mediaItemFor(entry: RemoteEntry, src: Source, webdav: WebDavClient, localFile: File? = null): MediaItem {
            val uri = localFile?.let { Uri.fromFile(it).toString() } ?: streamUrlFor(entry, src, webdav)
            return MediaItem.Builder()
                .setUri(uri)
                .setMediaId(entry.sourceId + "|" + entry.remotePath)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(entry.name)
                        .setSubtitle(entry.remotePath)
                        .setArtist(entry.sourceName.ifBlank { src.label() })
                        .build()
                )
                .build()
        }

        /** Item directo de episodio de podcast (URL pública o fichero local). */
        fun mediaItemForPodcast(
            feedId: String,
            guid: String,
            title: String,
            subtitle: String,
            artist: String,
            localUri: String?
        ): MediaItem {
            val uri = localUri ?: ""
            return MediaItem.Builder()
                .setUri(uri.ifBlank { "about:blank" })
                .setMediaId("podcast:$feedId|$guid")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setSubtitle(subtitle)
                        .setArtist(artist)
                        .build()
                )
                .build()
        }
    }
}

class PlayerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    suspend fun connect(): androidx.media3.session.MediaController {
        val token = androidx.media3.session.SessionToken(context, android.content.ComponentName(context, PlaybackService::class.java))
        val future = androidx.media3.session.MediaController.Builder(context, token).buildAsync()
        return withContext(Dispatchers.IO) { com.google.common.util.concurrent.Futures.getDone(future) }
    }

    fun playItems(controller: androidx.media3.session.MediaController, items: List<MediaItem>, startIndex: Int = 0) {
        controller.setMediaItems(items, startIndex, 0L)
        controller.prepare()
        controller.play()
    }

    fun close() { scope.cancel() }
}
