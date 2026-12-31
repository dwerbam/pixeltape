package com.dwerbam.pixeltape.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.dwerbam.pixeltape.MainActivity
import com.dwerbam.pixeltape.data.*
import com.dwerbam.pixeltape.download.DownloadManager
import com.dwerbam.pixeltape.net.WebDavClient
import com.dwerbam.pixeltape.player.PlaybackService
import com.dwerbam.pixeltape.player.PlayerState
import com.dwerbam.pixeltape.podcast.PodcastDirectory
import com.dwerbam.pixeltape.podcast.PodcastEffects
import com.dwerbam.pixeltape.podcast.PodcastHttpClient
import com.dwerbam.pixeltape.podcast.PodcastSearchResult
import kotlinx.coroutines.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.io.File
import java.util.UUID

enum class Tab { PLAY, EXPLORE, LOCAL, PODCASTS, SETTINGS }

class AppViewModel(context: Context) : androidx.lifecycle.ViewModel() {
    val config = ConfigStore.get(context)
    val webdav = WebDavClient(
        pinsProvider = { config.certPins },
        pinConsumer = { h, s -> config.certPins = config.certPins + (h to s) }
    )
    val downloads = DownloadManager(context, config, webdav)
    private val appCtx = context.applicationContext

    var tab by mutableStateOf(Tab.PLAY)
    var entries by mutableStateOf<List<RemoteEntry>>(emptyList())
    var browsingPath by mutableStateOf("/")
    var statusMsg by mutableStateOf("")
    var isLoading by mutableStateOf(false)
    var certChallenge by mutableStateOf<com.dwerbam.pixeltape.net.CertChallengeException?>(null)
    var certRetry: (suspend () -> Unit)? = null
    var tracks by mutableStateOf<List<LocalTrackEntity>>(emptyList())
    var jobs by mutableStateOf<List<DlJobEntity>>(emptyList())
    var items by mutableStateOf<List<DlItemEntity>>(emptyList())
    var localPath by mutableStateOf("/")
    var localOpenFolders by mutableStateOf<Set<String>>(emptySet())
    var playScopePrompt by mutableStateOf<PlayScopeRequest?>(null)
    var localFilter by mutableStateOf("")
    var exploreSearchOpen by mutableStateOf(false)
    var localSearchOpen by mutableStateOf(false)
    var filter by mutableStateOf("")
    var lang by mutableStateOf(AppLang.EN)
    val strings: Strings get() = Strings(lang)
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(0) // 0 off, 1 all, 2 one
    var queueEntries by mutableStateOf<List<RemoteEntry>>(emptyList())
    var queueIndex by mutableStateOf(-1)
    var localQueueEntries by mutableStateOf<List<RemoteEntry>>(emptyList())
    var localIndex by mutableStateOf(-1)
    var playbackSource by mutableStateOf("remote")
    var upNextEntries by mutableStateOf<List<RemoteEntry>>(emptyList())
    var recentEntries by mutableStateOf<List<RemoteEntry>>(emptyList())
    var deckCoverMode by mutableStateOf(false)
    // F3: orden/filtro por pestaña (persistidos en folderPrefs).
    var exploreSort by mutableStateOf(ListSort.NAME)
    var exploreSortDesc by mutableStateOf(false)
    var exploreType by mutableStateOf("ALL") // ALL | AUDIO | FOLDERS | IMAGES | LISTS
    var localSort by mutableStateOf(ListSort.NAME)
    var localSortDesc by mutableStateOf(false)
    var localType by mutableStateOf("ALL")
    var sleepEndsAtMs by mutableStateOf(0L)
    var sleepRemainingSec by mutableStateOf(0L)
    var sleepMode by mutableStateOf("") // "" | "track" | "queue" | minutos
    private var sleepJob: kotlinx.coroutines.Job? = null
    private var lastSleepTrackKey: String = ""
    val playListState = androidx.compose.foundation.lazy.LazyListState()
    val localListState = androidx.compose.foundation.lazy.LazyListState()
    val settingsScrollState = androidx.compose.foundation.ScrollState(0)
    val exploreListState = androidx.compose.foundation.lazy.LazyListState()
    val exploreHeaderScrollState = androidx.compose.foundation.ScrollState(0)
    val podcastsListState = androidx.compose.foundation.lazy.LazyListState()

    // Podcasts (F1/F5/P1/P5/P6)
    var podcastFeeds by mutableStateOf<List<PodcastFeedEntity>>(emptyList())
    var podcastEpisodesByFeed by mutableStateOf<Map<String, List<PodcastEpisodeEntity>>>(emptyMap())
    var podcastSelectedFeedId by mutableStateOf("")
    var podcastSearchOpen by mutableStateOf(false)
    var podcastSearchQuery by mutableStateOf("")
    var podcastSearchResults by mutableStateOf<List<PodcastSearchResult>>(emptyList())
    var podcastSearchLoading by mutableStateOf(false)
    var podcastRefreshing by mutableStateOf(false)
    var podcastFeedUrlInput by mutableStateOf("")
    var podcastShowAddFeed by mutableStateOf(false)
    var podcastEffectsFeed by mutableStateOf<PodcastFeedEntity?>(null)
    var podcastChapters by mutableStateOf<List<PodcastChapter>>(emptyList())
    var podcastChaptersKey by mutableStateOf("")
    var podcastEpisodesFilter by mutableStateOf("ALL") // ALL | NEW | UNPLAYED | DOWNLOADED
    // Caché de portadas de podcast a nivel de pantalla de app (no se pierde al cambiar de tab).
    var podcastCoverCache by mutableStateOf<Map<String, androidx.compose.ui.graphics.ImageBitmap?>>(emptyMap())
    private val podcastHttp = PodcastHttpClient()
    @Volatile private var lastPodcastProgressKey: String = ""
    @Volatile private var lastPodcastProgressAt: Long = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var restoringSessionMarker = 0L
    private var sessionSaveJob: kotlinx.coroutines.Job? = null
    private val safUriCache = java.util.concurrent.ConcurrentHashMap<String, Uri?>()
    private val coverListCache = java.util.concurrent.ConcurrentHashMap<String, List<RemoteEntry>>()
    var controller by mutableStateOf<androidx.media3.session.MediaController?>(null)

    init {
        scope.launch {
            config.load()
            lang = AppLang.fromCode(config.languageCode)
            config.dao.observeTracks().collect { tracks = it }
        }
        scope.launch {
            config.dao.observePodcastFeeds().collect { feeds ->
                podcastFeeds = feeds
                if (podcastSelectedFeedId.isBlank() && feeds.isNotEmpty()) podcastSelectedFeedId = feeds.first().id
                // Carga episodios de todos los feeds (listas pequeñas por feed).
                val map = mutableMapOf<String, List<PodcastEpisodeEntity>>()
                for (f in feeds) map[f.id] = config.dao.getPodcastEpisodesOf(f.id)
                podcastEpisodesByFeed = map
            }
        }
        runCatching {
            val ep = config.listPrefs("exploreListPrefs").split("|")
            if (ep.size >= 3) {
                exploreSort = runCatching { ListSort.valueOf(ep[0]) }.getOrDefault(ListSort.NAME)
                exploreSortDesc = ep[1] == "1"
                exploreType = ep[2].ifBlank { "ALL" }
            }
            val lp = config.listPrefs("localListPrefs").split("|")
            if (lp.size >= 3) {
                localSort = runCatching { ListSort.valueOf(lp[0]) }.getOrDefault(ListSort.NAME)
                localSortDesc = lp[1] == "1"
                localType = lp[2].ifBlank { "ALL" }
            }
        }
        scope.launch {
            config.dao.observeJobs().collect { jobs = it }
        }
        scope.launch {
            config.dao.observeItems().collect { items = it }
        }
        scope.launch {
            downloads.resumeInterruptedOnBoot()
        }
        scope.launch { connectController() }
        ioScope.launch {
            if (config.configuredSources().isNotEmpty()) navigate(config.currentPath.value)
        }
        scope.launch {
            while (true) {
                delay(5000)
                if (upNextEntries.isNotEmpty()) saveSession()
                savePodcastProgress()
            }
        }
        scope.launch {
            snapshotFlow {
                listOf<Any?>(tab, upNextEntries.size, queueIndex, shuffle, repeat,
                    playListState.firstVisibleItemIndex, playListState.firstVisibleItemScrollOffset,
                    localListState.firstVisibleItemIndex, localListState.firstVisibleItemScrollOffset,
                    settingsScrollState.value,
                    exploreListState.firstVisibleItemIndex, exploreListState.firstVisibleItemScrollOffset,
                    exploreHeaderScrollState.value)
            }.collect { scheduleSessionSave() }
        }
    }

    fun scheduleSessionSavePublic() = scheduleSessionSave()

    // ---- Podcasts: suscripción / refresh / reproducción / efectos / capítulos ----

    fun podcastFeedIdForUrl(url: String): String? {
        val clean = url.trim()
        if (clean.isBlank()) return null
        // Reutiliza feed si ya existe esa URL.
        return podcastFeeds.firstOrNull { it.feedUrl.equals(clean, true) }?.id
    }

    suspend fun reloadPodcastEpisodes() {
        val map = mutableMapOf<String, List<PodcastEpisodeEntity>>()
        for (f in podcastFeeds) map[f.id] = config.dao.getPodcastEpisodesOf(f.id)
        podcastEpisodesByFeed = map
    }

    suspend fun subscribePodcastByUrl(feedUrlRaw: String): String? {
        val feedUrl = feedUrlRaw.trim()
        if (!feedUrl.startsWith("http://") && !feedUrl.startsWith("https://")) {
            setStatus(strings.s_podcastFeedError); return null
        }
        podcastFeedUrlInput = ""
        podcastShowAddFeed = false
        val existingId = podcastFeedIdForUrl(feedUrl)
        val feedId = existingId ?: ("podcast:" + UUID.randomUUID().toString().take(8))
        return try {
            val existing = if (existingId != null) config.dao.getPodcastFeed(feedId) else null
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                podcastHttp.fetchFeed(feedUrl, existing?.etag.orEmpty(), existing?.lastModified.orEmpty())
            } ?: run {
                // 304: sin cambios
                setStatus(strings.s_podcastSubscribed)
                podcastSelectedFeedId = feedId
                return feedId
            }
            val now = System.currentTimeMillis()
            val feed = (existing ?: PodcastFeedEntity(id = feedId, createdAt = now)).copy(
                title = result.meta.title.ifBlank { existing?.title.orEmpty() }.ifBlank { feedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Podcast" } },
                author = result.meta.author.ifBlank { existing?.author.orEmpty() },
                description = result.meta.description.ifBlank { existing?.description.orEmpty() },
                feedUrl = feedUrl,
                artworkUrl = result.meta.artworkUrl.ifBlank { existing?.artworkUrl.orEmpty() },
                language = result.meta.language.ifBlank { existing?.language.orEmpty() },
                etag = result.etag,
                lastModified = result.lastModified,
                lastCheckedAt = now
            )
            config.dao.upsertPodcastFeed(feed)
            // Episodios: inserta nuevos, actualiza existentes.
            // Al suscribir: solo los 3 más recientes quedan como NEW (resto visto).
            val existingEps = config.dao.getPodcastEpisodesOf(feedId).associateBy { it.guid }
            val sortedDrafts = result.episodes.sortedByDescending { it.pubDateMs }
            val newGuids = if (existingId == null) {
                sortedDrafts.take(3).mapNotNull { d -> d.guid.ifBlank { d.enclosureUrl }.ifBlank { null } }.toSet()
            } else null
            for (draft in result.episodes) {
                val guid = draft.guid.ifBlank { draft.enclosureUrl }
                if (guid.isBlank()) continue
                val key = feedId + "|" + guid
                val prev = existingEps[guid]
                val ep = PodcastEpisodeEntity(
                    episodeKey = key,
                    feedId = feedId,
                    guid = guid,
                    title = draft.title.ifBlank { prev?.title.orEmpty() },
                    description = draft.description.ifBlank { prev?.description.orEmpty() },
                    enclosureUrl = draft.enclosureUrl,
                    enclosureLength = draft.enclosureLength.takeIf { it > 0 } ?: prev?.enclosureLength ?: 0L,
                    enclosureType = draft.enclosureType,
                    pubDateMs = draft.pubDateMs.takeIf { it > 0 } ?: prev?.pubDateMs ?: 0L,
                    durationSec = draft.durationSec.takeIf { it > 0 } ?: prev?.durationSec ?: 0.0,
                    artworkUrl = draft.artworkUrl.ifBlank { prev?.artworkUrl.orEmpty() }.ifBlank { feed.artworkUrl },
                    chaptersUrl = draft.chaptersUrl.ifBlank { prev?.chaptersUrl.orEmpty() },
                    link = draft.link.ifBlank { prev?.link.orEmpty() },
                    isNew = if (newGuids != null) guid in newGuids else (prev?.isNew ?: true),
                    playedAtMs = prev?.playedAtMs ?: 0L,
                    playPositionMs = prev?.playPositionMs ?: 0L,
                    downloaded = prev?.downloaded ?: false,
                    localId = prev?.localId.orEmpty(),
                    firstSeenAt = prev?.firstSeenAt ?: now
                )
                config.dao.upsertPodcastEpisode(ep)
            }
            podcastSelectedFeedId = feedId
            setStatus(strings.s_podcastAddedFeed)
            reloadPodcastEpisodes()
            // Auto-descarga de novedades si el canal lo pide (solo Wi-Fi si aplica y no hay límite excedido).
            maybeAutoDownloadNewEpisodes(feedId)
            feedId
        } catch (e: Exception) {
            android.util.Log.w("PixelTapePodcast", "subscribe falló $feedUrl", e)
            setStatus(strings.s_podcastFeedError + " " + (e.message ?: ""))
            null
        }
    }

    suspend fun refreshPodcastFeed(feedId: String) {
        val feed = config.dao.getPodcastFeed(feedId) ?: return
        try {
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                podcastHttp.fetchFeed(feed.feedUrl, feed.etag, feed.lastModified)
            } ?: return // 304
            val now = System.currentTimeMillis()
            config.dao.upsertPodcastFeed(feed.copy(
                title = result.meta.title.ifBlank { feed.title },
                author = result.meta.author.ifBlank { feed.author },
                description = result.meta.description.ifBlank { feed.description },
                artworkUrl = result.meta.artworkUrl.ifBlank { feed.artworkUrl },
                language = result.meta.language.ifBlank { feed.language },
                etag = result.etag,
                lastModified = result.lastModified,
                lastCheckedAt = now
            ))
            val existingEps = config.dao.getPodcastEpisodesOf(feedId).associateBy { it.guid }
            for (draft in result.episodes) {
                val guid = draft.guid.ifBlank { draft.enclosureUrl }
                if (guid.isBlank()) continue
                val prev = existingEps[guid]
                val ep = PodcastEpisodeEntity(
                    episodeKey = feedId + "|" + guid,
                    feedId = feedId,
                    guid = guid,
                    title = draft.title.ifBlank { prev?.title.orEmpty() },
                    description = draft.description.ifBlank { prev?.description.orEmpty() },
                    enclosureUrl = draft.enclosureUrl,
                    enclosureLength = draft.enclosureLength.takeIf { it > 0 } ?: prev?.enclosureLength ?: 0L,
                    enclosureType = draft.enclosureType,
                    pubDateMs = draft.pubDateMs.takeIf { it > 0 } ?: prev?.pubDateMs ?: 0L,
                    durationSec = draft.durationSec.takeIf { it > 0 } ?: prev?.durationSec ?: 0.0,
                    artworkUrl = draft.artworkUrl.ifBlank { prev?.artworkUrl.orEmpty() },
                    chaptersUrl = draft.chaptersUrl.ifBlank { prev?.chaptersUrl.orEmpty() },
                    link = draft.link.ifBlank { prev?.link.orEmpty() },
                    isNew = prev?.isNew ?: true,
                    playedAtMs = prev?.playedAtMs ?: 0L,
                    playPositionMs = prev?.playPositionMs ?: 0L,
                    downloaded = prev?.downloaded ?: false,
                    localId = prev?.localId.orEmpty(),
                    firstSeenAt = prev?.firstSeenAt ?: now
                )
                config.dao.upsertPodcastEpisode(ep)
            }
            reloadPodcastEpisodes()
            maybeAutoDownloadNewEpisodes(feedId)
        } catch (e: Exception) {
            android.util.Log.w("PixelTapePodcast", "refresh falló $feedId", e)
            setStatus(strings.s_podcastFeedError + " " + (e.message ?: ""))
        }
    }

    fun refreshAllPodcastFeeds() {
        if (podcastRefreshing) return
        podcastRefreshing = true
        scopeLaunch {
            try {
                for (f in podcastFeeds) refreshPodcastFeed(f.id)
            } finally { podcastRefreshing = false }
        }
    }

    fun refreshPodcastsOnOpen() {
        // Al abrir la pestaña: refresco en segundo plano solo si el feed lleva >1h sin revisar.
        // (Antes se refrescaban todos en cada entrada; con ETag además Room emitía y la UI parpadeaba.)
        val now = System.currentTimeMillis()
        val stale = podcastFeeds.filter { now - it.lastCheckedAt > 60L * 60 * 1000L }
        if (stale.isEmpty()) return
        scopeLaunch {
            stale.forEach { refreshPodcastFeed(it.id) }
        }
    }

    suspend fun maybeAutoDownloadNewEpisodes(feedId: String) {
        runCatching {
            val feed = config.dao.getPodcastFeed(feedId) ?: return
            val effects = PodcastEffects.fromJson(feed.effectsJson)
            if (!effects.autoDownload) return
            if (effects.wifiOnly && !isWifiConnected()) return
            val episodes = config.dao.getPodcastEpisodesOf(feedId).filter { it.isNew && !it.downloaded }
                .sortedByDescending { it.pubDateMs }
            // Respeta límite GB y máximo por canal al encolar.
            val downloadedNow = config.dao.getTracksOnce().filter { it.sourceId == "podcast:$feedId" }
            var totalBytes = downloadedNow.sumOf { it.size }
            val limitBytes = if (effects.downloadLimitGb > 0) (effects.downloadLimitGb * 1024 * 1024 * 1024).toLong() else Long.MAX_VALUE
            var count = downloadedNow.size
            for (ep in episodes) {
                val sz = ep.enclosureLength.takeIf { it > 0 } ?: 0L
                if (effects.keepMaxEpisodes > 0 && count >= effects.keepMaxEpisodes) break
                if (totalBytes + sz > limitBytes && sz > 0) continue
                downloads.enqueuePodcastEpisode(ep)
                count++; totalBytes += sz
            }
        }
    }

    private fun isWifiConnected(): Boolean {
        return try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) { false }
    }

    fun podcastEntryForEpisode(ep: PodcastEpisodeEntity): RemoteEntry? {
        val feed = podcastFeeds.firstOrNull { it.id == ep.feedId }
        return downloads.podcastEntryFor(ep, feed)
    }

    fun podcastLocalTrack(ep: PodcastEpisodeEntity): LocalTrackEntity? {
        if (ep.localId.isNotBlank()) tracks.firstOrNull { it.id == ep.localId }?.let { return it }
        val entry = podcastEntryForEpisode(ep) ?: return null
        return tracks.firstOrNull { it.id == localIdForEntry(entry) }
            ?: tracks.firstOrNull { it.remotePath == entry.remotePath }
    }

    /** URI reproducible de un episodio descargado (fichero o SAF), o null si no está en disco. */
    fun podcastLocalUri(ep: PodcastEpisodeEntity): String? {
        val t = podcastLocalTrack(ep) ?: return null
        val f = downloads.resolveTrackFile(t)
        if (f != null) return Uri.fromFile(f).toString()
        return resolveSafUriCached(t)?.toString()
    }

    fun playPodcastEpisode(ep: PodcastEpisodeEntity) {
        if (ep.enclosureUrl.isBlank()) { setStatus(strings.s_podcastNoAudio); return }
        val localUri = podcastLocalUri(ep)
        val entry = podcastEntryForEpisode(ep)
        // Descargado: reproducir SIEMPRE desde el fichero local/SAF (la CDN de Anchor
        // da 404 a ExoPlayer en streaming; el fichero ya está en disco).
        if (localUri != null) {
            val feed0 = podcastFeeds.firstOrNull { it.id == ep.feedId }
            val item0 = PlaybackService.mediaItemForPodcast(
                feedId = ep.feedId,
                guid = ep.guid,
                title = ep.title.ifBlank { playbackFallbackName(ep) },
                subtitle = feed0?.title ?: ep.feedId,
                artist = feed0?.author.orEmpty(),
                localUri = localUri
            )
            val c0 = controller
            if (c0 == null) {
                pendingPlay = PendingPlay.Items(listOf(item0), 0)
                if (entry != null) {
                    upNextEntries = listOf(entry)
                    queueEntries = upNextEntries; localQueueEntries = upNextEntries
                }
                playbackSource = "queue"; queueIndex = 0; localIndex = 0
                PlayerState._state.value = PlayerState._state.value.copy(title = ep.title, subtitle = feed0?.title ?: ep.feedId)
                setStatus(strings.s_connectingPlayer)
                scopeLaunch { connectController() }
                tab = Tab.PLAY
                return
            }
            c0.setMediaItems(listOf(item0), 0, ep.playPositionMs.coerceAtLeast(0L))
            c0.prepare(); c0.play()
            if (entry != null) {
                upNextEntries = listOf(entry)
                queueEntries = upNextEntries; localQueueEntries = upNextEntries
            }
            queueIndex = 0; localIndex = 0
            playbackSource = "queue"
            PlayerState._state.value = PlayerState._state.value.copy(title = ep.title, subtitle = feed0?.title ?: ep.feedId)
            tab = Tab.PLAY
            scopeLaunch {
                config.dao.upsertPodcastEpisode(ep.copy(isNew = false))
                loadPodcastChaptersFor(ep)
            }
            return
        }
        // Streaming directo por URL (sin pasar por WebDAV/SFTP).
        val feed = podcastFeeds.firstOrNull { it.id == ep.feedId }
        val title = ep.title.ifBlank { playbackFallbackName(ep) }
        val subtitle = feed?.title ?: ep.feedId
        recordRecentEntryPodcast(ep, title, subtitle)
        val item = PlaybackService.mediaItemForPodcast(
            feedId = ep.feedId,
            guid = ep.guid,
            title = title,
            subtitle = subtitle,
            artist = feed?.author.orEmpty(),
            localUri = ep.enclosureUrl
        )
        val c = controller
        if (c == null) {
            pendingPlay = PendingPlay.Items(listOf(item), 0)
            upNextEntries = listOfNotNull(entry)
            queueEntries = upNextEntries; localQueueEntries = upNextEntries
            playbackSource = "queue"
            PlayerState._state.value = PlayerState._state.value.copy(title = title, subtitle = subtitle)
            setStatus(strings.s_connectingPlayer)
            scopeLaunch { connectController() }
            tab = Tab.PLAY
            return
        }
        c.setMediaItems(listOf(item), 0, ep.playPositionMs.coerceAtLeast(0L))
        c.prepare(); c.play()
        if (entry != null) {
            upNextEntries = listOf(entry)
            queueEntries = upNextEntries; localQueueEntries = upNextEntries
        }
        queueIndex = 0; localIndex = 0
        playbackSource = "queue"
        PlayerState._state.value = PlayerState._state.value.copy(title = title, subtitle = subtitle)
        tab = Tab.PLAY
        scopeLaunch {
            config.dao.upsertPodcastEpisode(ep.copy(isNew = false))
            loadPodcastChaptersFor(ep)
        }
    }

    private fun playbackFallbackName(ep: PodcastEpisodeEntity): String =
        ep.enclosureUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Podcast" }

    private fun recordRecentEntryPodcast(ep: PodcastEpisodeEntity, title: String, subtitle: String) {
        val entry = podcastEntryForEpisode(ep) ?: RemoteEntry(
            name = title, remotePath = ep.enclosureUrl, fullPath = ep.enclosureUrl,
            isDir = false, size = ep.enclosureLength.takeIf { it > 0 }, ext = extOf(ep.enclosureUrl),
            sourceId = if (ep.feedId.startsWith("podcast:")) ep.feedId else "podcast:" + ep.feedId, sourceName = subtitle
        )
        recordRecent(entry)
    }

    fun savePodcastProgress() {
        val c = controller ?: return
        val idx = c.currentMediaItemIndex
        val cur = upNextEntries.getOrNull(idx) ?: return
        if (!cur.sourceId.startsWith("podcast:")) return
        val feedId = cur.sourceId.removePrefix("podcast:")
        val key = "$feedId|${cur.remotePath}"
        val now = System.currentTimeMillis()
        // Guarda como mucho cada ~4 s aunque savePodcastProgress se llame cada 5 s.
        if (key == lastPodcastProgressKey && now - lastPodcastProgressAt < 4000) return
        lastPodcastProgressKey = key; lastPodcastProgressAt = now
        val pos = c.currentPosition
        val dur = c.duration
        scopeLaunch {
            val eps = config.dao.getPodcastEpisodesOf(feedId)
            val ep = eps.firstOrNull { it.enclosureUrl == cur.fullPath || it.localId == localIdForEntry(cur) }
                ?: eps.firstOrNull { downloads.podcastEntryFor(it, podcastFeeds.firstOrNull { f -> f.id == feedId })?.remotePath == cur.remotePath }
                ?: return@scopeLaunch
            val finished = dur > 0 && pos > 0 && (dur - pos) < 5000L
            config.dao.upsertPodcastEpisode(ep.copy(
                isNew = false,
                playPositionMs = if (finished) 0L else pos,
                playedAtMs = if (finished) System.currentTimeMillis() else ep.playedAtMs
            ))
            if (finished) downloads.applyAutoDeletePlayed(ep.episodeKey)
        }
    }

    fun markPodcastPlayed(ep: PodcastEpisodeEntity) {
        scopeLaunch {
            config.dao.upsertPodcastEpisode(ep.copy(isNew = false, playedAtMs = System.currentTimeMillis(), playPositionMs = 0L))
            downloads.applyAutoDeletePlayed(ep.episodeKey)
        }
    }

    /** Acciones rápidas por canal: marcar todo, borrar descargas, aplicar reciclado ya. */
    fun markAllPodcastEpisodesPlayed(feedId: String) {
        scopeLaunch {
            val now = System.currentTimeMillis()
            for (ep in config.dao.getPodcastEpisodesOf(feedId)) {
                config.dao.upsertPodcastEpisode(ep.copy(isNew = false, playedAtMs = if (ep.playedAtMs > 0) ep.playedAtMs else now, playPositionMs = 0L))
            }
            reloadPodcastEpisodes()
            setStatus(strings.s_podcastMarkAllPlayed)
        }
    }
    fun markAllPodcastEpisodesUnplayed(feedId: String) {
        scopeLaunch {
            for (ep in config.dao.getPodcastEpisodesOf(feedId)) {
                config.dao.upsertPodcastEpisode(ep.copy(isNew = false, playedAtMs = 0L, playPositionMs = 0L))
            }
            reloadPodcastEpisodes()
            setStatus(strings.s_podcastMarkAllUnplayed)
        }
    }
    fun markLatest3PodcastNew(feedId: String) {
        scopeLaunch {
            val eps = config.dao.getPodcastEpisodesOf(feedId).sortedByDescending { it.pubDateMs }
            val keepNew = eps.take(3).map { it.episodeKey }.toSet()
            for (ep in eps) {
                val shouldNew = ep.episodeKey in keepNew
                if (shouldNew) {
                    // Volver a nuevo = sin escuchar: limpia marca de escuchado/posición.
                    config.dao.upsertPodcastEpisode(ep.copy(isNew = true, playedAtMs = 0L, playPositionMs = 0L))
                } else if (ep.isNew) {
                    config.dao.upsertPodcastEpisode(ep.copy(isNew = false))
                }
            }
            reloadPodcastEpisodes()
            setStatus(strings.s_podcastMarkAllNew)
        }
    }
    fun deleteAllPodcastDownloads(feedId: String) {
        scopeLaunch {
            val eps = config.dao.getPodcastEpisodesOf(feedId).filter { it.downloaded }
            for (ep in eps) downloads.deletePodcastEpisodeFile(ep)
            reloadPodcastEpisodes()
            setStatus(strings.s_podcastDeleteAllDownloads)
        }
    }
    fun applyPodcastAutoDeleteNow(feedId: String) {
        scopeLaunch {
            val eps = config.dao.getPodcastEpisodesOf(feedId)
            for (ep in eps) downloads.applyAutoDeletePlayed(ep.episodeKey)
            reloadPodcastEpisodes()
            setStatus(strings.s_podcastApplyPlayedDelete)
        }
    }

    fun savePodcastEffects(feedId: String, effects: PodcastEffects) {
        scopeLaunch {
            val feed = config.dao.getPodcastFeed(feedId) ?: return@scopeLaunch
            config.dao.upsertPodcastFeed(feed.copy(effectsJson = effects.toJson()))
            // NO reasignar podcastEffectsFeed aquí: reabriría el diálogo tras pulsar OK.
            // Si el canal actual está sonando, el servicio reaplica en la próxima transición;
            // aquí forzamos velocidad inmediata del controller si es de este feed
            // (el recorte de silencios/boost viven en el servicio).
            val cur = upNextEntries.getOrNull(queueIndex.coerceAtLeast(0))
            if (cur?.sourceId == "podcast:$feedId") {
                controller?.setPlaybackSpeed(effects.speed.coerceIn(0.5f, 3f))
            }
        }
    }

    fun loadPodcastChaptersFor(ep: PodcastEpisodeEntity) {
        val url = ep.chaptersUrl.trim()
        val key = ep.episodeKey
        if (url.isBlank()) { podcastChapters = emptyList(); podcastChaptersKey = key; return }
        scopeLaunch {
            runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) { podcastHttp.fetchChaptersJson(url) }
            }.onSuccess { ch ->
                if (podcastChaptersKey == key || podcastChaptersKey.isBlank()) {
                    podcastChapters = ch; podcastChaptersKey = key
                }
            }.onFailure {
                podcastChapters = emptyList(); podcastChaptersKey = key
            }
        }
    }

    fun searchPodcastsDirectory() {
        val q = podcastSearchQuery.trim()
        if (q.isBlank()) { podcastSearchResults = emptyList(); return }
        podcastSearchLoading = true
        scopeLaunch {
            try {
                val country = if (lang == AppLang.ES) "ES" else "US"
                val res = kotlinx.coroutines.withContext(Dispatchers.IO) { PodcastDirectory.search(q, country) }
                podcastSearchResults = res
                if (res.isEmpty()) setStatus(strings.s_noResults)
            } catch (e: Exception) {
                setStatus("⚠ " + (e.message ?: strings.s_podcastFeedError))
            } finally { podcastSearchLoading = false }
        }
    }

    fun deletePodcastFeed(feedId: String, deleteFiles: Boolean = false) {
        scopeLaunch {
            if (deleteFiles) {
                // Borra también los ficheros descargados del canal.
                val eps = config.dao.getPodcastEpisodesOf(feedId)
                for (ep in eps) if (ep.downloaded) downloads.deletePodcastEpisodeFile(ep)
            }
            // Si es false: conserva los ficheros en LOCAL (solo borra suscripción y episodios).
            config.dao.deletePodcastEpisodesOf(feedId)
            config.dao.deletePodcastFeed(feedId)
            if (podcastSelectedFeedId == feedId) podcastSelectedFeedId = podcastFeeds.firstOrNull { it.id != feedId }?.id.orEmpty()
            if (podcastEffectsFeed?.id == feedId) podcastEffectsFeed = null
            setStatus(strings.s_deleted)
        }
    }

    fun isPodcastSubscribed(feedUrl: String): Boolean = podcastFeeds.any { it.feedUrl.equals(feedUrl.trim(), true) }

    fun folderOfPath(path: String): String {
        val clean = path.removePrefix("💾 ").trim()
        return clean.substringBeforeLast('/', "")
    }

    /** Búsqueda inversa desde PLAY: abre el origen de lo que suena (canal / carpeta LOCAL / carpeta EXPLORAR). */
    fun openCurrentSource() {
        val ps = PlayerState._state.value
        val clean = ps.subtitle.removePrefix("💾 ").trim()
        val idx = queueIndex.coerceAtLeast(0)
        val entry = upNextEntries.getOrNull(idx)
            ?: upNextEntries.firstOrNull { it.remotePath == clean }
            ?: localQueueEntries.getOrNull(localIndex.coerceAtLeast(0))
            ?: queueEntries.getOrNull(queueIndex.coerceAtLeast(0))
        // Podcast: ir a su canal (por feedId del mediaId/entrada o por título publicado).
        val feedId = entry?.sourceId?.removePrefix("podcast:")
        val feedById = if (!feedId.isNullOrBlank() && feedId.startsWith("podcast:")) null else podcastFeeds.firstOrNull { it.id == feedId }
        val feed = feedById
            ?: podcastFeeds.firstOrNull { it.title == ps.podcastFeedTitle && ps.podcastFeedTitle.isNotBlank() }
            ?: entry?.let { e -> podcastFeeds.firstOrNull { f -> podcastEpisodesByFeed[f.id].orEmpty().any { it.enclosureUrl == e.fullPath || it.localId == localIdForEntry(e) || downloads.podcastEntryFor(it, f)?.remotePath == e.remotePath } } }
        if (feed != null && (entry?.sourceId?.startsWith("podcast:") == true || ps.podcastFeedTitle.isNotBlank())) {
            podcastSelectedFeedId = feed.id
            podcastSearchOpen = false
            tab = Tab.PODCASTS
            return
        }
        val path = entry?.remotePath?.ifBlank { clean } ?: clean
        if (path.isBlank()) return
        val folder = folderOfPath(path).ifBlank { "/" }
        val isLocal = playbackSource == "local" || ps.subtitle.startsWith("💾") ||
            (entry != null && tracks.any { it.id == localIdForEntry(entry) })
        if (isLocal) {
            localPath = folder
            // Abre la cadena de carpetas hasta el tema.
            val segs = folder.trim('/').split('/').filter { it.isNotBlank() }
            val open = mutableSetOf<String>()
            var acc = ""
            for (seg in segs) { acc += "/$seg"; open += acc }
            localOpenFolders = open
            localFilter = ""
            localSearchOpen = false
            tab = Tab.LOCAL
            return
        }
        // Remoto: fuente de la entrada manda; si no está en la cola, la activa.
        val src = entry?.let { config.sourceById(it.sourceId) } ?: config.activeSource()
        if (src != null) {
            config.setActive(src.id)
            tab = Tab.EXPLORE
            scopeLaunch { navigate(folder) }
            return
        }
        tab = Tab.EXPLORE
    }

    fun podcastEpisodesFor(feedId: String): List<PodcastEpisodeEntity> {
        val all = podcastEpisodesByFeed[feedId].orEmpty()
        return when (podcastEpisodesFilter) {
            "NEW" -> all.filter { it.isNew }
            "UNPLAYED" -> all.filter { it.playedAtMs == 0L }
            "DOWNLOADED" -> all.filter { it.downloaded }
            else -> all
        }
    }


    fun saveExploreListPrefs() {
        runCatching { config.setListPrefs("exploreListPrefs", "${exploreSort.name}|${if (exploreSortDesc) 1 else 0}|$exploreType") }
    }
    fun saveLocalListPrefs() {
        runCatching { config.setListPrefs("localListPrefs", "${localSort.name}|${if (localSortDesc) 1 else 0}|$localType") }
    }

    private fun scheduleSessionSave() {
        if (restoringSessionMarker != 0L) return
        if (upNextEntries.isEmpty() && tab == Tab.PLAY) return
        sessionSaveJob?.cancel()
        sessionSaveJob = scope.launch {
            delay(600)
            saveSessionQuiet()
        }
    }

    private fun saveSessionQuiet() {
        if (restoringSessionMarker != 0L) return
        if (upNextEntries.isEmpty() && tab == Tab.PLAY) return
        runCatching { saveSession() }
    }

    fun saveSession() {
        runCatching {
            val c = controller
            val pos = when {
                c != null && c.currentMediaItemIndex in upNextEntries.indices -> c.currentPosition
                else -> PlayerState._state.value.positionMs
            }
            val root = org.json.JSONObject()
            root.put("tab", tab.name)
            root.put("queueIndex", queueIndex)
            root.put("positionMs", pos)
            root.put("shuffle", shuffle)
            root.put("repeat", repeat)
            root.put("playScroll", playListState.firstVisibleItemIndex)
            root.put("playScrollOffset", playListState.firstVisibleItemScrollOffset)
            root.put("localScroll", localListState.firstVisibleItemIndex)
            root.put("localScrollOffset", localListState.firstVisibleItemScrollOffset)
            root.put("settingsScroll", settingsScrollState.value)
            root.put("exploreIndex", exploreListState.firstVisibleItemIndex)
            root.put("exploreOffset", exploreListState.firstVisibleItemScrollOffset)
            root.put("exploreHeaderScroll", exploreHeaderScrollState.value)
            val arr = org.json.JSONArray()
            for (e in upNextEntries) {
                val o = org.json.JSONObject()
                o.put("name", e.name)
                o.put("remotePath", e.remotePath)
                o.put("fullPath", e.fullPath)
                o.put("isDir", e.isDir)
                if (e.size != null) o.put("size", e.size)
                o.put("ext", e.ext)
                o.put("sourceId", e.sourceId)
                o.put("sourceName", e.sourceName)
                arr.put(o)
            }
            root.put("queue", arr)
            val recArr = org.json.JSONArray()
            for (e in recentEntries.take(50)) {
                val o = org.json.JSONObject()
                o.put("name", e.name)
                o.put("remotePath", e.remotePath)
                o.put("fullPath", e.fullPath)
                o.put("isDir", e.isDir)
                if (e.size != null) o.put("size", e.size)
                o.put("ext", e.ext)
                o.put("sourceId", e.sourceId)
                o.put("sourceName", e.sourceName)
                recArr.put(o)
            }
            root.put("recents", recArr)
            config.sessionJson = root.toString()
        }
    }

    private fun restoreSessionIfAny() {
        val raw = config.sessionJson
        if (raw.isBlank()) return
        // Recents se restauran siempre (aunque ya haya cola en memoria).
        runCatching {
            val root0 = org.json.JSONObject(raw)
            val rec = root0.optJSONArray("recents")
            if (rec != null && recentEntries.isEmpty()) {
                val rl = mutableListOf<RemoteEntry>()
                for (i in 0 until rec.length()) {
                    val o = rec.optJSONObject(i) ?: continue
                    rl.add(
                        RemoteEntry(
                            name = o.optString("name"),
                            remotePath = o.optString("remotePath"),
                            fullPath = o.optString("fullPath", o.optString("remotePath")),
                            isDir = o.optBoolean("isDir", false),
                            size = if (o.has("size")) o.optLong("size") else null,
                            ext = o.optString("ext"),
                            sourceId = o.optString("sourceId"),
                            sourceName = o.optString("sourceName")
                        )
                    )
                }
                if (rl.isNotEmpty()) recentEntries = rl
            }
        }
        if (upNextEntries.isNotEmpty()) return
        val restoreMarker = System.nanoTime()
        restoringSessionMarker = restoreMarker
        try {
            runCatching {
            val root = org.json.JSONObject(raw)
            val arr = root.optJSONArray("queue") ?: return
            val list = mutableListOf<RemoteEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    RemoteEntry(
                        name = o.optString("name"),
                        remotePath = o.optString("remotePath"),
                        fullPath = o.optString("fullPath", o.optString("remotePath")),
                        isDir = o.optBoolean("isDir", false),
                        size = if (o.has("size")) o.optLong("size") else null,
                        ext = o.optString("ext"),
                        sourceId = o.optString("sourceId"),
                        sourceName = o.optString("sourceName")
                    )
                )
            }
            if (list.isEmpty()) return
            val idx = root.optInt("queueIndex", 0).coerceIn(0, list.lastIndex)
            val pos = root.optLong("positionMs", 0L)
            shuffle = root.optBoolean("shuffle", false)
            repeat = root.optInt("repeat", 0)
            tab = runCatching { Tab.valueOf(root.optString("tab", "PLAY")) }.getOrDefault(Tab.PLAY)
            val playScroll = root.optInt("playScroll", 0)
            val playOffset = root.optInt("playScrollOffset", 0)
            val localScroll = root.optInt("localScroll", 0)
            val localOffset = root.optInt("localScrollOffset", 0)
            val settingsScroll = root.optInt("settingsScroll", 0)
            val headerScroll = root.optInt("exploreHeaderScroll", 0)
            val exploreIdx = root.optInt("exploreIndex", 0)
            val exploreOff = root.optInt("exploreOffset", 0)
            scope.launch {
                runCatching { playListState.scrollToItem(playScroll, playOffset) }
                runCatching { localListState.scrollToItem(localScroll, localOffset) }
                runCatching { settingsScrollState.scrollTo(settingsScroll) }
                runCatching { exploreHeaderScrollState.scrollTo(headerScroll) }
                runCatching { exploreListState.scrollToItem(exploreIdx, exploreOff) }
                delay(800)
                if (restoringSessionMarker == restoreMarker) restoringSessionMarker = 0L
            }
            upNextEntries = list
            queueEntries = list; localQueueEntries = list
            queueIndex = idx; localIndex = idx
            playbackSource = "queue"
            val e = list[idx]
            PlayerState._state.value = PlayerState._state.value.copy(
                title = e.name, subtitle = e.remotePath,
                positionMs = pos, isPlaying = false
            )
            val c = controller
            if (c == null) {
                pendingPlay = PendingPlay.StartEntries(list, idx, pos, paused = true)
                scope.launch { connectController() }
            } else {
                scope.launch {
                    val items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { queueMediaItems(list) }
                    if (upNextEntries == list) applyControllerQueue(c, idx, pos, paused = true, items = items)
                }
            }
            }
        } finally {
            if (restoringSessionMarker == restoreMarker) restoringSessionMarker = 0L
        }
    }

    private suspend fun connectController() {
        repeat(20) { attempt ->
            try {
                val token = androidx.media3.session.SessionToken(appCtx, android.content.ComponentName(appCtx, PlaybackService::class.java))
                val future = androidx.media3.session.MediaController.Builder(appCtx, token).buildAsync()
                val c = kotlinx.coroutines.suspendCancellableCoroutine<androidx.media3.session.MediaController> { cont ->
                    future.addListener({
                        if (cont.isActive) {
                            runCatching { com.google.common.util.concurrent.Futures.getDone(future) }
                                .onSuccess { cont.resume(it) }
                                .onFailure { cont.resumeWithException(it) }
                        }
                    }, java.util.concurrent.Executors.newSingleThreadExecutor())
                    cont.invokeOnCancellation { future.cancel(true) }
                }
                controller = c
                c.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { syncPlayState() }
                    override fun onPlaybackStateChanged(state: Int) { syncPlayState() }
                    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { syncPlayState(); saveSessionQuiet() }
                })
                if (pendingPlay == null) restoreSessionIfAny()
                val pending = pendingPlay
                if (pending != null) {
                    pendingPlay = null
                    when (pending) {
                        is PendingPlay.Remote -> playQueueAt(pending.index)
                        is PendingPlay.Local -> playCurrentLocal()
                        is PendingPlay.Items -> {
                            c.setMediaItems(pending.items, pending.index, 0L)
                            c.prepare(); c.play()
                        }
                        is PendingPlay.StartEntries -> startQueue(pending.entries, pending.index, pending.positionMs, pending.paused)
                    }
                }
                return
            } catch (e: Exception) {
                android.util.Log.w("PixelTape", "connectController intento $attempt", e)
                delay(400)
            }
        }
    }

    private sealed class PendingPlay {
        data class Remote(val index: Int) : PendingPlay()
        object Local : PendingPlay()
        data class Items(val items: List<androidx.media3.common.MediaItem>, val index: Int) : PendingPlay()
        data class StartEntries(val entries: List<RemoteEntry>, val index: Int, val positionMs: Long = 0L, val paused: Boolean = false) : PendingPlay()
    }

    sealed interface PlayScopeRequest {
        val title: String
        val albumCount: Int
        data class Local(val track: LocalTrackEntity, val list: List<LocalTrackEntity>, val index: Int) : PlayScopeRequest {
            override val title: String get() = track.name
            override val albumCount: Int get() = list.count { it.ext.lowercase() !in PLAYLIST_EXTS }
        }
        data class Remote(val entry: RemoteEntry, val list: List<RemoteEntry>, val index: Int) : PlayScopeRequest {
            override val title: String get() = entry.name
            override val albumCount: Int get() = list.size
        }
    }
    @Volatile private var pendingPlay: PendingPlay? = null

    fun syncPlayState() {
        val c = controller ?: return
        val idx = c.currentMediaItemIndex
        var title = PlayerState._state.value.title
        var subtitle = PlayerState._state.value.subtitle
        if (upNextEntries.isNotEmpty() && idx in upNextEntries.indices) {
            queueIndex = idx; localIndex = idx
            // Publica siempre el tema ACTUAL de la cola: si no, al cambiar
            // de pista quedan título/subtítulo (y su portada) del tema anterior.
            val cur = upNextEntries[idx]
            title = cur.name
            subtitle = if (playbackSource == "local") "💾 " + cur.remotePath else cur.remotePath
            // Sleep timer: fin de tema/cola al cambiar de pista.
            val key = idx.toString() + "|" + upNextEntries[idx].remotePath
            if (sleepMode.isNotBlank() && lastSleepTrackKey.isNotBlank() && key != lastSleepTrackKey) {
                when (sleepMode) {
                    "track" -> { cancelSleepTimer(); c.pause() }
                    "queue" -> if (idx >= upNextEntries.lastIndex) { cancelSleepTimer() }
                }
            }
            if (sleepMode.isNotBlank()) lastSleepTrackKey = key
        }
        PlayerState.publish(c, title, subtitle)
        // Relee YA el tema de la cola: en cambios de pista el servicio puede
        // publicar (desde su hilo) el título/ruta viejos un instante después.
        if (upNextEntries.isNotEmpty() && idx in upNextEntries.indices) {
            val cur = upNextEntries[idx]
            val t2 = cur.name
            val s2 = if (playbackSource == "local") "💾 " + cur.remotePath else cur.remotePath
            if (PlayerState._state.value.title != t2 || PlayerState._state.value.subtitle != s2) {
                PlayerState.publish(c, t2, s2)
            }
        }
    }

    fun setSleepTimer(mode: String) {
        cancelSleepTimer()
        sleepMode = mode
        lastSleepTrackKey = ""
        if (mode.isBlank()) return
        val mins = mode.toIntOrNull()
        if (mins != null && mins > 0) {
            val ends = System.currentTimeMillis() + mins * 60_000L
            sleepEndsAtMs = ends
            sleepRemainingSec = mins * 60L
            sleepJob = scope.launch {
                while (true) {
                    delay(1000)
                    val rem = ((sleepEndsAtMs - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                    sleepRemainingSec = rem
                    if (rem <= 0L) {
                        controller?.pause()
                        cancelSleepTimer()
                        break
                    }
                }
            }
        } else {
            sleepRemainingSec = 0
        }
        setStatus(strings.s_sleepSet + ": " + sleepLabel())
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel(); sleepJob = null
        sleepMode = ""; sleepEndsAtMs = 0L; sleepRemainingSec = 0L; lastSleepTrackKey = ""
    }

    fun sleepLabel(): String {
        return when {
            sleepMode.isBlank() -> strings.s_sleepOff
            sleepMode == "track" -> strings.s_sleepEndOfTrack
            sleepMode == "queue" -> strings.s_sleepEndOfQueue
            sleepRemainingSec > 0 -> {
                val m = sleepRemainingSec / 60; val s = sleepRemainingSec % 60
                if (m > 0) "$m:${s.toString().padStart(2, '0')}" else "${s}s"
            }
            else -> sleepMode + " min"
        }
    }

    /** Registra un tema recién iniciado en Recientes (deduplicado, máx. 50). */
    fun recordRecent(entry: RemoteEntry) {
        if (!entry.isAudio() || entry.remotePath.isBlank()) return
        val key = entry.sourceId + "|" + entry.remotePath
        val rest = recentEntries.filter { (it.sourceId + "|" + it.remotePath) != key }
        recentEntries = (listOf(entry) + rest).take(50)
        scheduleSessionSave()
    }

    /** Tocar un reciente: local si ya está guardado; si no, su carpeta en streaming. */
    fun playRecent(entry: RemoteEntry) {
        val local = tracks.firstOrNull { it.id == localIdForEntry(entry) }
        if (local != null && local.ext.lowercase() !in PLAYLIST_EXTS) {
            val folder = local.remotePath.substringBeforeLast('/', "")
            val siblings = tracks.filter {
                it.ext.lowercase() !in PLAYLIST_EXTS && it.ext.lowercase() in AUDIO_EXTS &&
                    (folder.isBlank() || it.remotePath.substringBeforeLast('/', "") == folder)
            }.sortedBy { it.remotePath.lowercase() }
            val at = siblings.indexOfFirst { it.id == local.id }.coerceAtLeast(0)
            if (siblings.isNotEmpty()) { playLocalList(siblings, at); return }
        }
        playRemote(entry)
    }

    fun setStatus(msg: String) { statusMsg = msg }

    suspend fun listAll(path: String): List<RemoteEntry> {
        val srcs = config.configuredSources()
        if (srcs.isEmpty()) throw IllegalStateException(strings.s_noSourcesAdd)
        val out = mutableListOf<RemoteEntry>()
        val failures = mutableListOf<String>()
        for (src in srcs) {
            try {
                val entries = listSource(src, path)
                out += entries.map { it.copy(sourceId = src.id, sourceName = src.label()) }
            } catch (e: com.dwerbam.pixeltape.net.CertChallengeException) {
                certChallenge = e
                throw e
            } catch (e: Exception) {
                val detail = listOfNotNull(
                    e.javaClass.simpleName,
                    e.message,
                    e.cause?.let { it.javaClass.simpleName + ": " + (it.message ?: "") }
                ).joinToString(" · ").ifBlank { "error" }
                failures += (src.label() + ": " + detail)
                android.util.Log.w("PixelTape", "listSource ${src.label()} falló", e)
            }
        }
        if (out.isEmpty() && failures.isNotEmpty()) throw IllegalStateException(failures.joinToString("; "))
        out.sortWith(compareBy({ !it.isDir }, { it.name.lowercase() }, { it.sourceName.lowercase() }))
        return out
    }

    suspend fun listSource(src: Source, virtualPath: String): List<RemoteEntry> {
        return when (src.protocol) {
            Protocol.WEBDAV -> {
                val base = normalizeRemote(src.remotePath)
                val full = joinRemote(base, virtualPath)
                var list = webdav.list(src, full)
                list.map { e ->
                    var rp = e.remotePath
                    if (base != "/" && rp.startsWith(base)) rp = rp.removePrefix(base).ifBlank { "/" }
                    e.copy(remotePath = rp, fullPath = e.fullPath)
                }
            }
            Protocol.SFTP -> {
                val client = com.dwerbam.pixeltape.sftp.SftpClient(src)
                val entries = client.list(virtualPath)
                entries.map { it.copy(sourceId = src.id, sourceName = src.label()) }
            }
        }
    }

    fun normalizeRemote(p: String): String {
        if (p.isBlank()) return "/"
        var out = p.replace('\\', '/')
        if (!out.startsWith("/")) out = "/$out"
        if (out.length > 1 && out.endsWith("/")) out = out.dropLast(1)
        return out
    }
    fun joinRemote(base: String, rel: String): String {
        val b = if (base == "/") "" else base.trimEnd('/')
        val r = rel.trimStart('/')
        return if (r.isEmpty()) b.ifBlank { "/" } else "$b/$r"
    }

    suspend fun navigate(path: String) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        coverListCache.clear()
        browsingPath = normalizeRemote(path)
        config.setCurrentPath(browsingPath)
        isLoading = true
        setStatus("${strings.s_loading} $browsingPath…")
        try {
            entries = listAll(browsingPath)
            setStatus("")
        } catch (e: com.dwerbam.pixeltape.net.CertChallengeException) {
            // Certificado no confiable: mostrar pinning.
            certChallenge = e
            setStatus("")
        } catch (e: Exception) {
            setStatus("⚠ ${e.message}")
            entries = emptyList()
        } finally { isLoading = false }
    }

    fun acceptCertRetry() {
        val ch = certChallenge ?: return
        config.certPins = config.certPins + (ch.host.lowercase() to ch.sha256.lowercase())
        certChallenge = null
        scope.launch { navigate(browsingPath) }
    }

    private fun localTrackFor(entry: RemoteEntry): LocalTrackEntity? =
        tracks.firstOrNull { it.id == localIdForEntry(entry) }

    private fun queueMediaItems(entries: List<RemoteEntry>): List<androidx.media3.common.MediaItem> =
        entries.map { entry ->
            val localTrack = localTrackFor(entry)
            val localFile = localTrack?.let { downloads.resolveTrackFile(it) }
            val src = entryToSource(entry)
            if (localFile != null) {
                PlaybackService.mediaItemFor(entry, src, webdav, localFile)
            } else {
                val safUri = localTrack?.let { resolveSafUriCached(it) }
                val base = PlaybackService.mediaItemFor(entry, src, webdav)
                if (safUri != null) base.buildUpon().setUri(safUri.toString()).build() else base
            }
        }

    private fun applyControllerQueue(c: androidx.media3.session.MediaController, from: Int, positionMs: Long = 0L, paused: Boolean = false) {
        applyControllerQueue(c, from, positionMs, paused, queueMediaItems(upNextEntries))
    }

    private fun applyControllerQueue(c: androidx.media3.session.MediaController, from: Int, positionMs: Long = 0L, paused: Boolean = false, items: List<androidx.media3.common.MediaItem>) {
        val entries = upNextEntries
        if (entries.isEmpty() || items.isEmpty()) {
            c.clearMediaItems()
            queueIndex = -1; localIndex = -1
            return
        }
        val start = from.coerceIn(0, entries.lastIndex)
        c.setMediaItems(items, start, positionMs.coerceAtLeast(0L))
        c.prepare()
        if (paused) c.pause() else c.play()
        queueIndex = start; localIndex = start
        val e = entries[start]
        PlayerState._state.value = PlayerState._state.value.copy(
            title = e.name,
            subtitle = if (playbackSource == "local") "💾 " + e.remotePath else e.remotePath
        )
        queueEntries = entries; localQueueEntries = entries
    }

    private fun entryToSource(e: RemoteEntry): Source =
        config.sourceById(e.sourceId) ?: config.activeSource() ?: Source(
            id = e.sourceId.ifBlank { "unknown" }, name = e.sourceName, protocol = Protocol.WEBDAV,
            url = "", user = "", pass = "", remotePath = "/"
        )

    /** Sustituye la cola: reproducción inmediata en [index] y resto como Up next. */
    fun startQueue(entriesIn: List<RemoteEntry>, index: Int, positionMs: Long = 0L, paused: Boolean = false) {
        startQueueMerged(entriesIn, index, replace = true, positionMs = positionMs, paused = paused)
    }

    /**
     * Cola unificada: [entriesIn] con [index] como inmediata.
     * Con replace=false conserva lo ya encolado tras lo nuevo (tocar un
     * tema no borra lo que el usuario había añadido con + Cola).
     */
    fun startQueueMerged(entriesIn: List<RemoteEntry>, index: Int, replace: Boolean, positionMs: Long = 0L, paused: Boolean = false) {
        val fresh = entriesIn.filter { it.isAudio() }
        if (fresh.isEmpty()) return
        val start = index.coerceIn(0, fresh.lastIndex)
        if (!paused) recordRecent(fresh[start])
        val existing = if (replace) emptyList() else upNextEntries
        val entries = fresh + existing
        upNextEntries = entries
        queueEntries = entries; localQueueEntries = entries
        playbackSource = "queue"
        queueIndex = start; localIndex = start
        val c = controller
        if (c == null) {
            pendingPlay = PendingPlay.StartEntries(entries, start, positionMs, paused)
            val e = entries[start]
            PlayerState._state.value = PlayerState._state.value.copy(title = e.name, subtitle = e.remotePath)
            setStatus(strings.s_connectingPlayer)
            scope.launch { connectController() }
            saveSession()
            return
        }
        scope.launch {
            val items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { queueMediaItems(entries) }
            if (upNextEntries == entries) applyControllerQueue(c, start, positionMs, paused, items)
            saveSession()
        }
    }

    private fun mediaItemForQueueEntry(entry: RemoteEntry): androidx.media3.common.MediaItem {
        val localTrack = localTrackFor(entry)
        val localFile = localTrack?.let { downloads.resolveTrackFile(it) }
        val src = entryToSource(entry)
        val base = PlaybackService.mediaItemFor(entry, src, webdav, localFile)
        if (localFile != null) return base
        val safUri = localTrack?.let { resolveSafUriCached(it) }
        return if (safUri != null) base.buildUpon().setUri(safUri.toString()).build() else base
    }

    /** Añade al final de Up next sin tocar la reproducción. Mismo tema puede repetirse si se toca dos veces. */
    fun addToPlayQueue(e: RemoteEntry) {
        if (!e.isAudio()) return
        upNextEntries = upNextEntries + e
        val c = controller ?: run {
            if (upNextEntries.size == 1) {
                pendingPlay = PendingPlay.StartEntries(upNextEntries, 0)
                scope.launch { connectController() }
            }
            setStatus(strings.s_addedToPlayQueue + ": " + e.name)
            return
        }
        if (upNextEntries.size == 1 && c.mediaItemCount == 0) {
            recordRecent(e)
            scope.launch {
                val items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { queueMediaItems(upNextEntries) }
                applyControllerQueue(c, 0, items = items)
            }
        } else {
            scope.launch {
                val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { mediaItemForQueueEntry(e) }
                if (upNextEntries.contains(e)) c.addMediaItem(item)
            }
        }
        setStatus(strings.s_addedToPlayQueue + ": " + e.name)
    }

    fun addEntriesToPlayQueue(list: List<RemoteEntry>) {
        list.filter { it.isAudio() }.forEach { addToPlayQueue(it) }
    }

    /** Inserta justo tras el tema actual (o reproduce si la cola está vacía). */
    fun playNextInQueue(e: RemoteEntry) {
        if (!e.isAudio()) return
        if (upNextEntries.isEmpty()) {
            addToPlayQueue(e)
            return
        }
        val current = queueIndex.coerceIn(-1, upNextEntries.lastIndex)
        val insertAt = (current + 1).coerceIn(0, upNextEntries.size)
        val mutable = upNextEntries.toMutableList()
        mutable.add(insertAt, e)
        upNextEntries = mutable
        queueEntries = mutable; localQueueEntries = mutable
        val c = controller
        if (c != null && c.mediaItemCount > 0) {
            val at = insertAt.coerceAtMost(c.mediaItemCount)
            scope.launch {
                val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { mediaItemForQueueEntry(e) }
                if (upNextEntries.contains(e)) c.addMediaItem(at, item)
            }
        } else if (c == null && upNextEntries.size == 1) {
            pendingPlay = PendingPlay.StartEntries(upNextEntries, 0)
            scope.launch { connectController() }
        }
        setStatus(strings.s_addedNext + ": " + e.name)
    }

    fun playNextLocalTrack(t: LocalTrackEntity) {
        if (t.ext.lowercase() in PLAYLIST_EXTS) { setStatus(strings.s_unsupportedFormatPrefix + t.ext); return }
        playNextInQueue(RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName))
    }

    /** Añade una carpeta remota completa (recursivo, solo audio) al final de la cola. */
    fun addRemoteFolderToPlayQueue(folder: RemoteEntry) {
        ioScope.launch {
            runCatching {
                val src = config.sourceById(folder.sourceId) ?: config.activeSource()
                    ?: throw IllegalStateException(strings.s_noSources)
                val files = mutableListOf<RemoteEntry>()
                suspend fun collect(path: String) {
                    val listed = listSource(src, path)
                    for (en in listed) {
                        when {
                            en.isDir -> collect(en.remotePath)
                            en.isAudio() -> files.add(en.copy(sourceId = src.id, sourceName = src.label()))
                        }
                    }
                }
                collect(folder.remotePath)
                files.sortedBy { it.remotePath.lowercase() }
            }.onSuccess { files ->
                scope.launch {
                    if (files.isEmpty()) setStatus(strings.s_folderNoAudio)
                    else {
                        files.forEach { addToPlayQueueSilently(it) }
                        setStatus(strings.s_addedFolderToQueue + ": " + folder.name + " (" + files.size + ")")
                    }
                }
            }.onFailure {
                scope.launch { setStatus("⚠ " + (it.message ?: folder.name)) }
            }
        }
    }

    private fun addToPlayQueueSilently(e: RemoteEntry) {
        if (!e.isAudio()) return
        upNextEntries = upNextEntries + e
        val c = controller ?: return
        if (upNextEntries.size == 1 && c.mediaItemCount == 0) {
            scope.launch {
                val items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { queueMediaItems(upNextEntries) }
                applyControllerQueue(c, 0, items = items)
            }
        } else {
            scope.launch {
                val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { mediaItemForQueueEntry(e) }
                if (upNextEntries.contains(e)) c.addMediaItem(item)
            }
        }
    }

    /** Añade una carpeta local completa (solo audio) al final de la cola. */
    fun addLocalFolderToPlayQueue(folderPath: String, label: String) {
        val pre = if (folderPath == "/") "/" else "$folderPath/"
        val files = tracks.filter {
            it.ext.lowercase() !in PLAYLIST_EXTS && it.ext.lowercase() in AUDIO_EXTS &&
                (folderPath == "/" || it.remotePath == folderPath || it.remotePath.startsWith(pre))
        }.sortedBy { it.remotePath.lowercase() }
        if (files.isEmpty()) { setStatus(strings.s_folderNoAudio); return }
        files.forEach { addToPlayQueueSilently(RemoteEntry(it.name, it.remotePath, it.remotePath, false, it.size, it.ext, it.sourceId, it.sourceName)) }
        setStatus(strings.s_addedFolderToQueue + ": " + label + " (" + files.size + ")")
    }

    fun addLocalTrackToPlayQueue(t: LocalTrackEntity) {
        if (t.ext.lowercase() in PLAYLIST_EXTS) { setStatus(strings.s_unsupportedFormatPrefix + t.ext); return }
        addToPlayQueue(RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName))
    }

    fun jumpToQueueIndex(idx: Int) {
        val c = controller ?: return
        if (idx !in upNextEntries.indices) return
        c.seekTo(idx, 0L); c.play()
        queueIndex = idx; localIndex = idx
        recordRecent(upNextEntries[idx])
        syncPlayState()
    }

    fun moveQueueItem(from: Int, delta: Int) {
        val to = from + delta
        if (from !in upNextEntries.indices || to !in upNextEntries.indices) return
        val c = controller
        val current = c?.currentMediaItemIndex ?: queueIndex
        val wasPlaying = c?.isPlaying == true
        val pos = if (c != null && c.currentMediaItemIndex == from) c.currentPosition else 0L
        val mutable = upNextEntries.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        upNextEntries = mutable
        queueEntries = mutable; localQueueEntries = mutable
        if (c != null) {
            val keepPos = if (to == current) pos else 0L
            val keepIndex = when {
                current == from -> to
                current == to && delta > 0 -> to - 1
                current == to && delta < 0 -> to + 1
                else -> current
            }
            scope.launch {
                val mediaItems = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { queueMediaItems(mutable) }
                c.setMediaItems(mediaItems, keepIndex.coerceIn(0, mutable.lastIndex), keepPos)
                c.prepare()
                if (wasPlaying) c.play() else c.pause()
                queueIndex = keepIndex; localIndex = keepIndex
            }
        } else {
            queueIndex = if (current == from) to else current
            localIndex = queueIndex
        }
    }

    fun removeQueueAt(idx: Int) {
        if (idx !in upNextEntries.indices) return
        val c = controller
        val mutable = upNextEntries.toMutableList()
        val removed = mutable.removeAt(idx)
        upNextEntries = mutable
        queueEntries = mutable; localQueueEntries = mutable
        if (c != null && c.mediaItemCount > 0) {
            val current = c.currentMediaItemIndex
            when {
                mutable.isEmpty() -> c.clearMediaItems()
                idx < current -> c.removeMediaItem(idx)
                idx == current -> c.removeMediaItem(idx)
                else -> c.removeMediaItem(idx)
            }
            val newIndex = when {
                mutable.isEmpty() -> -1
                idx < current -> current - 1
                idx == current -> minOf(idx, mutable.lastIndex)
                else -> current
            }
            queueIndex = newIndex; localIndex = newIndex
            if (mutable.isNotEmpty() && idx == current) { c.prepare(); c.play() }
        } else {
            queueIndex = if (queueIndex > idx) queueIndex - 1 else queueIndex
            localIndex = queueIndex
        }
        setStatus(strings.s_removeFromPlayQueue + ": " + removed.name)
        syncPlayState()
    }

    fun clearPlayQueue() {
        val keepCurrent = upNextEntries.getOrNull(queueIndex.coerceAtLeast(0))
        upNextEntries = listOfNotNull(keepCurrent)
        queueEntries = upNextEntries; localQueueEntries = upNextEntries
        val c = controller
        if (c != null) {
            if (keepCurrent == null) c.clearMediaItems()
            else {
                val current = c.currentMediaItemIndex
                if (current > 0) {
                    for (i in c.mediaItemCount - 1 downTo 0) {
                        if (i != current) c.removeMediaItem(i)
                    }
                }
            }
        }
        queueIndex = if (keepCurrent != null) 0 else -1; localIndex = queueIndex
        setStatus(strings.s_clearPlayQueue)
        syncPlayState()
    }

    fun playRemote(entry: RemoteEntry) {
        // Si ya está guardada y hay fichero local/SAF, reproducir desde
        // LOCAL (sin red). Si no, streaming remoto de la carpeta actual.
        val local = tracks.firstOrNull { it.id == localIdForEntry(entry) }
        if (local != null && downloads.resolveTrackFile(local) != null) {
            playLocalTrack(local)
            tab = Tab.PLAY
            return
        }
        if (local != null && local.storage == "fs") {
            scope.launch {
                val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { resolveSafUriCached(local) }
                if (uri != null) {
                    playLocalTrack(local)
                    tab = Tab.PLAY
                } else {
                    val list = entries.filter { it.isAudio() }
                    val idx = list.indexOfFirst { it.sourceId == entry.sourceId && it.remotePath == entry.remotePath }.let { if (it < 0) 0 else it }
                    if (list.isEmpty()) startQueueMerged(listOf(entry), 0, replace = upNextEntries.isEmpty()) else startQueueMerged(list, idx, replace = upNextEntries.isEmpty())
                    tab = Tab.PLAY
                }
            }
            return
        }
        promptPlayRemote(entry)
    }

    private fun promptPlayRemote(entry: RemoteEntry) {
        val list = entries.filter { it.isAudio() }
        if (list.size <= 1) {
            startQueueMerged(listOf(entry), 0, replace = upNextEntries.isEmpty())
            tab = Tab.PLAY
            return
        }
        val idx = list.indexOfFirst { it.sourceId == entry.sourceId && it.remotePath == entry.remotePath }.let { if (it < 0) 0 else it }
        playScopePrompt = PlayScopeRequest.Remote(entry, list, idx)
    }

    private fun promptPlayLocal(t: LocalTrackEntity) {
        val folder = trackFolder(t)
        val list = tracks.filter { trackFolder(it) == folder }
            .sortedBy { it.remotePath.lowercase() }
        val audioCount = list.count { it.ext.lowercase() !in PLAYLIST_EXTS }
        if (audioCount <= 1) {
            playLocalList(listOf(t), 0)
            return
        }
        val idx = list.indexOfFirst { it.id == t.id }
        playScopePrompt = PlayScopeRequest.Local(t, list, if (idx < 0) 0 else idx)
    }

    fun confirmPlayScope(wholeAlbum: Boolean) {
        val req = playScopePrompt ?: return
        playScopePrompt = null
        when (req) {
            is PlayScopeRequest.Local -> {
                if (wholeAlbum) playLocalList(req.list, req.index)
                else playLocalList(listOf(req.track), 0)
            }
            is PlayScopeRequest.Remote -> {
                if (wholeAlbum) startQueueMerged(req.list, req.index, replace = upNextEntries.isEmpty())
                else startQueueMerged(listOf(req.entry), 0, replace = upNextEntries.isEmpty())
                tab = Tab.PLAY
            }
        }
    }

    fun dismissPlayScope() { playScopePrompt = null }

    fun playQueueAt(idx: Int) {
        if (upNextEntries.isNotEmpty()) { jumpToQueueIndex(idx); return }
        val e = queueEntries.getOrNull(idx) ?: return
        queueIndex = idx
        val c = controller
        if (c == null) {
            pendingPlay = PendingPlay.Remote(idx)
            PlayerState._state.value = PlayerState._state.value.copy(title = e.name, subtitle = e.remotePath)
            setStatus(strings.s_connectingPlayer)
            scope.launch { connectController() }
            return
        }
        val src = config.sourceById(e.sourceId) ?: config.activeSource() ?: return
        fun itemFor(q: RemoteEntry): androidx.media3.common.MediaItem {
            val localTrack = localTrackFor(q)
            val localFile = localTrack?.let { downloads.resolveTrackFile(it) }
            val qSrc = config.sourceById(q.sourceId) ?: src
            val base = PlaybackService.mediaItemFor(q, qSrc, webdav, localFile)
            if (localFile != null) return base
            val safUri = localTrack?.let { resolveSafUriCached(it) } ?: return base
            return base.buildUpon().setUri(safUri.toString()).build()
        }
        scope.launch {
            val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val item = itemFor(e)
                val items = queueEntries.map { q -> itemFor(q) }
                item to items
            }
            c.setMediaItems(built.second, idx, 0L)
            c.prepare(); c.play()
            PlayerState._state.value = PlayerState._state.value.copy(title = e.name, subtitle = e.remotePath)
        }
    }

    fun playLocalTrack(t: LocalTrackEntity) {
        if (t.ext.lowercase() in PLAYLIST_EXTS) { scope.launch { playPlaylistLocal(t) }; return }
        promptPlayLocal(t)
    }

    fun playLocalList(list: List<LocalTrackEntity>, start: Int) {
        // Cola solo-audio (sin .m3u), en orden de ruta.
        val audio = list.filter { it.ext.lowercase() !in PLAYLIST_EXTS }
            .sortedBy { it.remotePath.lowercase() }
        if (audio.isEmpty()) { setStatus(strings.s_folderNoAudio); return }
        localQueueEntries = audio.map { RemoteEntry(it.name, it.remotePath, it.remotePath, false, it.size, it.ext, it.sourceId, it.sourceName) }
        val startTrack = list.getOrNull(start)
        localIndex = if (startTrack != null && startTrack.ext.lowercase() !in PLAYLIST_EXTS) {
            audio.indexOfFirst { it.id == startTrack.id }.let { if (it < 0) 0 else it }
        } else 0
        startQueueMerged(localQueueEntries, localIndex, replace = upNextEntries.isEmpty())
        tab = Tab.PLAY
    }

    fun playCurrentLocal() {
        val t = tracks.firstOrNull { it.id == localQueueEntries.getOrNull(localIndex)?.let { e -> localIdForEntry(e) } }
            ?: tracks.getOrNull(localIndex) ?: return
        val c = controller
        if (c == null) {
            pendingPlay = PendingPlay.Local
            PlayerState._state.value = PlayerState._state.value.copy(title = t.name, subtitle = "💾 " + t.remotePath)
            setStatus(strings.s_connectingPlayer)
            scope.launch { connectController() }
            return
        }
        scope.launch {
            val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val file = downloads.resolveTrackFile(t)
            val entry = RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName)
            val src = entryToSource(entry)
            if (file != null) {
                androidx.media3.common.MediaItem.Builder().setUri(Uri.fromFile(file).toString())
                    .setMediaId(t.id)
                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(t.name).setSubtitle(t.remotePath).build())
                    .build()
            } else {
                // SAF: content URI si storage=fs.
                val uri = resolveSafUriCached(t)
                if (uri != null) {
                    androidx.media3.common.MediaItem.Builder().setUri(uri.toString()).setMediaId(t.id)
                        .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(t.name).setSubtitle(t.remotePath).build())
                        .build()
                } else {
                    PlaybackService.mediaItemFor(entry, src, webdav)
                }
            }
            }
            c.setMediaItem(item)
            c.prepare(); c.play()
            PlayerState._state.value = PlayerState._state.value.copy(title = t.name, subtitle = "💾 " + t.remotePath)
        }
    }

    private fun resolveSafUriCached(t: LocalTrackEntity): Uri? {
        val key = t.id + "|" + t.treeUri + "|" + t.remotePath
        safUriCache[key]?.let { return if (it == Uri.EMPTY) null else it }
        val uri = resolveSafUri(t)
        safUriCache.putIfAbsent(key, uri ?: Uri.EMPTY)
        val cached = safUriCache[key]
        return if (cached == Uri.EMPTY) null else (cached ?: uri)
    }

    private fun resolveSafUri(t: LocalTrackEntity): Uri? {
        if (t.storage != "fs" || t.treeUri.isBlank()) return null
        return try {
            val root = DocumentFile.fromTreeUri(appCtx, Uri.parse(t.treeUri)) ?: return null
            var dir: DocumentFile = root
            val segs = t.remotePath.split("/").filter { it.isNotEmpty() }
            for (seg in segs.dropLast(1)) {
                dir = dir.findFile(seg) ?: return null
            }
            dir.findFile(segs.lastOrNull() ?: return null)?.uri
        } catch (e: Exception) { null }
    }

    fun trackFolder(t: LocalTrackEntity): String {
        val p = (t.remotePath.ifBlank { "/" }).split("/").dropLast(1).filter { it.isNotEmpty() }
        return "/" + p.joinToString("/")
    }

    suspend fun playPlaylist(entry: RemoteEntry) {
        val text = fetchPlaylistText(entry)
        val src = config.sourceById(entry.sourceId) ?: config.activeSource() ?: return
        val tracksResolved = resolvePlaylist(entry, text,
            byRemotePath = { rp -> entries.firstOrNull { it.sourceId == src.id && it.remotePath == rp } },
            localByRemotePath = { rp ->
                tracks.firstOrNull { it.remotePath == rp }?.let { RemoteEntry(it.name, it.remotePath, it.remotePath, false, it.size, it.ext, it.sourceId, it.sourceName) }
            },
            buildSynthetic = { rp, title ->
                val full = joinRemote(normalizeRemote(src.remotePath), rp.trimStart('/'))
                RemoteEntry(title ?: rp.substringAfterLast('/'), rp, full, false, null, extOf(rp), src.id, src.label())
            }
        ).filter { it.isPlayable() }
        if (tracksResolved.isEmpty()) { setStatus(strings.s_playlistNoSongs); return }
        queueEntries = tracksResolved
        queueIndex = 0
        playbackSource = "remote"
        val items = tracksResolved.map { PlaybackService.mediaItemFor(it, config.sourceById(it.sourceId) ?: src, webdav) }
        val c = controller
        if (c == null) {
            pendingPlay = PendingPlay.Items(items, 0)
            PlayerState._state.value = PlayerState._state.value.copy(title = tracksResolved[0].name, subtitle = tracksResolved[0].remotePath)
            setStatus(strings.s_connectingPlayer)
            scope.launch { connectController() }
            tab = Tab.PLAY
            return
        }
        c.setMediaItems(items, 0, 0L); c.prepare(); c.play()
        PlayerState._state.value = PlayerState._state.value.copy(title = tracksResolved[0].name, subtitle = tracksResolved[0].remotePath)
        tab = Tab.PLAY
    }

    suspend fun playPlaylistLocal(t: LocalTrackEntity) {
        val file = downloads.resolveTrackFile(t) ?: throw IllegalStateException("Sin fichero local para la lista")
        val text = file.readText()
        val entry = RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName)
        val src = config.sourceById(t.sourceId)
        val resolved = resolvePlaylist(entry, text,
            byRemotePath = { null },
            localByRemotePath = { rp ->
                tracks.firstOrNull { it.remotePath == rp }?.let { RemoteEntry(it.name, it.remotePath, it.remotePath, false, it.size, it.ext, it.sourceId, it.sourceName) }
            },
            buildSynthetic = { rp, title ->
                if (src != null) RemoteEntry(title ?: rp.substringAfterLast('/'), rp, rp, false, null, extOf(rp), src.id, src.label()) else null
            }
        )
        val locals = resolved.filter { r -> tracks.any { it.remotePath == r.remotePath } }
        if (locals.isNotEmpty()) {
            playLocalList(locals.mapNotNull { r -> tracks.firstOrNull { it.remotePath == r.remotePath } }, 0)
        } else if (resolved.isNotEmpty() && src != null) {
            queueEntries = resolved; queueIndex = 0; playbackSource = "remote"
            val items = resolved.map { PlaybackService.mediaItemFor(it, src, webdav) }
            val c = controller
            if (c != null) c.apply { setMediaItems(items, 0, 0L); prepare(); play() }
            else {
                pendingPlay = PendingPlay.Items(items, 0)
                setStatus(strings.s_connectingPlayer)
                scope.launch { connectController() }
            }
            tab = Tab.PLAY
        }
    }

    private suspend fun fetchPlaylistText(entry: RemoteEntry): String {
        val src = config.sourceById(entry.sourceId) ?: config.activeSource()
            ?: throw IllegalStateException("Sin fuente")
        return when (src.protocol) {
            Protocol.WEBDAV -> {
                val tmp = File(appCtx.cacheDir, "pl-" + UUID.randomUUID().toString().take(6) + ".m3u")
                webdav.downloadToFile(src, entry.fullPath.ifBlank { entry.remotePath }, tmp)
                tmp.readText().also { tmp.delete() }
            }
            Protocol.SFTP -> com.dwerbam.pixeltape.sftp.SftpClient(src).readText(entry.remotePath)
        }
    }

    fun localIdForEntry(e: RemoteEntry): String {
        val src = config.sourceById(e.sourceId) ?: config.activeSource()
        val base = src?.id ?: ""
        val id = "$base|${e.remotePath}"
        if (tracks.any { it.id == id }) return id
        val legacy = (if (src != null && src.protocol == Protocol.SFTP) src.bridgeUrl else src?.url ?: "") + "|" + e.remotePath
        return if (tracks.any { it.id == legacy }) legacy else id
    }

    fun openEntry(e: RemoteEntry) {
        if (e.isDir) scope.launch { navigate(e.remotePath) }
        else if (e.isImage()) scope.launch { openCover(e) }
        else if (e.isPlaylist()) scope.launch { runCatching { playPlaylist(e) }.onFailure { setStatus("⚠ " + it.message) } }
        else if (e.isAudio()) playRemote(e)
        else setStatus(strings.s_unsupportedFormatPrefix + e.ext)
    }

    var coverViewer by mutableStateOf<RemoteEntry?>(null)
    var coverBitmap by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var coverLoading by mutableStateOf(false)

    fun openCover(e: RemoteEntry) {
        coverViewer = e
        scopeLaunch {
            coverLoading = true
            try {
                val bytes = fetchEntryBytes(e)
                coverBitmap = decodeBitmap(bytes, 1400)
                if (coverBitmap == null) setStatus("⚠ " + e.name)
            } catch (ex: Exception) {
                setStatus("⚠ " + (ex.message ?: e.name))
            } finally { coverLoading = false }
        }
    }

    fun closeCover() {
        coverViewer = null
        coverBitmap = null
    }

    fun coverViewerEntryAtTop(): RemoteEntry? {
        if (browsingPath.isBlank() || browsingPath == "/") return null
        val imgs = entries.filter { it.isImage() }
        if (imgs.isEmpty()) return null
        fun rank(e: RemoteEntry): Int {
            val n = e.name.lowercase()
            return when {
                n == "folder.${e.ext}" || n == "cover.${e.ext}" || n == "front.${e.ext}" -> 0
                n.startsWith("folder.") || n.startsWith("cover.") || n.startsWith("front.") -> 1
                else -> 2
            }
        }
        return imgs.minByOrNull { rank(it) }
    }

    var exploreTopCover by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var exploreTopCoverKey by mutableStateOf("")

    fun loadExploreTopCover() {
        val entry = coverViewerEntryAtTop() ?: run {
            exploreTopCover = null; exploreTopCoverKey = ""; return
        }
        val key = entry.sourceId + "|" + entry.remotePath
        if (key == exploreTopCoverKey && exploreTopCover != null) return
        exploreTopCoverKey = key
        scopeLaunch {
            runCatching { decodeBitmap(fetchEntryBytes(entry), 900) }
                .onSuccess { bmp -> if (exploreTopCoverKey == key) exploreTopCover = bmp }
                .onFailure { if (exploreTopCoverKey == key) exploreTopCover = null }
        }
    }

    suspend fun fetchCoverBytesForPlay(entry: RemoteEntry): ByteArray = fetchEntryBytes(entry)

    private suspend fun fetchEntryBytes(entry: RemoteEntry): ByteArray = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val local = tracks.firstOrNull { it.id == localIdForEntry(entry) }
        if (local != null) {
            val f = downloads.resolveTrackFile(local)
            if (f != null) return@withContext f.readBytes()
            val saf = resolveSafUriCached(local)
            if (saf != null) {
                appCtx.contentResolver.openInputStream(saf)?.use { return@withContext it.readBytes() }
            }
        }
        val src = config.sourceById(entry.sourceId) ?: config.activeSource()
            ?: throw IllegalStateException(strings.s_noSources)
        when (src.protocol) {
            Protocol.WEBDAV -> {
                val tmp = File(appCtx.cacheDir, "cover-" + kotlin.random.Random.nextInt(1_000_000) + "." + entry.ext.ifBlank { "jpg" })
                try {
                    webdav.downloadToFile(src, entry.fullPath.ifBlank { entry.remotePath }, tmp)
                    tmp.readBytes()
                } finally { runCatching { tmp.delete() } }
            }
            Protocol.SFTP -> com.dwerbam.pixeltape.sftp.SftpClient(src).readBytes(entry.remotePath)
        }
    }

    /**
     * Portada para una entrada concreta de la cola: misma fuente, carpeta exacta
     * (o padre) y nombre de portada primero. Nunca usa imágenes de otra fuente
     * ni el listado de otra carpeta (bug: salía la portada del álbum anterior).
     */
    fun coverEntryForEntry(entry: RemoteEntry): RemoteEntry? {
        val folder = entry.remotePath.substringBeforeLast('/')
        val parent = folder.substringBeforeLast('/')
        val stem = entry.name.substringBeforeLast('.', "").lowercase()
        fun isCoverName(n: String, ext: String): Boolean {
            val ln = n.lowercase()
            return ln == "folder.${ext.lowercase()}" || ln == "cover.${ext.lowercase()}" || ln == "front.${ext.lowercase()}" ||
                ln.substringBeforeLast('.') == stem
        }
        fun inDir(p: String, dir: String): Boolean = p.substringBeforeLast('/') == dir
        // 1) Listado actual de EXPLORAR, SOLO de la misma fuente y carpeta exacta/padre.
        val scoped = entries.filter { it.isImage() && it.sourceId == entry.sourceId }
        scoped.firstOrNull { inDir(it.remotePath, folder) && isCoverName(it.name, it.ext) }?.let { return it }
        if (parent.isNotBlank()) scoped.firstOrNull { inDir(it.remotePath, parent) && isCoverName(it.name, it.ext) }?.let { return it }
        scoped.firstOrNull { inDir(it.remotePath, folder) }?.let { return it }
        if (parent.isNotBlank()) scoped.firstOrNull { inDir(it.remotePath, parent) }?.let { return it }
        // 2) LOCAL: misma fuente y carpeta exacta/padre, nombre de portada primero.
        val localImgs = tracks.filter {
            it.ext.lowercase() in IMAGE_EXTS && it.sourceId == entry.sourceId
        }
        val localCoverNullable = localImgs.firstOrNull { inDir(it.remotePath, folder) && isCoverName(it.name, it.ext) }
            ?: if (parent.isNotBlank()) localImgs.firstOrNull { inDir(it.remotePath, parent) && isCoverName(it.name, it.ext) } else null
            ?: localImgs.firstOrNull { inDir(it.remotePath, folder) }
            ?: if (parent.isNotBlank()) localImgs.firstOrNull { inDir(it.remotePath, parent) } else null
        val localCover = localCoverNullable ?: return null
        return RemoteEntry(localCover.name, localCover.remotePath, localCover.remotePath, false, localCover.size, localCover.ext, localCover.sourceId, localCover.sourceName)
    }

    fun coverEntryFor(path: String, sourceId: String?): RemoteEntry? {
        val clean = (path.removePrefix("💾 ").trim())
        if (clean.isBlank() || clean == strings.s_noCassette) return null
        val folder = clean.substringBeforeLast('/', "")
        val parent = folder.substringBeforeLast('/', "")
        val stem = clean.substringAfterLast('/').substringBeforeLast('.', "")
        // Coincidencia EXACTA de carpeta (incl. raíz ""): "" NO significa "cualquier carpeta".
        // (Antes, padre="" devolvía la primera imagen del listado actual: el álbum anterior.)
        fun matchesFolder(e: RemoteEntry, dir: String): Boolean =
            e.remotePath.substringBeforeLast('/') == dir
        fun isCoverName(e: RemoteEntry): Boolean {
            val n = e.name.lowercase()
            return n == "folder.${e.ext}" || n == "cover.${e.ext}" || n == "front.${e.ext}" ||
                n.substringBeforeLast('.') == stem.lowercase()
        }
        val scoped = entries.filter { e ->
            e.isImage() && (sourceId == null || e.sourceId == sourceId)
        }
        // Nombre de portada primero (carpeta, luego padre); cualquier imagen después.
        scoped.firstOrNull { e -> matchesFolder(e, folder) && isCoverName(e) }?.let { return it }
        if (parent.isNotBlank()) scoped.firstOrNull { e -> matchesFolder(e, parent) && isCoverName(e) }?.let { return it }
        scoped.firstOrNull { e -> matchesFolder(e, folder) }?.let { return it }
        if (parent.isNotBlank()) scoped.firstOrNull { e -> matchesFolder(e, parent) }?.let { return it }
        // Portada conocida por ruta en LOCAL (sin estar en la lista actual), de la fuente pedida si la hay.
        fun isCoverTrack(t: LocalTrackEntity): Boolean {
            val n = t.name.lowercase()
            return n == "folder.${t.ext.lowercase()}" || n == "cover.${t.ext.lowercase()}" || n == "front.${t.ext.lowercase()}" ||
                n.substringBeforeLast('.') == stem.lowercase()
        }
        val localImgs = tracks.filter { t ->
            t.ext.lowercase() in IMAGE_EXTS && (sourceId == null || t.sourceId == sourceId)
        }
        val localCoverNullable = localImgs.firstOrNull { it.remotePath.substringBeforeLast('/') == folder && isCoverTrack(it) }
            ?: if (parent.isNotBlank()) localImgs.firstOrNull { it.remotePath.substringBeforeLast('/') == parent && isCoverTrack(it) } else null
            ?: localImgs.firstOrNull { it.remotePath.substringBeforeLast('/') == folder }
            ?: if (parent.isNotBlank()) localImgs.firstOrNull { it.remotePath.substringBeforeLast('/') == parent } else null
        val localCover = localCoverNullable ?: return null
        return RemoteEntry(localCover.name, localCover.remotePath, localCover.remotePath, false, localCover.size, localCover.ext, localCover.sourceId, localCover.sourceName)
    }

    suspend fun findCoverEntryForPlay(path: String): RemoteEntry? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        coverEntryFor(path, null)?.let { return@withContext it }
        val clean = path.removePrefix("💾 ").trim()
        if (clean.isBlank() || clean == strings.s_noCassette) return@withContext null
        val folder = clean.substringBeforeLast('/', "")
        val parent = folder.substringBeforeLast('/', "")
        val grandparent = parent.substringBeforeLast('/', "")
        val stem = clean.substringAfterLast('/').substringBeforeLast('.', "").lowercase()
        fun isCoverNamed(e: RemoteEntry): Boolean {
            val n = e.name.lowercase()
            return n.startsWith("folder.") || n.startsWith("cover.") || n.startsWith("front.") ||
                (n.substringBeforeLast('.') == stem && stem.isNotBlank())
        }
        if (folder.isBlank()) return@withContext null
        // Fuente dueña de la pista si está en la cola actual; si no, la activa.
        val queueEntry = (queueEntries + localQueueEntries).firstOrNull { it.remotePath == clean }
        val src = queueEntry?.let { config.sourceById(it.sourceId) } ?: config.activeSource() ?: return@withContext null
        for (dir in listOf(folder, parent, grandparent)) {
            if (dir.isBlank()) continue
            val cacheKey = src.id + "|" + dir
            // Reutiliza el listado ya cargado en EXPLORAR cuando coincide la carpeta.
            val currentDir = browsingPath.trimEnd('/').ifBlank { "/" }
            val listed = if (dir == currentDir) {
                entries.filter { it.remotePath.substringBeforeLast('/') == dir }
            } else {
                coverListCache[cacheKey] ?: runCatching { listSource(src, dir) }.getOrNull()?.also {
                    coverListCache[cacheKey] = it
                }
            } ?: continue
            val imgs = listed.filter { it.isImage() }
            // Nombre de portada primero; cualquier imagen de ESTA carpeta después (nunca de otra).
            (imgs.firstOrNull { isCoverNamed(it) } ?: imgs.firstOrNull())?.let { img ->
                return@withContext img.copy(sourceId = src.id, sourceName = src.label())
            }
        }
        return@withContext null
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
        syncPlayState()
        saveSession()
    }
    fun nextTrack(manual: Boolean = true) {
        val c = controller ?: return
        if (upNextEntries.isNotEmpty()) {
            if (shuffle && upNextEntries.size > 1) {
                var n = queueIndex; while (n == queueIndex) n = upNextEntries.indices.random()
                jumpToQueueIndex(n)
            } else if (c.hasNextMediaItem()) c.seekToNextMediaItem()
            else if (repeat == 1 || manual) c.seekTo(0, 0)
            else c.pause()
        } else if (playbackSource == "local") {
            if (localQueueEntries.isNotEmpty()) {
                localIndex = if (shuffle && localQueueEntries.size > 1) {
                    var n = localIndex; while (n == localIndex) n = (localQueueEntries.indices).random(); n
                } else {
                    val n = localIndex + 1
                    if (n >= localQueueEntries.size) { if (repeat == 1 || manual) 0 else { c.pause(); return } } else n
                }
                playCurrentLocal()
            }
        } else {
            if (c.hasNextMediaItem()) c.seekToNextMediaItem() else if (repeat == 1 || manual) c.seekTo(c.currentMediaItemIndex, 0)
        }
        syncPlayState()
    }
    fun prevTrack() {
        val c = controller ?: return
        if (upNextEntries.isNotEmpty() && c.hasPreviousMediaItem()) c.seekToPreviousMediaItem()
        else if (playbackSource == "local" && localQueueEntries.isNotEmpty()) {
            localIndex = if (localIndex - 1 < 0) localQueueEntries.lastIndex else localIndex - 1
            playCurrentLocal()
        } else if (c.hasPreviousMediaItem()) c.seekToPreviousMediaItem()
        syncPlayState()
    }
    fun seekTo(frac: Float) {
        val c = controller ?: return
        val d = c.duration
        if (d > 0) c.seekTo((frac * d).toLong())
        saveSession()
    }
    fun seekToChapter(startSec: Double) {
        val c = controller ?: return
        c.seekTo((startSec * 1000).toLong().coerceAtLeast(0L))
        saveSession()
        syncPlayState()
    }
    /** Salto relativo ± segundos, limitado a [0, duración]. */
    fun seekBySeconds(deltaSec: Long) {
        val c = controller ?: return
        val d = c.duration
        val cur = c.currentPosition
        if (d > 0) {
            c.seekTo((cur + deltaSec * 1000L).coerceIn(0L, d))
        } else if (cur + deltaSec * 1000L > 0) {
            c.seekTo((cur + deltaSec * 1000L).coerceAtLeast(0L))
        }
        saveSession()
        syncPlayState()
    }

    fun enqueueTrack(e: RemoteEntry) {
        scope.launch {
            runCatching { downloads.enqueueEntry(e) }
                .onSuccess { job -> if (job == null) setStatus(strings.s_alreadyQueued) }
                .onFailure { setStatus("⚠ " + it.message) }
        }
    }

    fun enqueueLocalTrack(t: LocalTrackEntity) {
        val entry = RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName)
        scope.launch {
            runCatching { downloads.enqueueEntry(entry) }
                .onSuccess { job -> if (job == null) setStatus(strings.s_alreadyQueued) }
                .onFailure { setStatus("⚠ " + it.message) }
        }
    }
    fun enqueueFolder(e: RemoteEntry) {
        // IO: el listado WebDAV no puede correr en Main.
        ioScope.launch {
            runCatching { downloads.enqueueFolder(e) { src, p -> listSource(src, p) } }
                .onFailure {
                    android.util.Log.w("PixelTapeDl", "enqueueFolder ${e.name} falló", it)
                    scope.launch { setStatus("⚠ " + (it.message ?: strings.s_folderDownloadFailed)) }
                }
                .onSuccess { added ->
                    scope.launch {
                        setStatus(if (added) strings.s_albumQueuedPrefix + e.name else strings.s_alreadyQueued)
                    }
                }
        }
    }

    fun pendingCount(): Int {
        val liveJobs = jobs.filter { it.status == "queued" || it.status == "running" || it.status == "paused" }.map { it.id }.toSet()
        return items.count { it.jobId in liveJobs && (it.status == "queued" || it.status == "running") }
    }
}

@Composable
fun PixelTapeApp(vm: AppViewModel) {
    val context = LocalContext.current
    var showCertDialog by remember { mutableStateOf(false) }
    LaunchedEffect(vm.certChallenge) { showCertDialog = vm.certChallenge != null }

    if (showCertDialog && vm.certChallenge != null) {
        val ch = vm.certChallenge!!
        AlertDialog(
            onDismissRequest = { vm.certChallenge = null; showCertDialog = false },
            title = { Text(vm.strings.s_certTitle, fontFamily = FontFamily.Monospace, color = PixelYellow) },
            text = {
                Text(
                    "${vm.strings.s_host}: ${ch.host}\n${vm.strings.s_subject}: ${ch.subject}\n${vm.strings.s_issuer}: ${ch.issuer}\n${vm.strings.s_expires}: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", langLocale(vm.lang)).format(java.util.Date(ch.notAfterMillis))}\nSHA-256: ${ch.sha256.take(16)}…${ch.sha256.takeLast(8)}\n\n${vm.strings.s_certBody}",
                    fontFamily = FontFamily.Monospace, fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.acceptCertRetry(); showCertDialog = false }) { Text(vm.strings.s_trust, color = PixelGreen, fontFamily = FontFamily.Monospace) }
            },
            dismissButton = {
                TextButton(onClick = { vm.certChallenge = null; showCertDialog = false }) { Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace) }
            },
            containerColor = PixelPanel
        )
    }

    vm.playScopePrompt?.let { req ->
        AlertDialog(
            onDismissRequest = { vm.dismissPlayScope() },
            containerColor = PixelPanel,
            title = { Text(vm.strings.s_playScopeTitle, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 14.sp) },
            text = {
                Column {
                    Text(
                        displayTitle(req.title),
                        color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    PixelButton(vm.strings.s_playOnlySong, { vm.confirmPlayScope(false) }, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    PixelButton(
                        vm.strings.s_playWholeAlbum + " · " + req.albumCount,
                        { vm.confirmPlayScope(true) },
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        color = PixelMagenta
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { vm.dismissPlayScope() }) {
                    Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }

    vm.coverViewer?.let { cover ->
        AlertDialog(
            onDismissRequest = { vm.closeCover() },
            containerColor = PixelPanel,
            title = {
                Text(
                    cover.name,
                    color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (vm.coverLoading) {
                        CircularProgressIndicator(color = PixelCyan, modifier = Modifier.size(36.dp))
                    } else if (vm.coverBitmap != null) {
                        CoverImage(
                            bitmap = vm.coverBitmap,
                            contentDescription = vm.strings.s_viewCover,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).border(2.dp, PixelCyan)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        cover.remotePath,
                        color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.closeCover() }) {
                    Text(vm.strings.s_close, color = PixelCyan, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }

    Scaffold(
        containerColor = PixelBg,
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(Color(0xFF12041F))) {
                val psMini by PlayerState.state.collectAsState()
                val miniAccent = if (psMini.accentArgb != 0) Color(psMini.accentArgb) else PixelCyan
                val showMini = vm.tab != Tab.PLAY && vm.upNextEntries.isNotEmpty() &&
                    psMini.subtitle.isNotBlank() && !psMini.subtitle.contains(vm.strings.s_noCassette)
                AnimatedVisibility(
                    visible = showMini,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 }
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PixelFrame(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), border = miniAccent) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LedDot(on = psMini.isPlaying, size = 10.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(
                                    Modifier.weight(1f).clickable { vm.tab = Tab.PLAY }.padding(vertical = 4.dp)
                                ) {
                                    TickerText(
                                        displayTitle(psMini.title),
                                        color = PixelGreen, fontSize = 13.sp
                                    )
                                    TickerText(
                                        displayTitle(psMini.subtitle),
                                        color = PixelMuted, fontSize = 10.sp
                                    )
                                }
                                IconButton(
                                    onClick = { vm.togglePlayPause() },
                                    modifier = Modifier.padding(start = 4.dp).size(48.dp)
                                        .background(PixelMagenta).border(2.dp, Color.Black)
                                ) {
                                    Icon(
                                        if (psMini.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (psMini.isPlaying) vm.strings.s_pauseBtn else vm.strings.s_playNow,
                                        tint = Color.Black,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { vm.nextTrack(true) },
                                    modifier = Modifier.padding(start = 6.dp).size(48.dp)
                                        .background(PixelCyan).border(2.dp, Color.Black)
                                ) {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = vm.strings.s_playNext,
                                        tint = Color.Black,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (psMini.durationMs > 0) (psMini.positionMs.toFloat() / psMini.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp),
                                color = miniAccent, trackColor = Color(0xFF0A0518)
                            )
                        }
                    }
                }
            NavigationBar(containerColor = Color(0xFF12041F)) {
                val pending = vm.pendingCount()
                NavigationBarItem(
                    selected = vm.tab == Tab.PLAY,
                    onClick = { vm.tab = Tab.PLAY },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = vm.strings.s_tabPlay) },
                    label = { Text(vm.strings.s_tabPlay, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = PixelYellow, selectedTextColor = PixelYellow, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = vm.tab == Tab.EXPLORE,
                    onClick = { vm.tab = Tab.EXPLORE },
                    icon = { Icon(Icons.Filled.Folder, contentDescription = vm.strings.s_tabExplore) },
                    label = { Text(vm.strings.s_tabExplore, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = vm.tab == Tab.LOCAL,
                    onClick = { vm.tab = Tab.LOCAL },
                    icon = {
                        BadgedBox(badge = {
                            if (pending > 0) Badge(containerColor = PixelCyan) { Text("$pending", color = Color.Black) }
                            else if (vm.tracks.isNotEmpty()) Badge(containerColor = PixelMagenta) { Text("${vm.tracks.size}", color = Color.White) }
                        }) { Icon(Icons.Filled.Storage, contentDescription = vm.strings.s_tabLocal) }
                    },
                    label = { Text(vm.strings.s_tabLocal, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = vm.tab == Tab.PODCASTS,
                    onClick = { vm.tab = Tab.PODCASTS; vm.refreshPodcastsOnOpen() },
                    icon = {
                        BadgedBox(badge = {
                            val newCount = vm.podcastEpisodesByFeed.values.sumOf { eps -> eps.count { it.isNew } }
                            if (newCount > 0) Badge(containerColor = PixelMagenta) { Text("$newCount", color = Color.White) }
                        }) { Icon(Icons.Filled.Podcasts, contentDescription = vm.strings.s_tabPodcasts) }
                    },
                    label = { Text(vm.strings.s_tabPodcasts, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = vm.tab == Tab.SETTINGS,
                    onClick = { vm.tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = vm.strings.s_tabSettings) },
                    label = { Text(vm.strings.s_tabSettings, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                )
            }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(PixelBg)) {
            // Cabecera fija: título y acciones fuera del scroll.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (tabTitle, tabColor) = when (vm.tab) {
                        Tab.PLAY -> vm.strings.s_appName to PixelYellow
                        Tab.EXPLORE -> vm.strings.s_tabExplore to PixelCyan
                        Tab.LOCAL -> vm.strings.s_tabLocal to PixelCyan
                        Tab.PODCASTS -> vm.strings.s_tabPodcasts to PixelCyan
                        Tab.SETTINGS -> vm.strings.s_tabSettings to PixelYellow
                    }
                    Text(tabTitle, color = tabColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    if (vm.tab == Tab.LOCAL) {
                        Text(
                            vm.strings.fmtSongs(vm.tracks.size, fmtSize(vm.tracks.sumOf { it.size })),
                            color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    when (vm.tab) {
                        Tab.EXPLORE -> {
                            if (vm.isLoading) CircularProgressIndicator(Modifier.size(16.dp), color = PixelYellow, strokeWidth = 2.dp)
                            var exploreSortOpen by remember { mutableStateOf(false) }
                            IconButton(
                                onClick = { exploreSortOpen = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Sort,
                                    contentDescription = vm.strings.s_sort,
                                    tint = if (vm.exploreSort != ListSort.NAME || vm.exploreSortDesc || vm.exploreType != "ALL") PixelYellow else PixelCyan
                                )
                            }
                            if (exploreSortOpen) {
                                SortFilterDialog(vm, isExplore = true, showDate = false) { exploreSortOpen = false }
                            }
                            IconButton(
                                onClick = { val up = vm.browsingPath.substringBeforeLast('/', "").ifBlank { "/" }; vm.scopeLaunch { vm.navigate(up) } },
                                modifier = Modifier.size(36.dp)
                            ) { Icon(Icons.Filled.ArrowUpward, contentDescription = vm.strings.s_up, tint = PixelCyan) }
                            IconButton(
                                onClick = { vm.scopeLaunch { vm.navigate(vm.browsingPath) } },
                                modifier = Modifier.size(36.dp)
                            ) { Icon(Icons.Filled.Refresh, contentDescription = vm.strings.s_refresh, tint = PixelCyan) }
                            IconButton(
                                onClick = {
                                    if (vm.exploreSearchOpen) { vm.filter = ""; vm.exploreSearchOpen = false }
                                    else vm.exploreSearchOpen = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (vm.exploreSearchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                    contentDescription = if (vm.exploreSearchOpen) vm.strings.s_closeSearch else vm.strings.s_searchInExplore,
                                    tint = if (vm.exploreSearchOpen || vm.filter.isNotBlank()) PixelYellow else PixelCyan
                                )
                            }
                        }
                        Tab.LOCAL -> {
                            var localSortOpen by remember { mutableStateOf(false) }
                            IconButton(
                                onClick = { localSortOpen = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Sort,
                                    contentDescription = vm.strings.s_sort,
                                    tint = if (vm.localSort != ListSort.NAME || vm.localSortDesc || vm.localType != "ALL") PixelYellow else PixelCyan
                                )
                            }
                            if (localSortOpen) {
                                SortFilterDialog(vm, isExplore = false, showDate = true) { localSortOpen = false }
                            }
                            IconButton(
                                onClick = {
                                    if (vm.localSearchOpen) { vm.localFilter = ""; vm.localSearchOpen = false }
                                    else vm.localSearchOpen = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (vm.localSearchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                    contentDescription = if (vm.localSearchOpen) vm.strings.s_closeSearch else vm.strings.s_searchInLocal,
                                    tint = if (vm.localSearchOpen || vm.localFilter.isNotBlank()) PixelYellow else PixelCyan
                                )
                            }
                        }
                        Tab.PODCASTS -> {
                            if (vm.podcastRefreshing) CircularProgressIndicator(Modifier.size(16.dp), color = PixelYellow, strokeWidth = 2.dp)
                            IconButton(
                                onClick = { vm.podcastSearchOpen = !vm.podcastSearchOpen },
                                modifier = Modifier.size(36.dp)
                            ) { Icon(Icons.Filled.Search, contentDescription = vm.strings.s_podcastSearch, tint = if (vm.podcastSearchOpen) PixelYellow else PixelCyan) }
                            IconButton(
                                onClick = { vm.refreshAllPodcastFeeds() },
                                modifier = Modifier.size(36.dp)
                            ) { Icon(Icons.Filled.Refresh, contentDescription = vm.strings.s_podcastRefresh, tint = PixelCyan) }
                            IconButton(
                                onClick = { vm.podcastShowAddFeed = true },
                                modifier = Modifier.size(36.dp)
                            ) { Icon(Icons.Filled.Add, contentDescription = vm.strings.s_podcastAddFeed, tint = PixelYellow) }
                        }
                        Tab.SETTINGS -> {
                            LedDot(on = true, size = 10.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(vm.strings.s_online, color = PixelGreen, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        }
                        Tab.PLAY -> {
                            val psHeader by PlayerState.state.collectAsState()
                            val hasCover = vm.deckCoverMode || psHeader.hasCover
                            if (hasCover) {
                                Box(
                                    Modifier.background(if (vm.deckCoverMode) PixelYellow else PixelCyan)
                                        .border(2.dp, Color.Black)
                                        .clickable { vm.deckCoverMode = !vm.deckCoverMode }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (vm.deckCoverMode) vm.strings.s_deckCassette else vm.strings.s_deckCover,
                                        color = Color.Black,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                LedDot(on = true, size = 10.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(vm.strings.s_online, color = PixelGreen, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = Color(0xFF2B1260))
            if (vm.statusMsg.isNotBlank()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Text(vm.statusMsg, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = ContentMaxWidth).padding(horizontal = 14.dp))
                }
            }
            AnimatedContent(
                targetState = vm.tab,
                transitionSpec = {
                    if (targetState == Tab.EXPLORE && initialState == Tab.SETTINGS) {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 12 })
                    } else {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 12 })
                    }
                },
                label = "tab"
            ) { tab ->
                when (tab) {
                    Tab.PLAY -> PlayScreen(vm)
                    Tab.EXPLORE -> ExploreScreen(vm)
                    Tab.LOCAL -> LocalScreen(vm)
                    Tab.PODCASTS -> PodcastsScreen(vm)
                    Tab.SETTINGS -> SettingsScreen(vm)
                }
            }
            val pending = vm.pendingCount()
            val activeJob = vm.jobs.firstOrNull { it.status == "running" || it.status == "queued" }
            val activeJobItems = remember(vm.items, activeJob?.id) {
                if (activeJob == null) emptyList() else vm.items.filter { it.jobId == activeJob.id }
            }
            AnimatedVisibility(
                visible = pending > 0 && activeJob != null,
                enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 }
            ) {
                if (activeJob != null) {
                    val jobItems = activeJobItems
                    val done = jobItems.count { it.status == "done" }
                    val active = jobItems.firstOrNull { it.status == "running" }
                    val totB = jobItems.sumOf { it.size ?: 0L }
                    val gotB = jobItems.sumOf { if (it.status == "done") (it.size ?: 0L) else it.received }
                    val pct = if (totB > 0) (gotB * 100 / totB).toInt() else if (jobItems.isNotEmpty()) done * 100 / jobItems.size else 0
                    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                        PixelFrame(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(), border = PixelCyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("⬇ $done/${jobItems.size} · ${active?.name ?: activeJob.label}", color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = { vm.scopeLaunch { vm.downloads.pauseJob(activeJob.id) } }) { Text("❚❚", color = PixelCyan) }
                                TextButton(onClick = { vm.scopeLaunch { vm.downloads.cancelJob(activeJob.id) } }) { Text("✖", color = PixelMagenta) }
                            }
                            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp), color = PixelMagenta, trackColor = Color(0xFF0A0518))
                        }
                    }
                }
            }
        }
    }
}

fun AppViewModel.scopeLaunch(block: suspend () -> Unit) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch { block() }
}

/** Diálogo ⇅ de ordenación + filtro por tipo (compartido EXPLORAR/LOCAL). */
@Composable
fun SortFilterDialog(
    vm: AppViewModel,
    isExplore: Boolean,
    showDate: Boolean,
    onDismiss: () -> Unit
) {
    val sort = if (isExplore) vm.exploreSort else vm.localSort
    val desc = if (isExplore) vm.exploreSortDesc else vm.localSortDesc
    val type = if (isExplore) vm.exploreType else vm.localType
    fun apply(s: ListSort, d: Boolean, t: String) {
        if (isExplore) { vm.exploreSort = s; vm.exploreSortDesc = d; vm.exploreType = t; vm.saveExploreListPrefs() }
        else { vm.localSort = s; vm.localSortDesc = d; vm.localType = t; vm.saveLocalListPrefs() }
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PixelPanel,
        title = { Text(vm.strings.s_sort, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
        text = {
            Column {
                val sortOptions = listOf(
                    ListSort.NAME to vm.strings.s_sortName,
                    ListSort.SIZE to vm.strings.s_sortSize
                ) + if (showDate) listOf(ListSort.DATE to vm.strings.s_sortDate) else emptyList()
                for ((s, label) in sortOptions) {
                    PixelButton(
                        (if (sort == s) "✓ " else "") + label,
                        { apply(s, desc, type) },
                        Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        color = if (sort == s) PixelYellow else PixelCyan,
                        fontSize = 12
                    )
                }
                Spacer(Modifier.height(4.dp))
                PixelButton(
                    if (desc) vm.strings.s_sortDesc else vm.strings.s_sortAsc,
                    { apply(sort, !desc, type) },
                    Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    color = PixelCyan,
                    fontSize = 12
                )
                Spacer(Modifier.height(4.dp))
                val typeOptions = listOf(
                    "ALL" to vm.strings.s_filterAll,
                    "AUDIO" to vm.strings.s_filterAudio,
                    "FOLDERS" to vm.strings.s_filterFolders,
                    "IMAGES" to vm.strings.s_filterImages,
                    "LISTS" to vm.strings.s_filterLists
                )
                for ((t, label) in typeOptions) {
                    PixelButton(
                        (if (type == t) "✓ " else "") + label,
                        { apply(sort, desc, t) },
                        Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        color = if (type == t) PixelYellow else PixelCyan,
                        fontSize = 12
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayScreen(vm: AppViewModel) {
    val ps by PlayerState.state.collectAsState()
    var sliderPos by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var playCover by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var playCoverKey by remember { mutableStateOf("") }
    var playCoverEntry by remember { mutableStateOf<RemoteEntry?>(null) }
    var deckMode by remember { mutableStateOf("cassette") }
    val showBigCover = (deckMode == "cover" || vm.deckCoverMode) && playCover != null
    LaunchedEffect(ps.subtitle) {
        val key = ps.subtitle
        playCoverKey = key
        playCover = null
        playCoverEntry = null
        PlayerState.publishHasCover(false)
        if (key.isBlank() || key.contains(vm.strings.s_noCassette)) return@LaunchedEffect
        // Tema actual de la cola según el subtítulo: su fuente manda (sin cruzar a otra fuente).
        val cleanKey = key.removePrefix("💾 ").trim()
        val curEntry = vm.upNextEntries.firstOrNull { it.remotePath == cleanKey }
        val entry = (curEntry?.let { vm.coverEntryForEntry(it) }
            ?: vm.coverEntryFor(key, curEntry?.sourceId)
            ?: curEntry?.let { vm.findCoverEntryForPlay(it.remotePath) }
            ?: vm.findCoverEntryForPlay(key)) ?: return@LaunchedEffect
        playCoverEntry = entry
        runCatching {
            val bytes = vm.fetchCoverBytesForPlay(entry)
            // Solo se muestra si sigue siendo el tema actual (evita portada de otro tema tras un salto rápido).
            if (playCoverKey == key && ps.subtitle == key) {
                val bmp = decodeBitmap(bytes, 512)
                playCover = bmp
                PlayerState.publishHasCover(bmp != null)
                if (bmp != null) {
                    val accent = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        dominantAccentColor(bmp)
                    }
                    if (accent != null) {
                        PlayerState.publishAccent(android.graphics.Color.argb(255, (accent.red * 255).toInt(), (accent.green * 255).toInt(), (accent.blue * 255).toInt()))
                    }
                }
            }
        }
    }
    LaunchedEffect(ps.positionMs, ps.durationMs) {
        if (!dragging && ps.durationMs > 0) sliderPos = ps.positionMs.toFloat() / ps.durationMs.toFloat()
    }
    val albumIdentity = remember(albumKeyOf(ps.subtitle, ps.title)) { cassetteIdentityFor(albumKeyOf(ps.subtitle, ps.title)) }
    val accentColor = if (ps.accentArgb != 0) Color(ps.accentArgb) else albumIdentity.accent
    LazyColumn(
        Modifier.fillMaxSize(),
        state = vm.playListState,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    ) {
        item(key = "play:deck") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PixelFrame(Modifier.fillMaxWidth(), border = accentColor) {
                if (playCover != null) {
                    if (showBigCover) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CoverImage(
                                bitmap = playCover,
                                contentDescription = vm.strings.s_viewCover,
                                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(0.92f).aspectRatio(1f).border(2.dp, accentColor)
                                    .clickable { playCoverEntry?.let { vm.openCover(it) } }
                            )
                        }
                    } else {
                        CassetteView(
                            title = ps.title,
                            playing = ps.isPlaying,
                            progress = if (ps.durationMs > 0) ps.positionMs.toFloat() / ps.durationMs.toFloat() else 0.08f,
                            albumKey = albumKeyOf(ps.subtitle, ps.title),
                            modifier = Modifier.fillMaxWidth(),
                            cover = playCover
                        )
                    }
                } else {
                    CassetteView(
                        title = ps.title,
                        playing = ps.isPlaying,
                        progress = if (ps.durationMs > 0) ps.positionMs.toFloat() / ps.durationMs.toFloat() else 0.08f,
                        albumKey = albumKeyOf(ps.subtitle, ps.title),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    LedDot(on = ps.isPlaying)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp).clickable { vm.openCurrentSource() }, horizontalAlignment = Alignment.CenterHorizontally) {
                        TickerText(displayTitle(ps.title), color = PixelGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (ps.subtitle.isNotBlank()) TickerText(displayTitle(ps.subtitle), color = PixelMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            }
        }
        item(key = "play:controls") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PixelFrame(Modifier.fillMaxWidth(), border = PixelYellow) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                EqBars(
                    ps.isPlaying,
                    // Nivel real solo si Visualizer confirmó señal.
                    realLevel = if (ps.visualizerReal) ps.audioLevel else null
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmtTime(ps.positionMs / 1000.0), color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 17.sp)
                Text(fmtTime(ps.durationMs / 1000.0), color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 17.sp)
            }
            Slider(
                value = sliderPos,
                onValueChange = { sliderPos = it; dragging = true },
                onValueChangeFinished = { vm.seekTo(sliderPos); dragging = false },
                thumb = {
                    Box(
                        Modifier.size(18.dp).background(PixelMagenta)
                            .border(2.dp, Color.Black)
                    )
                },
                track = { state ->
                    SliderDefaults.Track(
                        sliderState = state,
                        colors = SliderDefaults.colors(thumbColor = PixelMagenta, activeTrackColor = PixelCyan, inactiveTrackColor = Color(0xFF2B1260)),
                        modifier = Modifier.height(10.dp)
                    )
                }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                PixelButton("-10s", { vm.seekBySeconds(-10) }, Modifier.padding(end = 6.dp).width(64.dp).height(54.dp), fontSize = 12)
                PixelButton("⏮", { vm.prevTrack() }, Modifier.padding(end = 6.dp).width(64.dp).height(54.dp), fontSize = 16)
                PixelButton(if (ps.isPlaying) "❚❚" else "▶", { vm.togglePlayPause() }, Modifier.padding(end = 6.dp).width(76.dp).height(58.dp), color = PixelMagenta, fontSize = 18)
                PixelButton("⏭", { vm.nextTrack(true) }, Modifier.padding(end = 6.dp).width(64.dp).height(54.dp), fontSize = 16)
                PixelButton("+30s", { vm.seekBySeconds(30) }, Modifier.width(64.dp).height(54.dp), fontSize = 12)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                PixelButton(
                    vm.strings.s_shuffle + if (vm.shuffle) " ✓" else "",
                    { vm.shuffle = !vm.shuffle },
                    Modifier.weight(1f).padding(end = 4.dp),
                    color = if (vm.shuffle) PixelYellow else PixelCyan
                )
                PixelButton(
                    vm.strings.s_repeat + ": " + when (vm.repeat) { 1 -> vm.strings.s_repeatAll; 2 -> vm.strings.s_repeatOne; else -> vm.strings.s_repeatOff },
                    { vm.repeat = (vm.repeat + 1) % 3; vm.controller?.repeatMode = when (vm.repeat) { 1 -> androidx.media3.common.Player.REPEAT_MODE_ALL; 2 -> androidx.media3.common.Player.REPEAT_MODE_ONE; else -> androidx.media3.common.Player.REPEAT_MODE_OFF } },
                    Modifier.weight(1f).padding(start = 4.dp),
                    color = if (vm.repeat != 0) PixelYellow else PixelCyan
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                var sleepOpen by remember { mutableStateOf(false) }
                val isPodcastNow = ps.podcastFeedTitle.isNotBlank()
                PixelButton(
                    vm.strings.s_sleepTimer + if (vm.sleepMode.isNotBlank()) " ✓ " + vm.sleepLabel() else "",
                    { sleepOpen = true },
                    Modifier.weight(1f).padding(end = if (isPodcastNow) 4.dp else 0.dp),
                    color = if (vm.sleepMode.isNotBlank()) PixelYellow else PixelCyan,
                    fontSize = 11
                )
                if (isPodcastNow) {
                    PixelButton(
                        "🎧 " + ps.podcastFeedTitle.take(18) + " " + ps.podcastSpeed.toString().trimEnd('0').trimEnd('.') + "x/" + ps.podcastTrim,
                        {
                            // Chip amarillo = ir al canal del que viene el episodio.
                            vm.openCurrentSource()
                        },
                        Modifier.weight(1f).padding(start = 4.dp),
                        color = PixelYellow,
                        fontSize = 10
                    )
                }
                if (sleepOpen) {
                    AlertDialog(
                        onDismissRequest = { sleepOpen = false },
                        containerColor = PixelPanel,
                        title = { Text(vm.strings.s_sleepTimer, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                        text = {
                            Column {
                                listOf("" to vm.strings.s_sleepOff, "15" to "15 min", "30" to "30 min", "45" to "45 min", "60" to "60 min", "track" to vm.strings.s_sleepEndOfTrack, "queue" to vm.strings.s_sleepEndOfQueue).forEach { (mode, label) ->
                                    PixelButton(
                                        (if (vm.sleepMode == mode) "✓ " else "") + label,
                                        { vm.setSleepTimer(mode); sleepOpen = false },
                                        Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        color = if (vm.sleepMode == mode) PixelYellow else PixelCyan,
                                        fontSize = 12
                                    )
                                }
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = { sleepOpen = false }) {
                                Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VOL", color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                var vol by remember { mutableFloatStateOf(0.85f) }
                Slider(
                    value = vol,
                    onValueChange = { vol = it; vm.controller?.volume = it },
                    modifier = Modifier.weight(1f),
                    thumb = {
                        Box(
                            Modifier.size(18.dp).background(PixelMagenta)
                                .border(2.dp, Color.Black)
                        )
                    },
                    track = { state ->
                        SliderDefaults.Track(
                            sliderState = state,
                            colors = SliderDefaults.colors(thumbColor = PixelMagenta, activeTrackColor = PixelYellow, inactiveTrackColor = Color(0xFF2B1260)),
                            modifier = Modifier.height(10.dp)
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
            }
        }
        if (ps.playbackError.isNotBlank()) {
            item(key = "play:playback-error") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelMagenta) {
                        Text(
                            vm.strings.s_playbackError(ps.playbackError),
                            color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        if (vm.podcastChapters.isNotEmpty()) {
            item(key = "play:podcast-chapters") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelYellow) {
                        PodcastChaptersBlock(vm, ps)
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        if (ps.podcastFeedTitle.isNotBlank()) {
            item(key = "play:podcast-effects") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelYellow) {
                        Text(
                            "🎧 " + ps.podcastFeedTitle + " · " + ps.podcastSpeed.toString().trimEnd('0').trimEnd('.') + "x · " + ps.podcastTrim + " · " + ps.podcastBoostDb.toString().trimEnd('0').trimEnd('.') + "dB",
                            color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { vm.openCurrentSource() }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        item(key = "play:queue-header") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PixelFrame(Modifier.fillMaxWidth(), border = PixelCyan) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(vm.strings.s_upNext, color = PixelCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (vm.upNextEntries.size > 1) {
                    TextButton(onClick = { vm.clearPlayQueue() }) {
                        Text(vm.strings.s_clearPlayQueue, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }
            }
            val currentIdxUnused = vm.queueIndex.coerceAtLeast(0)
            if (vm.upNextEntries.isEmpty()) {
                Text(vm.strings.s_emptyPlayQueue, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp))
            }
            }
            }
        }
        val currentIdx = vm.queueIndex.coerceAtLeast(0)
        itemsIndexed(vm.upNextEntries, key = { i, e -> "q:$i:$e" }) { idx, entry ->
            val isCurrent = idx == currentIdx
            val isPast = idx < currentIdx
            Column(Modifier.fillMaxWidth().background(Color(0xFF12041F)).padding(horizontal = 10.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.jumpToQueueIndex(idx) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isCurrent) "▶" else "${idx + 1}.",
                            color = if (isCurrent) PixelGreen else PixelMuted,
                            fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                            modifier = Modifier.width(28.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                displayTitle(entry.name),
                                color = if (isCurrent) PixelGreen else if (isPast) PixelMuted else Color(0xFFE8E6FF),
                                fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                entry.remotePath,
                                color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { vm.moveQueueItem(idx, -1) }, enabled = idx > 0, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = vm.strings.s_moveUp, tint = if (idx > 0) PixelCyan else PixelMuted)
                        }
                        IconButton(onClick = { vm.moveQueueItem(idx, 1) }, enabled = idx < vm.upNextEntries.lastIndex, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = vm.strings.s_moveDown, tint = if (idx < vm.upNextEntries.lastIndex) PixelCyan else PixelMuted)
                        }
                        IconButton(onClick = { vm.removeQueueAt(idx) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = vm.strings.s_removeFromPlayQueue, tint = PixelMagenta)
                        }
                    }
                    HorizontalDivider(color = Color(0xFF2B1260))
            }
        }
        if (vm.recentEntries.isNotEmpty()) {
            item(key = "play:recents-header") {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelYellow) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(vm.strings.s_recents, color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.recentEntries = emptyList(); vm.scheduleSessionSavePublic() }) {
                                Text(vm.strings.s_clearRecents, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            itemsIndexed(vm.recentEntries.take(12), key = { _, e -> "r:${e.sourceId}|${e.remotePath}" }) { _, entry ->
                Column(Modifier.fillMaxWidth().background(Color(0xFF12041F)).padding(horizontal = 10.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.playRecent(entry) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🕐", color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                displayTitle(entry.name),
                                color = Color(0xFFE8E6FF),
                                fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                entry.remotePath,
                                color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF2B1260))
                }
            }
        }
    }
}

@Composable
fun ExploreActionsMenu(vm: AppViewModel, e: RemoteEntry, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.background(PixelPanel)) {
        if (e.isDir) {
            DropdownMenuItem(text = { Text(vm.strings.s_folderToQueue, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.addRemoteFolderToPlayQueue(e) })
            DropdownMenuItem(text = { Text(vm.strings.s_downloadAlbum, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.enqueueFolder(e) })
        } else if (e.isAudio()) {
            DropdownMenuItem(text = { Text(vm.strings.s_playNow, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.playRemote(e) })
            DropdownMenuItem(text = { Text(vm.strings.s_playNext, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.playNextInQueue(e) })
            DropdownMenuItem(text = { Text(vm.strings.s_addToPlayQueue, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.addToPlayQueue(e) })
            DropdownMenuItem(text = { Text(vm.strings.s_save, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.enqueueTrack(e) })
        } else if (e.isPlaylist()) {
            DropdownMenuItem(text = { Text(vm.strings.s_playNow, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.openEntry(e) })
            DropdownMenuItem(text = { Text(vm.strings.s_save, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.enqueueTrack(e) })
        }
    }
}

@Composable
fun LocalTrackActionsMenu(vm: AppViewModel, t: LocalTrackEntity, expanded: Boolean, onDismiss: () -> Unit) {
    val isList = t.ext.lowercase() in PLAYLIST_EXTS
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.background(PixelPanel)) {
        DropdownMenuItem(text = { Text(vm.strings.s_playNow, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = { onDismiss(); vm.playLocalTrack(t) })
        if (!isList) {
            DropdownMenuItem(text = { Text(vm.strings.s_playNext, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.playNextLocalTrack(t) })
            DropdownMenuItem(text = { Text(vm.strings.s_addToPlayQueue, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                onClick = { onDismiss(); vm.addLocalTrackToPlayQueue(t) })
        }
        DropdownMenuItem(text = { Text(vm.strings.s_save, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = { onDismiss(); vm.enqueueLocalTrack(t) })
        DropdownMenuItem(text = { Text("🗑 " + vm.strings.s_delete, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = {
                onDismiss()
                vm.scopeLaunch {
                    vm.config.dao.deleteTrack(t.id)
                    if (t.storage == "cache") runCatching { File(t.cachePath).delete() }
                    vm.setStatus(vm.strings.s_deletedPrefix + t.name)
                }
            })
    }
}

@Composable
fun LocalFolderActionsMenu(vm: AppViewModel, path: String, label: String, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.background(PixelPanel)) {
        DropdownMenuItem(text = { Text(vm.strings.s_folderToQueue, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = { onDismiss(); vm.addLocalFolderToPlayQueue(path, label) })
        DropdownMenuItem(text = { Text(vm.strings.s_playFolder, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = {
                onDismiss()
                val pre = if (path == "/") "/" else "$path/"
                val sub = vm.tracks.filter { it.remotePath == path || it.remotePath.startsWith(pre) }.sortedBy { it.remotePath.lowercase() }
                vm.playLocalList(sub, 0)
            })
        DropdownMenuItem(text = { Text("🗑 " + vm.strings.s_delete, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            onClick = {
                onDismiss()
                val pre = if (path == "/") "/" else "$path/"
                val sub = vm.tracks.filter { it.remotePath == path || it.remotePath.startsWith(pre) }
                vm.scopeLaunch {
                    for (tt in sub) vm.config.dao.deleteTrack(tt.id)
                    vm.setStatus(vm.strings.s_folderDeletedPrefix + path)
                }
            })
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ExploreScreen(vm: AppViewModel) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(vm.exploreSearchOpen) {
        if (vm.exploreSearchOpen) runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(vm.browsingPath, vm.entries) { vm.loadExploreTopCover() }
    val topCoverEntry = vm.coverViewerEntryAtTop()
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
        Row(Modifier.horizontalScroll(vm.exploreHeaderScrollState).padding(vertical = 6.dp)) {
            val parts = vm.browsingPath.split("/").filter { it.isNotEmpty() }
            var acc = ""
            TextButton(onClick = { vm.scopeLaunch { vm.navigate("/") } }) { Text("⌂ /", color = PixelCyan, fontFamily = FontFamily.Monospace) }
            for (p in parts) {
                acc += "/$p"
                val target = acc
                Text("›", color = PixelMuted)
                TextButton(onClick = { vm.scopeLaunch { vm.navigate(target) } }) { Text(p, color = PixelCyan, fontFamily = FontFamily.Monospace) }
            }
        }
        AnimatedVisibility(
            visible = vm.exploreSearchOpen,
            enter = fadeIn(tween(180)) + expandVertically(tween(180)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
        ) {
            OutlinedTextField(
                value = vm.filter,
                onValueChange = { vm.filter = it },
                placeholder = { Text(vm.strings.s_search, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp).focusRequester(focusRequester),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                trailingIcon = if (vm.filter.isNotBlank()) {
                    {
                        IconButton(onClick = { vm.filter = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = vm.strings.s_clearSearch, tint = PixelCyan)
                        }
                    }
                } else null
            )
        }
        if (topCoverEntry != null && vm.exploreTopCover != null) {
            Box(
                Modifier.fillMaxWidth().clickable { vm.openCover(topCoverEntry) }.padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                CoverImage(
                    bitmap = vm.exploreTopCover,
                    contentDescription = vm.strings.s_cover,
                    modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(0.62f).aspectRatio(1f).border(2.dp, PixelCyan)
                )
            }
        }
        if (vm.entries.isEmpty() && !vm.isLoading) {
            Text(
                if (vm.config.configuredSources().isEmpty()) vm.strings.s_noSourcesAdd else vm.strings.s_empty,
                color = PixelMuted, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp)
            )
        }
        val filtered = remember(vm.entries, vm.filter, vm.exploreSort, vm.exploreSortDesc, vm.exploreType) {
            val byText = vm.entries.filter { vm.filter.isBlank() || it.name.contains(vm.filter, true) || it.ext.contains(vm.filter.replace(".", ""), true) }
            val byType = when (vm.exploreType) {
                "AUDIO" -> byText.filter { it.isAudio() }
                "FOLDERS" -> byText.filter { it.isDir }
                "IMAGES" -> byText.filter { it.isImage() }
                "LISTS" -> byText.filter { it.isPlaylist() }
                else -> byText
            }
            sortRemoteEntries(byType, vm.exploreSort, vm.exploreSortDesc)
        }
        val localIds = remember(vm.tracks) { vm.tracks.map { it.id }.toSet() }
        val queuedIds = remember(vm.items) {
            vm.items.filter { it.status == "queued" || it.status == "running" }.map { it.localId }.toSet()
        }
        val localCountBySourceFolder = remember(vm.tracks) {
            val counts = mutableMapOf<String, Int>()
            for (t in vm.tracks) {
                var folder = trackFolderOf(t.remotePath)
                while (folder.isNotBlank() && folder != "/") {
                    val key = t.sourceId + "|" + folder
                    counts[key] = (counts[key] ?: 0) + 1
                    folder = folder.substringBeforeLast('/').ifBlank { "/" }
                    if (folder == "/") {
                        val rootKey = t.sourceId + "|/"
                        counts[rootKey] = (counts[rootKey] ?: 0) + 1
                        break
                    }
                }
                if (t.remotePath.startsWith("/")) {
                    val rootKey = t.sourceId + "|/"
                    if (trackFolderOf(t.remotePath) != "/") {
                        // ya contado en el bucle al llegar a "/"
                    } else {
                        counts[rootKey] = (counts[rootKey] ?: 0) + 1
                    }
                }
            }
            counts
        }
        PullToRefreshBox(
            isRefreshing = vm.isLoading,
            onRefresh = { vm.scopeLaunch { vm.navigate(vm.browsingPath) } },
            modifier = Modifier.weight(1f)
        ) {
        LazyColumn(Modifier.fillMaxSize(), state = vm.exploreListState) {
            items(filtered, key = { it.sourceId + "|" + it.remotePath }) { e ->
                val entryLocalId = vm.localIdForEntry(e)
                val hasLocal = entryLocalId in localIds
                val inQueue = entryLocalId in queuedIds
                val folderKey = e.sourceId + "|" + e.remotePath.trimEnd('/')
                val localInFolder = if (e.isDir) (localCountBySourceFolder[folderKey] ?: 0) else 0
                val folderSaved = e.isDir && localInFolder > 0
                val stateSuffix = when {
                    e.isImage() -> " · " + vm.strings.s_cover
                    !e.isDir && hasLocal -> " · " + vm.strings.s_saved
                    !e.isDir && inQueue -> " · " + vm.strings.s_inQueue
                    folderSaved -> " · " + vm.strings.s_savedFolder
                    else -> ""
                }
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = { vm.openEntry(e) },
                            onLongClick = { /* el menú se abre con el botón ⋮ de la fila */ }
                        )
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val badgeText = if (e.isDir) "DIR" else e.ext.uppercase().ifBlank { "FILE" }
                    val badgeColor = when {
                        e.isDir -> PixelYellow
                        e.isImage() -> Color(0xFFB388FF)
                        e.isPlaylist() -> Color(0xFFFF9F1C)
                        e.ext == "mp3" -> PixelCyan
                        e.ext == "ogg" || e.ext == "opus" -> PixelMagenta
                        else -> Color(0xFF7A68C9)
                    }
                    Box(Modifier.background(badgeColor).padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(badgeText, color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (e.isDir) "📁 " else if (e.isPlaylist()) "📋 " else if (e.isImage()) "🖼 " else "📀 ") + e.name,
                            color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            (if (e.isDir) vm.strings.s_folder else e.remotePath + " · " + fmtSize(e.size)) + stateSuffix + (if (vm.config.configuredSources().size > 1) " · " + e.sourceName else ""),
                            color = if (hasLocal || folderSaved) PixelGreen else PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (e.isDir) {
                        var folderMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { folderMenu = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                            }
                            ExploreActionsMenu(vm, e, folderMenu) { folderMenu = false }
                        }
                        IconButton(onClick = { vm.addRemoteFolderToPlayQueue(e) }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Filled.PlaylistAdd, contentDescription = vm.strings.s_folderToQueue, tint = PixelYellow)
                        }
                        IconButton(onClick = { vm.enqueueFolder(e) }, modifier = Modifier.size(38.dp)) {
                            Icon(
                                if (folderSaved) Icons.Filled.CheckCircle else Icons.Filled.Download,
                                contentDescription = if (folderSaved) vm.strings.s_savedFolder else vm.strings.s_downloadAlbum,
                                tint = if (folderSaved) PixelGreen else PixelCyan
                            )
                        }
                    } else if (e.isPlayable()) {
                        var trackMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { trackMenu = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                            }
                            ExploreActionsMenu(vm, e, trackMenu) { trackMenu = false }
                        }
                        IconButton(onClick = { vm.addToPlayQueue(e) }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = vm.strings.s_addToPlayQueue, tint = PixelYellow)
                        }
                        IconButton(onClick = { vm.enqueueTrack(e) }, modifier = Modifier.size(38.dp)) {
                            Icon(
                                if (hasLocal) Icons.Filled.CheckCircle
                                else if (inQueue) Icons.Filled.HourglassEmpty
                                else Icons.Filled.Download,
                                contentDescription = if (hasLocal) vm.strings.s_saved else if (inQueue) vm.strings.s_inQueue else vm.strings.s_save,
                                tint = if (hasLocal || inQueue) PixelGreen else PixelCyan
                            )
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFF2B1260))
            }
        }
        }
    }
}

@Composable
fun LocalScreen(vm: AppViewModel) {
    val focusRequester = remember { FocusRequester() }
    val searchResults = remember(vm.tracks, vm.localFilter, vm.localSort, vm.localSortDesc, vm.localType) {
        if (vm.localFilter.isBlank()) emptyList() else {
            val base = localFuzzyResults(vm.tracks, vm.localFilter).let { res ->
                when (vm.localType) {
                    "AUDIO" -> res.filter { it.ext.lowercase() in AUDIO_EXTS }
                    "IMAGES" -> res.filter { it.ext.lowercase() in IMAGE_EXTS }
                    "LISTS" -> res.filter { it.ext.lowercase() in PLAYLIST_EXTS }
                    else -> res
                }
            }
            if (vm.localSort == ListSort.NAME && !vm.localSortDesc && vm.localType == "ALL") base
            else sortLocalTracks(base, vm.localSort, vm.localSortDesc)
        }
    }
    val flatRows = remember(vm.tracks, vm.localPath, vm.localOpenFolders, vm.localSort, vm.localSortDesc, vm.localType) {
        flattenLocalTree(vm.tracks, vm.localPath, vm.localOpenFolders, vm.localSort, vm.localSortDesc, vm.localType)
    }
    val itemsByJob = remember(vm.items) { vm.items.groupBy { it.jobId } }
    LaunchedEffect(vm.localSearchOpen) {
        if (vm.localSearchOpen) runCatching { focusRequester.requestFocus() }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 10.dp)) {
                AnimatedVisibility(
                    visible = vm.localSearchOpen,
                    enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
                ) {
                    OutlinedTextField(
                        value = vm.localFilter,
                        onValueChange = { vm.localFilter = it },
                        placeholder = { Text(vm.strings.s_searchAlbumSong, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).focusRequester(focusRequester),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        trailingIcon = if (vm.localFilter.isNotBlank()) {
                            {
                                IconButton(onClick = { vm.localFilter = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = vm.strings.s_clearSearch, tint = PixelCyan)
                                }
                            }
                        } else null
                    )
                }
            }
        }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = vm.localListState,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(10.dp)
    ) {
        item(key = "local:search") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
        val visibleJobs = vm.jobs.filter { it.status != "cancelled" }.sortedByDescending { it.createdAt }
        if (visibleJobs.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(vm.strings.s_queue, color = PixelCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            for (job in visibleJobs) {
                val jItems = (itemsByJob[job.id] ?: emptyList()).sortedBy { it.seq }
                val done = jItems.count { it.status == "done" }
                val totB = jItems.sumOf { it.size ?: 0L }
                val gotB = jItems.sumOf { if (it.status == "done") (it.size ?: 0L) else it.received }
                val pct = if (totB > 0) (gotB * 100 / totB).toInt() else if (jItems.isNotEmpty()) done * 100 / jItems.size else 0
                val border = when (job.status) { "done" -> PixelGreen; "error" -> Color(0xFFFF5D5D); "running" -> PixelCyan; else -> Color(0xFF3A2780) }
                PixelFrame(Modifier.fillMaxWidth().padding(vertical = 4.dp), border = border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(job.label, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when (job.status) { "running" -> "⬇ " + vm.strings.s_downloading; "queued" -> vm.strings.s_queued; "paused" -> "❚❚ " + vm.strings.s_paused; "error" -> "⚠ " + vm.strings.s_errors; "done" -> "✔ " + vm.strings.s_done; else -> job.status } + " · $done/${jItems.size} · $pct%",
                            color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp
                        )
                    }
                    if (!job.error.isNullOrBlank()) Text(job.error!!, color = Color(0xFFFF5D5D), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(10.dp), color = PixelMagenta, trackColor = Color(0xFF0A0518))
                    for (it in jItems.take(8)) {
                        val mark = when (it.status) { "done" -> "✔"; "running" -> "⬇"; "error" -> "✖"; else -> "·" }
                        val col = when (it.status) { "done" -> PixelGreen; "running" -> PixelCyan; "error" -> Color(0xFFFF5D5D); else -> PixelMuted }
                        Text("$mark ${it.name}" + (it.error?.let { e -> " — ${e.take(80)}" } ?: ""), color = col, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (jItems.size > 8) Text("y ${jItems.size - 8} ${vm.strings.s_andMore}", color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(Modifier.padding(top = 6.dp)) {
                        when (job.status) {
                            "running", "queued" -> {
                                PixelButton(vm.strings.s_pauseBtn, { vm.scopeLaunch { vm.downloads.pauseJob(job.id) } }, Modifier.padding(end = 6.dp))
                                PixelButton(vm.strings.s_cancel, { vm.scopeLaunch { vm.downloads.cancelJob(job.id) } }, color = PixelMagenta)
                            }
                            "paused", "error" -> {
                                PixelButton(vm.strings.s_resume, { vm.scopeLaunch { vm.downloads.resumeJob(job.id) } }, Modifier.padding(end = 6.dp), color = PixelGreen)
                                PixelButton(vm.strings.s_remove, { vm.scopeLaunch { vm.downloads.cancelJob(job.id) } }, color = PixelMagenta)
                            }
                            "done" -> PixelButton(vm.strings.s_hide, { vm.scopeLaunch { vm.downloads.dismissJob(job.id) } })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (vm.tracks.isEmpty()) {
            Text(vm.strings.s_nothingSaved, color = PixelMuted, fontFamily = FontFamily.Monospace)
        } else if (vm.localFilter.isNotBlank()) {
            Text(vm.strings.fmtResults(searchResults.size), color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.padding(vertical = 4.dp))
        }
                }
            }
        }
        if (vm.tracks.isNotEmpty() && vm.localFilter.isNotBlank()) {
            val results = searchResults
            if (results.isEmpty()) {
                item(key = "local:no-results") {
                    Text(vm.strings.s_noResults, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
            } else {
                items(results, key = { t: LocalTrackEntity -> "t:${t.id}" }) { t ->
                    LocalTrackRow(vm, t)
                }
            }
        } else if (vm.tracks.isNotEmpty()) {
            val flat = flatRows
            items(flat, key = { it.lazyKey }) { row ->
                when (row) {
                    is LocalFlatRow.Folder -> LocalFolderRow(vm, row.path, row.name, row.depth, row.sub, row.open, row.hasDirect)
                    is LocalFlatRow.Track -> LocalTrackRow(vm, row.track, row.depth)
                }
            }
        }
        item(key = "local:delete-all") {
            Spacer(Modifier.height(10.dp))
            PixelButton(vm.strings.s_deleteAllLocal, {
                vm.scopeLaunch {
                    for (t in vm.tracks) vm.config.dao.deleteTrack(t.id)
                    vm.setStatus(vm.strings.s_allDeletedLocal)
                }
            }, color = PixelMagenta)
        }
    }
    }
}

sealed interface LocalFlatRow {
    val lazyKey: String
    data class Folder(val path: String, val name: String, val depth: Int, val sub: List<LocalTrackEntity>, val open: Boolean, val hasDirect: Boolean) : LocalFlatRow {
        override val lazyKey: String get() = "d:$path"
    }
    data class Track(val track: LocalTrackEntity, val depth: Int) : LocalFlatRow {
        override val lazyKey: String get() = "t:${track.id}"
    }
}

fun flattenLocalTree(tracksIn: List<LocalTrackEntity>, prefix: String, openFolders: Set<String>, sort: ListSort = ListSort.NAME, desc: Boolean = false, type: String = "ALL"): List<LocalFlatRow> {
    // F3: filtro por tipo (pistas directas; las carpetas se conservan si contienen alguna pista que pase el filtro).
    val tracks = when (type) {
        "AUDIO" -> tracksIn.filter { it.ext.lowercase() in AUDIO_EXTS }
        "IMAGES" -> tracksIn.filter { it.ext.lowercase() in IMAGE_EXTS }
        "LISTS" -> tracksIn.filter { it.ext.lowercase() in PLAYLIST_EXTS }
        "FOLDERS" -> tracksIn.filter { t -> tracksIn.any { it.remotePath.startsWith(t.remotePath.substringBeforeLast('/') + "/") } }
        else -> tracksIn
    }
    val out = mutableListOf<LocalFlatRow>()
    fun walk(pfx: String, depth: Int) {
        val pre = if (pfx == "/") "/" else "$pfx/"
        val inPrefix = tracks.filter { pfx == "/" || it.remotePath == pfx || it.remotePath.startsWith(pre) }
        val dirs = inPrefix.mapNotNull { t ->
            val rest = if (pfx == "/") t.remotePath.trimStart('/') else t.remotePath.removePrefix(pre)
            val parts = rest.split("/").filter { it.isNotEmpty() }
            if (parts.size > 1) parts[0] else null
        }.distinct().let { names ->
            val pairs = names.map { d ->
                val path = (if (pfx == "/") "" else pfx) + "/" + d
                path to tracks.filter { it.remotePath == path || it.remotePath.startsWith("$path/") }
            }
            sortLocalFolders(pairs, sort, desc).map { it.first.substringAfterLast('/') }
        }
        for (d in dirs) {
            val path = (if (pfx == "/") "" else pfx) + "/" + d
            val sub = tracks.filter { it.remotePath == path || it.remotePath.startsWith("$path/") }
            val hasDirect = sub.any { trackFolderOf(it.remotePath) == path }
            val isOpen = path in openFolders
            out.add(LocalFlatRow.Folder(path, d, depth, sub, isOpen, hasDirect))
            if (isOpen) walk(path, depth + 1)
        }
        val direct = sortLocalTracks(inPrefix.filter { trackFolderOf(it.remotePath) == pfx }, sort, desc)
        for (t in direct) out.add(LocalFlatRow.Track(t, depth))
    }
    walk(prefix, 0)
    return out
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LocalFolderRow(vm: AppViewModel, path: String, d: String, depth: Int, sub: List<LocalTrackEntity>, open: Boolean = false, hasDirect: Boolean = false) {
    var folderMenu by remember(path) { mutableStateOf(false) }
    fun toggleOpen() {
        vm.localOpenFolders = if (path in vm.localOpenFolders) vm.localOpenFolders - path else vm.localOpenFolders + path
    }
    Column(
        Modifier.fillMaxWidth()
            .clickable { toggleOpen() }
            .padding(start = (depth * 14).dp, top = 5.dp, bottom = 5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (open) "▾ " else "▸ ", color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text("📁 ", fontFamily = FontFamily.Monospace)
            Text(
                d, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${sub.size} · ${fmtSize(sub.sumOf { it.size })}",
                color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val sorted = sub.sortedBy { it.remotePath.lowercase() }
                    vm.playLocalList(sorted, 0)
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = vm.strings.s_playFolder, tint = PixelCyan)
            }
            Box {
                IconButton(onClick = { folderMenu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                }
                LocalFolderActionsMenu(vm, path, d, folderMenu) { folderMenu = false }
            }
            IconButton(onClick = { vm.addLocalFolderToPlayQueue(path, d) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.PlaylistAdd, contentDescription = vm.strings.s_folderToQueue, tint = PixelYellow)
            }
            IconButton(onClick = {
                vm.scopeLaunch {
                    for (t in sub) vm.config.dao.deleteTrack(t.id)
                    vm.setStatus(vm.strings.s_folderDeletedPrefix + path)
                }
            }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = vm.strings.s_delete, tint = PixelMagenta)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LocalTrackRow(vm: AppViewModel, t: LocalTrackEntity, depth: Int = 0) {
    val isList = t.ext.lowercase() in PLAYLIST_EXTS
    var trackMenu by remember(t.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = (depth * 14).dp)) {
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(
                    onClick = { vm.playLocalTrack(t) },
                    onLongClick = { trackMenu = true }
                )
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isList) {
                Box(Modifier.background(Color(0xFFFF9F1C)).padding(horizontal = 4.dp, vertical = 2.dp)) {
                    Text("M3U", color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Spacer(Modifier.width(7.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    (if (isList) "📋 " else "📀 ") + t.name,
                    color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    t.remotePath + " · " + fmtSize(t.size) + if (t.storage == "fs") " · 📁 carpeta" else "",
                    color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = {
                vm.scopeLaunch {
                    vm.config.dao.deleteTrack(t.id)
                    if (t.storage == "cache") runCatching { File(t.cachePath).delete() }
                    vm.setStatus(vm.strings.s_deletedPrefix + t.name)
                }
            }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = vm.strings.s_delete, tint = PixelMagenta)
            }
            if (!isList) {
                IconButton(onClick = { vm.addLocalTrackToPlayQueue(t) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = vm.strings.s_addToPlayQueue, tint = PixelYellow)
                }
            }
            Box {
                IconButton(onClick = { trackMenu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                }
                LocalTrackActionsMenu(vm, t, trackMenu) { trackMenu = false }
            }
        }
        HorizontalDivider(color = Color(0xFF2B1260))
    }
}

fun trackFolderOf(remotePath: String): String {
    val parts = remotePath.split("/").dropLast(1).filter { it.isNotEmpty() }
    return "/" + parts.joinToString("/")
}

/** Fuzzy LOCAL: sin acentos; cada palabra debe ser subsecuencia. */
fun fuzzyNormalize(s: String): String {
    val nfd = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
    return nfd.replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
}

private fun subsequenceScore(query: String, text: String): Int {
    if (query.isEmpty()) return 0
    var qi = 0
    var score = 0
    var lastHit = -2
    for (i in text.indices) {
        if (qi >= query.length) break
        if (text[i] == query[qi]) {
            score += if (i == lastHit + 1) 3 else 1 // racha contigua vale más
            if (i == 0 || text[i - 1] == ' ') score += 2 // inicio de palabra
            lastHit = i
            qi++
        }
    }
    if (qi < query.length) return -1
    return score - (text.length - query.length) / 8
}

/** Score; -1 = sin coincidencia. */
fun fuzzyScore(queryRaw: String, vararg fields: String): Int {
    val q = fuzzyNormalize(queryRaw)
    if (q.isEmpty()) return 0
    val words = q.split(" ").filter { it.isNotEmpty() }
    if (words.isEmpty()) return 0
    var best = -1
    for (f in fields) {
        val t = fuzzyNormalize(f)
        var total = 0
        var ok = true
        for (w in words) {
            val sc = whendbContainsScore(w, t)
            if (sc < 0) { ok = false; break }
            total += sc
        }
        if (ok) best = maxOf(best, total)
    }
    return best
}

private fun whendbContainsScore(word: String, text: String): Int {
    if (text.contains(word)) return 100 + word.length * 4 - text.length / 16
    return subsequenceScore(word, text)
}

/** Si coincide un álbum, incluye también sus canciones. */
fun localFuzzyResults(tracks: List<LocalTrackEntity>, queryRaw: String): List<LocalTrackEntity> {
    val q = queryRaw.trim()
    if (q.isBlank()) return tracks
    val scored = tracks.map { t ->
        val folder = trackFolderOf(t.remotePath)
        val albumSeg = folder.substringAfterLast('/')
        val s = fuzzyScore(q, t.name, t.remotePath, folder, albumSeg, t.sourceName)
        t to s
    }
    val direct = scored.filter { it.second >= 0 }
    if (direct.isEmpty()) return emptyList()
    val foldersHit = direct.map { trackFolderOf(it.first.remotePath) }.toSet()
    val albumsHit = foldersHit.map { it.substringBeforeLast('/') }.toSet()
    val out = scored.filter { (t, s) ->
        s >= 0 || trackFolderOf(t.remotePath) in foldersHit ||
            trackFolderOf(t.remotePath).substringBeforeLast('/') in albumsHit
    }
    return out.sortedWith(
        compareByDescending<Pair<LocalTrackEntity, Int>> { it.second }
            .thenBy { it.first.remotePath.lowercase() }
    ).map { it.first }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePicker(vm: AppViewModel) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = vm.lang.nativeName,
            onValueChange = {},
            readOnly = true,
            label = { Text(vm.strings.s_language, fontFamily = FontFamily.Monospace) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(PixelPanel)
        ) {
            AppLang.entries.forEach { l ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "${l.nativeName} (${l.code.uppercase()})",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = if (l == vm.lang) PixelYellow else Color(0xFFE8E6FF)
                        )
                    },
                    onClick = {
                        vm.lang = l
                        vm.config.languageCode = l.code
                        vm.setStatus(l.nativeName)
                        expanded = false
                    },
                    trailingIcon = if (l == vm.lang) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = PixelYellow, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Source?>(null) }
    var showForm by remember { mutableStateOf(false) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            val doc = DocumentFile.fromTreeUri(context, uri)
            vm.config.folderTreeUri = uri.toString()
            vm.config.folderName = doc?.name ?: ""
            vm.setStatus(vm.strings.s_folderChosenPrefix + (doc?.name ?: ""))
        }
    }
    var shareSource by remember { mutableStateOf<Source?>(null) }
    var shareIncludePassAsk by remember { mutableStateOf<Source?>(null) }
    var shareLink by remember { mutableStateOf<String?>(null) }
    var pasteOpen by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var scannerOpen by remember { mutableStateOf(false) }
    fun launchScanner() { scannerOpen = true }
    fun handleScannedQr(raw: String) {
        scannerOpen = false
        val parsed = parseSourceShareLink(raw)
        if (parsed != null) {
            editing = parsed.copy(id = vm.config.newSourceId())
            showForm = true
            vm.setStatus(vm.strings.s_qrScanned)
        } else {
            vm.setStatus(vm.strings.s_qrInvalid)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(vm.settingsScrollState).padding(12.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
        Text(vm.strings.s_sources, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        LanguagePicker(vm)
        Spacer(Modifier.height(10.dp))
        if (vm.config.sources.value.isEmpty()) {
            Text(vm.strings.s_noSources, color = PixelMuted, fontFamily = FontFamily.Monospace)
        }
        for (src in vm.config.sources.value) {
            PixelFrame(Modifier.fillMaxWidth().padding(vertical = 4.dp), border = if (vm.config.activeSourceId.value == src.id) PixelYellow else Color(0xFF3A2780)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(src.label(), color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(src.protocol.name + " · " + (if (src.protocol == Protocol.WEBDAV) src.url else "${src.sftpUser}@${src.sftpHost}:${src.sftpPort}"), color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PixelButton(vm.strings.s_edit, { editing = src; showForm = true })
                    Spacer(Modifier.width(6.dp))
                    PixelButton(vm.strings.s_shareQr, { shareIncludePassAsk = src }, color = PixelYellow)
                    Spacer(Modifier.width(6.dp))
                    PixelButton("▶", {
                        vm.config.setActive(src.id)
                        vm.scopeLaunch { vm.navigate(vm.config.currentPath.value); vm.tab = Tab.EXPLORE }
                    }, color = PixelGreen)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            PixelButton(vm.strings.s_new, { editing = Source(id = vm.config.newSourceId()); showForm = true }, Modifier.padding(end = 8.dp))
            PixelButton(vm.strings.s_scanQr, { launchScanner() }, Modifier.padding(end = 8.dp), color = PixelYellow)
            PixelButton(vm.strings.s_pasteLink, { pasteText = ""; pasteOpen = true }, color = PixelCyan)
        }
        Spacer(Modifier.height(8.dp))
        Row {
            PixelButton(vm.strings.s_deleteAll, {
                vm.scopeLaunch { vm.config.clearAllSources(); vm.setStatus(vm.strings.s_deleted) }
            }, color = PixelMagenta)
        }
        Spacer(Modifier.height(16.dp))
        Text(vm.strings.s_downloads, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        Text(
            when {
                vm.config.folderTreeUri.isBlank() -> vm.strings.s_internal
                else -> "✔ " + vm.config.folderName
            },
            color = PixelGreen, fontFamily = FontFamily.Monospace, fontSize = 14.sp
        )
        Spacer(Modifier.height(6.dp))
        Row {
            PixelButton("📁 …", { folderLauncher.launch(null) }, Modifier.padding(end = 8.dp))
            if (vm.config.folderTreeUri.isNotBlank()) {
                PixelButton(vm.strings.s_forget, {
                    vm.config.folderTreeUri = ""; vm.config.folderName = ""
                    vm.setStatus(vm.strings.s_internal + ".")
                }, color = PixelMagenta)
            }
        }
        if (showForm) {
            SourceFormDialog(
                initial = editing ?: Source(id = vm.config.newSourceId()),
                lang = vm.lang,
                onDismiss = { showForm = false },
                onSave = { s ->
                    vm.scopeLaunch {
                        vm.config.saveSource(s)
                        vm.setStatus(vm.strings.s_savedOk)
                        showForm = false
                    }
                }
            )
        }
        shareIncludePassAsk?.let { srcAsk ->
            AlertDialog(
                onDismissRequest = { shareIncludePassAsk = null },
                containerColor = PixelPanel,
                title = { Text(vm.strings.s_qrIncludePass, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                text = {
                    Column {
                        Text(srcAsk.label(), color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text(vm.strings.s_qrIncludePassBody, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Spacer(Modifier.height(10.dp))
                        PixelButton(vm.strings.s_qrNoPass, {
                            shareSource = srcAsk
                            shareLink = sourceShareLink(srcAsk, includePassword = false)
                            shareIncludePassAsk = null
                        }, Modifier.fillMaxWidth().padding(bottom = 6.dp))
                        PixelButton(vm.strings.s_qrWithPass, {
                            shareSource = srcAsk
                            shareLink = sourceShareLink(srcAsk, includePassword = true)
                            shareIncludePassAsk = null
                        }, Modifier.fillMaxWidth(), color = PixelMagenta)
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { shareIncludePassAsk = null }) {
                        Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                    }
                }
            )
        }
        if (shareLink != null) {
            val link = shareLink!!
            val srcShown = shareSource
            AlertDialog(
                onDismissRequest = { shareLink = null; shareSource = null },
                containerColor = PixelPanel,
                title = { Text(vm.strings.s_qrTitle, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (srcShown != null) {
                            Text(srcShown.label(), color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                        }
                        val qrBitmap = remember(link) { decodeQrBitmap(link) }
                        if (qrBitmap != null) {
                            CoverImage(
                                bitmap = qrBitmap,
                                contentDescription = vm.strings.s_qrTitle,
                                modifier = Modifier.size(260.dp).background(Color.White).border(2.dp, PixelCyan)
                            )
                        } else {
                            Text(link, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { shareLink = null; shareSource = null }) {
                        Text(vm.strings.s_close, color = PixelCyan, fontFamily = FontFamily.Monospace)
                    }
                }
            )
        }
        if (scannerOpen) {
            AlertDialog(
                onDismissRequest = { scannerOpen = false },
                containerColor = PixelPanel,
                title = { Text(vm.strings.s_scanQr, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                text = {
                    QrScannerView(
                        hint = vm.strings.s_qrScanHint,
                        onCode = { handleScannedQr(it) },
                        onCancel = { scannerOpen = false },
                        onDenied = {
                            scannerOpen = false
                            vm.setStatus(vm.strings.s_qrScanDenied)
                            pasteOpen = true
                        }
                    )
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { scannerOpen = false; pasteText = ""; pasteOpen = true }) {
                        Text(vm.strings.s_pasteLink, color = PixelCyan, fontFamily = FontFamily.Monospace)
                    }
                }
            )
        }
        if (pasteOpen) {
            AlertDialog(
                onDismissRequest = { pasteOpen = false },
                containerColor = PixelPanel,
                title = { Text(vm.strings.s_qrPasteTitle, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                text = {
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        placeholder = { Text(vm.strings.s_qrPasteHint, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val parsed = parseSourceShareLink(pasteText)
                        pasteOpen = false
                        if (parsed != null) {
                            editing = parsed.copy(id = vm.config.newSourceId())
                            showForm = true
                            vm.setStatus(vm.strings.s_qrScanned)
                        } else {
                            vm.setStatus(vm.strings.s_qrInvalid)
                        }
                    }) { Text(vm.strings.s_saveBtn, color = PixelGreen, fontFamily = FontFamily.Monospace) }
                },
                dismissButton = {
                    TextButton(onClick = { pasteOpen = false }) {
                        Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                    }
                }
            )
        }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceFormDialog(initial: Source, lang: AppLang = AppLang.EN, onDismiss: () -> Unit, onSave: (Source) -> Unit) {
    val strings = Strings(lang)
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var protocol by remember(initial.id) { mutableStateOf(initial.protocol) }
    var url by remember(initial.id) { mutableStateOf(initial.url) }
    var user by remember(initial.id) { mutableStateOf(initial.user) }
    var pass by remember(initial.id) { mutableStateOf(initial.pass) }
    var path by remember(initial.id) { mutableStateOf(initial.remotePath) }
    var sftpHost by remember(initial.id) { mutableStateOf(initial.sftpHost) }
    var sftpPort by remember(initial.id) { mutableStateOf(initial.sftpPort.toString()) }
    var sftpUser by remember(initial.id) { mutableStateOf(initial.sftpUser) }
    var sftpPass by remember(initial.id) { mutableStateOf(initial.sftpPassword) }
    var sftpKey by remember(initial.id) { mutableStateOf(initial.sftpKeyPath) }
    var sftpPath by remember(initial.id) { mutableStateOf(initial.sftpRemotePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PixelPanel,
        title = { Text(strings.s_source, color = PixelYellow, fontFamily = FontFamily.Monospace) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text(strings.s_name) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row {
                    FilterChip(selected = protocol == Protocol.WEBDAV, onClick = { protocol = Protocol.WEBDAV }, label = { Text("WebDAV") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = protocol == Protocol.SFTP, onClick = { protocol = Protocol.SFTP }, label = { Text("SFTP") })
                }
                Spacer(Modifier.height(8.dp))
                if (protocol == Protocol.WEBDAV) {
                    OutlinedTextField(url, { url = it }, label = { Text(strings.s_url) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(user, { user = it }, label = { Text(strings.s_user) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pass, { pass = it }, label = { Text(strings.s_password) }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    OutlinedTextField(path, { path = it }, label = { Text(strings.s_initialFolder) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(sftpHost, { sftpHost = it }, label = { Text(strings.s_sftpHost) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sftpPort, { sftpPort = it }, label = { Text(strings.s_port) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sftpUser, { sftpUser = it }, label = { Text(strings.s_sftpUser) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sftpPass, { sftpPass = it }, label = { Text(strings.s_sftpPassword) }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    OutlinedTextField(sftpKey, { sftpKey = it }, label = { Text(strings.s_keyPath) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sftpPath, { sftpPath = it }, label = { Text(strings.s_sftpInitialFolder) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(strings.s_sftpNote, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(initial.copy(
                    name = name, protocol = protocol, url = url, user = user, pass = pass,
                    remotePath = path.ifBlank { "/" },
                    sftpHost = sftpHost, sftpPort = sftpPort.toIntOrNull() ?: 22,
                    sftpUser = sftpUser, sftpPassword = sftpPass, sftpKeyPath = sftpKey, sftpRemotePath = sftpPath.ifBlank { "/" }
                ))
            }) { Text(strings.s_saveBtn, color = PixelGreen, fontFamily = FontFamily.Monospace) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace) } }
    )
}
